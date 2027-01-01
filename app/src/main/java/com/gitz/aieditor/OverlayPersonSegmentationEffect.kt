package com.gitz.aieditor

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.util.GlRect
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.ByteBufferGlEffect
import androidx.media3.effect.GlEffect
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/**
 * Produces a per-pixel alpha matte for an overlay video. RGB is deliberately left
 * untouched; Media3's compositor combines this alpha with the main video.
 *
 * This effect is SDR-only because Media3 1.9.4's ByteBufferGlEffect is SDR-only.
 */
@UnstableApi
internal class OverlayPersonSegmentationEffect(
    private val config: BackgroundRemovalConfig = BackgroundRemovalConfig()
) : GlEffect {

    override fun toGlShaderProgram(
        context: Context,
        useHdr: Boolean
    ): androidx.media3.effect.GlShaderProgram {
        check(!useHdr) { "Remove Background currently supports SDR video only." }
        return ByteBufferGlEffect(MaskProcessor(config))
            .toGlShaderProgram(context, useHdr)
    }

    private class MaskProcessor(
        private val config: BackgroundRemovalConfig
    ) : ByteBufferGlEffect.Processor<PersonMask> {
        private val worker = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "GitzPersonMask").apply { isDaemon = true }
        }
        private val segmentation = SelfieSegmentationProcessor(maxInputDimension = MAX_MASK_DIMENSION)
        private val released = AtomicBoolean(false)
        private val segmenterClosed = AtomicBoolean(false)
        private val pendingFrames = AtomicInteger(0)
        private var inputWidth = 0
        private var inputHeight = 0
        private var program = 0
        private var maskTexture = 0
        private var maskWidth = 0
        private var maskHeight = 0
        private var positionHandle = -1
        private var texCoordHandle = -1
        private var samplerHandle = -1
        private var maskBuffer: ByteBuffer? = null
        private var pixelCopyBuffer: ByteBuffer? = null
        private var pixelCopyRow = ByteArray(0)

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            this.inputWidth = inputWidth
            this.inputHeight = inputHeight
            val scale = minOf(
                1f,
                MAX_MASK_DIMENSION.toFloat() / maxOf(inputWidth, inputHeight).coerceAtLeast(1)
            )
            return Size(
                (inputWidth * scale).roundToInt().coerceAtLeast(1),
                (inputHeight * scale).roundToInt().coerceAtLeast(1)
            )
        }

        override fun getScaledRegion(presentationTimeUs: Long): GlRect =
            GlRect(inputWidth, inputHeight)

        override fun processImage(
            image: ByteBufferGlEffect.Image,
            presentationTimeUs: Long
        ): ListenableFuture<PersonMask> {
            val result = SettableFuture.create<PersonMask>()
            if (released.get()) {
                result.setException(IllegalStateException("Remove Background effect was released."))
                return result
            }

            // Copy while the Media3 buffer is valid. ML Kit runs on a bounded single worker.
            val bitmap = try {
                copyImageToBitmap(image)
            } catch (error: Throwable) {
                result.setException(error)
                return result
            }

            pendingFrames.incrementAndGet()
            try {
                worker.execute {
                    try {
                        segmentation.process(bitmap).addOnCompleteListener(DIRECT_EXECUTOR) { task ->
                            try {
                                if (task.isSuccessful) {
                                    result.set(task.result)
                                } else {
                                    result.setException(
                                        task.exception ?: IllegalStateException("Person segmentation failed.")
                                    )
                                }
                            } finally {
                                if (!bitmap.isRecycled) bitmap.recycle()
                                finishPendingFrame()
                            }
                        }
                    } catch (error: Throwable) {
                        if (!bitmap.isRecycled) bitmap.recycle()
                        result.setException(error)
                        finishPendingFrame()
                    }
                }
            } catch (error: Throwable) {
                if (!bitmap.isRecycled) bitmap.recycle()
                result.setException(error)
                finishPendingFrame()
            }
            return result
        }

        override fun finishProcessingAndBlend(
            outputFrame: GlTextureInfo,
            presentationTimeUs: Long,
            result: PersonMask
        ) {
            ensureGlResources()
            val alpha = result.toSoftAlpha(config.threshold, MASK_TRANSITION_WIDTH)
            val buffer = ensureMaskBuffer(alpha.size)
            buffer.clear()
            buffer.put(alpha)
            buffer.flip()

            val oldFramebuffer = IntArray(1)
            val oldViewport = IntArray(4)
            val oldProgram = IntArray(1)
            val oldActiveTexture = IntArray(1)
            val oldTextureBinding = IntArray(1)
            val oldColorMask = BooleanArray(4)
            val oldUnpackAlignment = IntArray(1)
            val oldArrayBuffer = IntArray(1)
            val oldPositionArrayEnabled = IntArray(1)
            val oldTexCoordArrayEnabled = IntArray(1)
            val wasBlendEnabled = GLES20.glIsEnabled(GLES20.GL_BLEND)
            val wasScissorEnabled = GLES20.glIsEnabled(GLES20.GL_SCISSOR_TEST)
            val wasCullEnabled = GLES20.glIsEnabled(GLES20.GL_CULL_FACE)
            val wasDepthEnabled = GLES20.glIsEnabled(GLES20.GL_DEPTH_TEST)
            val wasStencilEnabled = GLES20.glIsEnabled(GLES20.GL_STENCIL_TEST)

            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, oldFramebuffer, 0)
            GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, oldViewport, 0)
            GLES20.glGetIntegerv(GLES20.GL_CURRENT_PROGRAM, oldProgram, 0)
            GLES20.glGetIntegerv(GLES20.GL_ACTIVE_TEXTURE, oldActiveTexture, 0)
            GLES20.glGetBooleanv(GLES20.GL_COLOR_WRITEMASK, oldColorMask, 0)
            GLES20.glGetIntegerv(GLES20.GL_UNPACK_ALIGNMENT, oldUnpackAlignment, 0)
            GLES20.glGetIntegerv(GLES20.GL_ARRAY_BUFFER_BINDING, oldArrayBuffer, 0)
            GLES20.glGetVertexAttribiv(positionHandle, GLES20.GL_VERTEX_ATTRIB_ARRAY_ENABLED, oldPositionArrayEnabled, 0)
            GLES20.glGetVertexAttribiv(texCoordHandle, GLES20.GL_VERTEX_ATTRIB_ARRAY_ENABLED, oldTexCoordArrayEnabled, 0)

            try {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glGetIntegerv(GLES20.GL_TEXTURE_BINDING_2D, oldTextureBinding, 0)
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, outputFrame.fboId)
                GLES20.glViewport(0, 0, outputFrame.width, outputFrame.height)

                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexture)
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
                if (maskWidth != result.width || maskHeight != result.height) {
                    GLES20.glTexImage2D(
                        GLES20.GL_TEXTURE_2D, 0, GLES20.GL_ALPHA,
                        result.width, result.height, 0,
                        GLES20.GL_ALPHA, GLES20.GL_UNSIGNED_BYTE, buffer
                    )
                    maskWidth = result.width
                    maskHeight = result.height
                } else {
                    GLES20.glTexSubImage2D(
                        GLES20.GL_TEXTURE_2D, 0, 0, 0,
                        result.width, result.height,
                        GLES20.GL_ALPHA, GLES20.GL_UNSIGNED_BYTE, buffer
                    )
                }

                GLES20.glDisable(GLES20.GL_BLEND)
                GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
                GLES20.glDisable(GLES20.GL_CULL_FACE)
                GLES20.glDisable(GLES20.GL_DEPTH_TEST)
                GLES20.glDisable(GLES20.GL_STENCIL_TEST)
                // Preserve the original RGB exactly; only replace the output alpha channel.
                GLES20.glColorMask(false, false, false, true)
                GLES20.glUseProgram(program)
                GLES20.glUniform1i(samplerHandle, 0)

                val vertices = FLOAT_BUFFER_FACTORY.create(
                    floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
                )
                val texCoords = FLOAT_BUFFER_FACTORY.create(
                    // ByteBufferGlEffect's Bitmap copy is top-left oriented; GL output is bottom-left.
                    floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f)
                )
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
                GLES20.glEnableVertexAttribArray(positionHandle)
                GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertices)
                GLES20.glEnableVertexAttribArray(texCoordHandle)
                GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoords)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                if (oldPositionArrayEnabled[0] == GLES20.GL_TRUE) GLES20.glEnableVertexAttribArray(positionHandle) else GLES20.glDisableVertexAttribArray(positionHandle)
                if (oldTexCoordArrayEnabled[0] == GLES20.GL_TRUE) GLES20.glEnableVertexAttribArray(texCoordHandle) else GLES20.glDisableVertexAttribArray(texCoordHandle)
            } finally {
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, oldUnpackAlignment[0])
                GLES20.glColorMask(
                    oldColorMask[0], oldColorMask[1], oldColorMask[2], oldColorMask[3]
                )
                if (wasBlendEnabled) GLES20.glEnable(GLES20.GL_BLEND) else GLES20.glDisable(GLES20.GL_BLEND)
                if (wasScissorEnabled) GLES20.glEnable(GLES20.GL_SCISSOR_TEST) else GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
                if (wasCullEnabled) GLES20.glEnable(GLES20.GL_CULL_FACE) else GLES20.glDisable(GLES20.GL_CULL_FACE)
                if (wasDepthEnabled) GLES20.glEnable(GLES20.GL_DEPTH_TEST) else GLES20.glDisable(GLES20.GL_DEPTH_TEST)
                if (wasStencilEnabled) GLES20.glEnable(GLES20.GL_STENCIL_TEST) else GLES20.glDisable(GLES20.GL_STENCIL_TEST)
                GLES20.glUseProgram(oldProgram[0])
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, oldArrayBuffer[0])
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oldTextureBinding[0])
                GLES20.glActiveTexture(oldActiveTexture[0])
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, oldFramebuffer[0])
                GLES20.glViewport(
                    oldViewport[0], oldViewport[1], oldViewport[2], oldViewport[3]
                )
            }
        }

        private fun copyImageToBitmap(image: ByteBufferGlEffect.Image): Bitmap {
            val rowBytes = image.width * 4
            val source = image.pixelBuffer.duplicate()
            if (pixelCopyBuffer == null || pixelCopyBuffer!!.capacity() != rowBytes * image.height) {
                pixelCopyBuffer = ByteBuffer.allocateDirect(rowBytes * image.height)
                    .order(ByteOrder.nativeOrder())
            }
            if (pixelCopyRow.size != rowBytes) pixelCopyRow = ByteArray(rowBytes)
            val topDownPixels = pixelCopyBuffer!!.apply { clear() }
            for (y in image.height - 1 downTo 0) {
                source.position(y * rowBytes)
                source.get(pixelCopyRow)
                topDownPixels.put(pixelCopyRow)
            }
            topDownPixels.flip()
            return Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).apply {
                copyPixelsFromBuffer(topDownPixels)
            }
        }

        private fun ensureMaskBuffer(size: Int): ByteBuffer {
            if (maskBuffer == null || maskBuffer!!.capacity() != size) {
                maskBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
            }
            return maskBuffer!!
        }

        private fun ensureGlResources() {
            if (program != 0) return
            val oldActiveTexture = IntArray(1)
            val oldTextureBinding = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_ACTIVE_TEXTURE, oldActiveTexture, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glGetIntegerv(GLES20.GL_TEXTURE_BINDING_2D, oldTextureBinding, 0)
            val vertexShader = compileShader(
                GLES20.GL_VERTEX_SHADER,
                "attribute vec2 aPosition; attribute vec2 aTexCoord; varying vec2 vTexCoord; " +
                    "void main(){ gl_Position=vec4(aPosition,0.0,1.0); vTexCoord=aTexCoord; }"
            )
            val fragmentShader = compileShader(
                GLES20.GL_FRAGMENT_SHADER,
                "precision mediump float; uniform sampler2D uMask; varying vec2 vTexCoord; " +
                    "void main(){ float a=texture2D(uMask,vTexCoord).a; gl_FragColor=vec4(0.0,0.0,0.0,a); }"
            )
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            // Keep our attributes away from the conventional 0/1 slots used by Media3 shaders.
            GLES20.glBindAttribLocation(program, 6, "aPosition")
            GLES20.glBindAttribLocation(program, 7, "aTexCoord")
            GLES20.glLinkProgram(program)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            GLES20.glDeleteShader(vertexShader)
            GLES20.glDeleteShader(fragmentShader)
            check(linkStatus[0] == GLES20.GL_TRUE) {
                "Could not link Remove Background alpha shader."
            }
            positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
            samplerHandle = GLES20.glGetUniformLocation(program, "uMask")
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            maskTexture = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexture)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oldTextureBinding[0])
            GLES20.glActiveTexture(oldActiveTexture[0])
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { "Could not compile Remove Background shader." }
            return shader
        }

        private fun finishPendingFrame() {
            if (pendingFrames.decrementAndGet() == 0 && released.get()) closeSegmenterOnce()
        }

        private fun closeSegmenterOnce() {
            if (segmenterClosed.compareAndSet(false, true)) segmentation.close()
        }

        override fun release() {
            if (!released.compareAndSet(false, true)) return
            worker.shutdown()
            if (pendingFrames.get() == 0) closeSegmenterOnce()
            if (maskTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(maskTexture), 0)
            if (program != 0) GLES20.glDeleteProgram(program)
            maskTexture = 0
            maskWidth = 0
            maskHeight = 0
            program = 0
            maskBuffer = null
            pixelCopyBuffer = null
            pixelCopyRow = ByteArray(0)
        }

        private companion object {
            const val MAX_MASK_DIMENSION = 480
            const val MASK_TRANSITION_WIDTH = 0.18f
            val DIRECT_EXECUTOR = Executor { command -> command.run() }
        }
    }

    private object FLOAT_BUFFER_FACTORY {
        fun create(values: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(values); position(0) }
    }
}

/** Converts ML Kit confidence into a soft alpha edge instead of a jagged binary cutout. */
internal fun PersonMask.toSoftAlpha(threshold: Float, transitionWidth: Float): ByteArray {
    // Use Double for the interpolation so the exact threshold midpoint remains 50% alpha;
    // Float rounding can otherwise turn 127.5 into 127 on some runtimes.
    val halfWidth = transitionWidth.toDouble().coerceIn(0.01, 1.0) / 2.0
    val low = (threshold.toDouble() - halfWidth).coerceIn(0.0, 1.0)
    val high = (threshold.toDouble() + halfWidth).coerceIn(low + 0.0001, 1.0)
    return ByteArray(confidence.size) { index ->
        val value = confidence[index].toDouble().coerceIn(0.0, 1.0)
        val t = ((value - low) / (high - low)).coerceIn(0.0, 1.0)
        val smooth = t * t * (3.0 - 2.0 * t)
        (smooth * 255.0).roundToInt().coerceIn(0, 255).toByte()
    }
}
