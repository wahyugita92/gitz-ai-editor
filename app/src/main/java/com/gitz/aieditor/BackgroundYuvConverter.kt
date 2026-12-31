package com.gitz.aieditor

import android.graphics.Bitmap
import android.media.Image

/**
 * Native fast path for converting MediaCodec YUV_420_888 frames to ARGB.
 * Returns null when the native library or direct plane buffers are unavailable.
 */
internal object BackgroundYuvConverter {
    private val available = try {
        System.loadLibrary("gitz_whisper")
        true
    } catch (_: Throwable) {
        false
    }

    private external fun nativeApplyMask(\n        source: Bitmap,\n        confidence: FloatArray,\n        maskWidth: Int,\n        maskHeight: Int\n    ): Boolean\n\n    private external fun nativeConvert(
        y: java.nio.ByteBuffer,
        u: java.nio.ByteBuffer,
        v: java.nio.ByteBuffer,
        width: Int,
        height: Int,
        cropLeft: Int,
        cropTop: Int,
        yRowStride: Int,
        yPixelStride: Int,
        uRowStride: Int,
        uPixelStride: Int,
        vRowStride: Int,
        vPixelStride: Int,
        yPosition: Int,
        uPosition: Int,
        vPosition: Int
    ): IntArray?

    fun applyMask(source: Bitmap, confidence: FloatArray, maskWidth: Int, maskHeight: Int): Boolean {\n        if (!available || !source.isMutable) return false\n        return try { nativeApplyMask(source, confidence, maskWidth, maskHeight) } catch (_: Throwable) { false }\n    }\n\n    fun convert(image: Image): Bitmap? {
        if (!available || image.planes.size < 3) return null
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val y = image.planes[0]
        val u = image.planes[1]
        val v = image.planes[2]
        return try {
            val pixels = nativeConvert(
                y.buffer, u.buffer, v.buffer,
                width, height, crop.left, crop.top,
                y.rowStride, y.pixelStride,
                u.rowStride, u.pixelStride,
                v.rowStride, v.pixelStride,
                y.buffer.position(), u.buffer.position(), v.buffer.position()
            ) ?: return null
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            null
        }
    }
}
