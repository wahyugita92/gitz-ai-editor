package com.gitz.aieditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Matrix
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import com.google.android.gms.tasks.Tasks

/**
 * Isolated, short-form Remove Background exporter.
 * It does not use or modify the editor's normal render pipeline.
 */
internal object BackgroundVideoMp4Renderer {
    private const val TAG = "GitzRemoveBgDiag"
    private const val MAX_DURATION_US = 5_000_000L
    private const val OUTPUT_FRAME_RATE = 25
    private const val FRAME_INTERVAL_US = 1_000_000L / OUTPUT_FRAME_RATE // 40 ms, 25 fps
    private const val OUTPUT_MAX_DIMENSION = 1920
    private const val SEGMENTATION_MAX_DIMENSION = 480
    private const val OUTPUT_BIT_RATE = 4_000_000
    private const val MIME = "video/avc"

    fun render(
        context: Context,
        sourceUri: Uri,
        background: Bitmap?,
        output: File,
        onProgress: (Int) -> Unit = {},
        diagnosticOutput: File? = null,
        onOutputDimensions: (Int, Int) -> Unit = { _, _ -> },
        sourceStartMs: Long = 0L,
        sourceEndMs: Long? = null,
        maxDurationMs: Long? = 5_000L,
        backgroundVideoUri: Uri? = null
    ) {
        require(output.parentFile?.exists() == true) { "Output folder is unavailable." }
        require(background != null || backgroundVideoUri != null) {
            "Choose either an image or video replacement background."
        }
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        var frameDecoder: SequentialVideoFrameDecoder? = null
        var backgroundVideoSource: LoopingBackgroundFrameSource? = null
        val processor = SelfieSegmentationProcessor(SEGMENTATION_MAX_DIMENSION)
        var encoder: MediaCodec? = null
        var surfaceInput: BackgroundVideoSurfaceInput? = null
        var muxer: MediaMuxer? = null
        var preparedBackgroundFrame: Bitmap? = null
        val diagnosticReport = StringBuilder()
        fun recordDiagnostic(message: String) {
            diagnosticReport.append(message).append('\n')
            Log.i(TAG, message)
        }
        try {
            retriever.setDataSource(context, sourceUri)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull()?.coerceAtLeast(1L)
                ?: error("Could not read the source video duration.")
            val rotationDegrees = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull()?.let { ((it % 360) + 360) % 360 } ?: 0
            require(rotationDegrees % 90 == 0) { "Unsupported video rotation: $rotationDegrees degrees." }
            val sourceStartUs = TimeUnit.MILLISECONDS.toMicros(sourceStartMs.coerceIn(0L, durationMs - 1L))
            val requestedEndMs = (sourceEndMs ?: durationMs).coerceIn(sourceStartMs.coerceAtMost(durationMs - 1L) + 1L, durationMs)
            val sourceEndUs = TimeUnit.MILLISECONDS.toMicros(requestedEndMs)
            val requestedDurationUs = (sourceEndUs - sourceStartUs).coerceAtLeast(1L)
            val durationUs = maxDurationMs?.let { cap ->
                minOf(requestedDurationUs, TimeUnit.MILLISECONDS.toMicros(cap.coerceAtLeast(1L)))
            } ?: requestedDurationUs
            extractor.setDataSource(context, sourceUri, null)
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            var videoTrack = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && audioTrack < 0) {
                    audioTrack = i
                    audioFormat = trackFormat
                } else if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i
                    videoFormat = trackFormat
                }
            }
            require(videoTrack >= 0 && videoFormat != null) { "Could not find a decodable video track." }
            frameDecoder = SequentialVideoFrameDecoder(context, sourceUri, videoTrack, videoFormat)

            // Use the exact MediaCodec decoder path used by the export loop to
            // determine dimensions. MediaMetadataRetriever may auto-rotate its
            // bitmap on some devices, while MediaCodec output is commonly raw.
            val firstRawDecoded = frameDecoder!!.frameAt(sourceStartUs)
                ?: error("Could not decode the first video frame.")
            var pendingFirstFrame: Bitmap? = orientAndScaleEven(firstRawDecoded, rotationDegrees)
            if (pendingFirstFrame !== firstRawDecoded) firstRawDecoded.recycle()
            val width = pendingFirstFrame!!.width
            val height = pendingFirstFrame!!.height
            // Reuse the full-resolution ARGB scratch buffer for every frame in this export.
            val compositePixels = IntArray(width * height)
            onOutputDimensions(width, height)
            // The chosen background and output dimensions stay constant for this export.
            // Rasterize its scale/crop once rather than repeating filtered scaling per frame.
            preparedBackgroundFrame = if (backgroundVideoUri == null) {
                prepareBackgroundFrame(background!!, width, height)
            } else {
                backgroundVideoSource = LoopingBackgroundFrameSource(context, backgroundVideoUri, width, height)
                null
            }

            val format = MediaFormat.createVideoFormat(MIME, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, OUTPUT_BIT_RATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, OUTPUT_FRAME_RATE)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MIME)
            val capabilities = encoder.codecInfo.getCapabilitiesForType(MIME)
            require(capabilities.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)) {
                "This device's video encoder does not support Surface input."
            }
            val videoCapabilities = capabilities.videoCapabilities
                ?: error("This device's H.264 encoder has no video capability information.")
            require(videoCapabilities.areSizeAndRateSupported(width, height, OUTPUT_FRAME_RATE.toDouble())) {
                "This device's H.264 encoder does not support ${width}x${height} at ${OUTPUT_FRAME_RATE} FPS."
            }
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()
            surfaceInput = BackgroundVideoSurfaceInput(inputSurface, width, height)
            recordDiagnostic("ENCODER_INPUT_MODE=surface width=${width} height=${height}")
            recordDiagnostic("START codec=${encoder.codecInfo.name} size=${width}x${height} durationUs=${durationUs} frameCount=${((durationUs + FRAME_INTERVAL_US - 1) / FRAME_INTERVAL_US).coerceAtLeast(1)}")

            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerAudioTrack = if (audioFormat != null) muxer.addTrack(audioFormat) else -1
            var muxerVideoTrack = -1
            var muxerStarted = false
            var videoDone = false
            var frameIndex = 0
            var maskCoordinateMap: MaskCoordinateMap? = null
            var queuedInputFrames = 0
            var outputVideoSamples = 0
            var lastOutputPtsUs = -1L
            val stageTotalsNs = linkedMapOf(
                "decode_rotate_scale" to 0L,
                "decoder_wait" to 0L,
                "rotate" to 0L,
                "scale" to 0L,
                "segmentation" to 0L,
                "composition" to 0L,
                "egl_submit" to 0L,
                "encoder_drain" to 0L
            )
            val stageMaxNs = stageTotalsNs.keys.associateWith { 0L }.toMutableMap()
            fun recordStage(name: String, startedNs: Long) {
                val elapsed = (System.nanoTime() - startedNs).coerceAtLeast(0L)
                stageTotalsNs[name] = (stageTotalsNs[name] ?: 0L) + elapsed
                stageMaxNs[name] = maxOf(stageMaxNs[name] ?: 0L, elapsed)
            }
            val frameCount = ((durationUs + FRAME_INTERVAL_US - 1) / FRAME_INTERVAL_US).toInt()
                .coerceAtLeast(1)
            val info = MediaCodec.BufferInfo()

            fun startMuxerIfReady() {
                if (!muxerStarted && muxerVideoTrack >= 0) {
                    muxer!!.start()
                    muxerStarted = true
                }
            }

            fun drainEncoder(timeoutUs: Long) {
                var outputIndex = encoder!!.dequeueOutputBuffer(info, timeoutUs)
                while (outputIndex >= 0) {
                    val encoded = encoder!!.getOutputBuffer(outputIndex)
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && encoded != null) {
                        startMuxerIfReady()
                        check(muxerStarted) { "MP4 muxer did not start." }
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        muxer!!.writeSampleData(muxerVideoTrack, encoded, info)
                        outputVideoSamples++
                        val monotonic = lastOutputPtsUs < 0L || info.presentationTimeUs > lastOutputPtsUs
                        recordDiagnostic("OUTPUT sample=${outputVideoSamples} ptsUs=${info.presentationTimeUs} size=${info.size} monotonic=${monotonic}")
                        lastOutputPtsUs = info.presentationTimeUs
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) videoDone = true
                    encoder!!.releaseOutputBuffer(outputIndex, false)
                    outputIndex = encoder!!.dequeueOutputBuffer(info, 0)
                }
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    check(muxerVideoTrack < 0) { "Encoder output format changed more than once." }
                    muxerVideoTrack = muxer!!.addTrack(encoder!!.outputFormat)
                    startMuxerIfReady()
                }
            }

            while (frameIndex < frameCount) {
                val ptsUs = frameIndex * FRAME_INTERVAL_US
                val decodeStartedNs = System.nanoTime()
                val raw = if (frameIndex == 0) {
                    pendingFirstFrame.also { pendingFirstFrame = null }
                        ?: error("The first decoded frame was unavailable.")
                } else {
                    val decoderWaitStartedNs = System.nanoTime()
                    val decoded = frameDecoder!!.frameAt(sourceStartUs + ptsUs)
                        ?: error("Could not decode video frame at ${ptsUs / 1_000} ms.")
                    recordStage("decoder_wait", decoderWaitStartedNs)
                    val transformStartedNs = System.nanoTime()
                    val transformed = orientAndScaleEven(decoded, rotationDegrees)
                    if (transformed !== decoded) decoded.recycle()
                    recordStage("rotate", transformStartedNs)
                    transformed
                }
                recordStage("decode_rotate_scale", decodeStartedNs)

                try {
                    val segmentationStartedNs = System.nanoTime()
                    val mask = try {
                        Tasks.await(processor.process(raw))
                    } finally {
                        recordStage("segmentation", segmentationStartedNs)
                    }
                    val coordinateMap = maskCoordinateMap
                        ?: createMaskCoordinateMap(raw.width, raw.height, mask.width, mask.height)
                            .also { maskCoordinateMap = it }
                    val compositionStartedNs = System.nanoTime()
                    val frameBackground = backgroundVideoSource?.frameAt(ptsUs) ?: preparedBackgroundFrame!!
                    val composed = try {
                        compositeWithMask(raw, frameBackground, mask, coordinateMap, compositePixels)
                    } finally {
                        if (backgroundVideoSource != null && !frameBackground.isRecycled) frameBackground.recycle()
                        recordStage("composition", compositionStartedNs)
                    }
                    try {
                        val eglStartedNs = System.nanoTime()
                        surfaceInput!!.drawFrame(composed, ptsUs * 1_000L)
                        recordStage("egl_submit", eglStartedNs)
                        queuedInputFrames++
                        recordDiagnostic("INPUT idx=${frameIndex} ptsUs=${ptsUs} inputMode=surface")
                    } finally {
                        composed.recycle()
                    }
                } finally {
                    // Also release the decoded frame if segmentation or composition fails.
                    if (!raw.isRecycled) raw.recycle()
                }
                frameIndex++
                onProgress((frameIndex * 85 / frameCount).coerceIn(1, 85))
                val drainStartedNs = System.nanoTime()
                drainEncoder(10_000)
                recordStage("encoder_drain", drainStartedNs)
            }

            pendingFirstFrame?.recycle()
            pendingFirstFrame = null
            surfaceInput?.close()
            surfaceInput = null
            encoder!!.signalEndOfInputStream()
            while (!videoDone) {
                drainEncoder(10_000)
            }

            if (audioTrack >= 0 && muxerStarted) {
                extractor.selectTrack(audioTrack)
                extractor.seekTo(sourceStartUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val audioInfo = MediaCodec.BufferInfo()
                val buffer = ByteBuffer.allocate(256 * 1024)
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val pts = extractor.sampleTime
                    if (pts < 0) break
                    if (pts < sourceStartUs) {
                        if (!extractor.advance()) break
                        continue
                    }
                    if (pts >= sourceStartUs + durationUs) break
                    audioInfo.set(0, size, pts - sourceStartUs, extractor.sampleFlags)
                    buffer.position(0)
                    buffer.limit(size)
                    muxer!!.writeSampleData(muxerAudioTrack, buffer, audioInfo)
                    if (!extractor.advance()) break
                }
            }
            check(muxerStarted) { "No MP4 video samples were produced." }
            val timingSummary = stageTotalsNs.entries.joinToString(" ") { (name, total) ->
                val averageMs = if (frameCount > 0) total / frameCount / 1_000_000.0 else 0.0
                val maxMs = (stageMaxNs[name] ?: 0L) / 1_000_000.0
                "${name}AvgMs=${"%.2f".format(java.util.Locale.US, averageMs)} ${name}MaxMs=${"%.2f".format(java.util.Locale.US, maxMs)}"
            }
            val decoderStats = frameDecoder!!.diagnostics()
            recordDiagnostic("YUV_DIAG nativeFrames=${decoderStats.nativeFrames} fallbackFrames=${decoderStats.fallbackFrames} nativeMs=${decoderStats.nativeNs / 1_000_000.0} fallbackMs=${decoderStats.fallbackNs / 1_000_000.0} bitmapCopyMs=${decoderStats.bitmapCopyNs / 1_000_000.0}")
            recordDiagnostic("TIMING frameCount=${frameCount} ${timingSummary}")
            recordDiagnostic("SUMMARY queuedInputFrames=${queuedInputFrames} outputVideoSamples=${outputVideoSamples} expectedFrames=${frameCount} lastOutputPtsUs=${lastOutputPtsUs}")
            onProgress(100)
        } catch (failure: Exception) {
            recordDiagnostic("FAILURE type=${failure.javaClass.name} message=${failure.message}")
            output.delete()
            throw failure
        } finally {
            try {
                diagnosticOutput?.writeText(diagnosticReport.toString())
            } catch (_: Exception) {
                // Diagnostic persistence must never interrupt export cleanup.
            }
            try { surfaceInput?.close() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            encoder?.release()
            try { muxer?.stop() } catch (_: Exception) {}
            muxer?.release()
            try { frameDecoder?.close() } catch (_: Exception) {}
            try { backgroundVideoSource?.close() } catch (_: Exception) {}
            extractor.release()
            retriever.release()
            processor.close()
            try { preparedBackgroundFrame?.recycle() } catch (_: Exception) {}
        }
    }


    /**
     * Sequentially decodes a replacement video. A shorter background loops from
     * its beginning; a longer one naturally stops at the foreground duration.
     * A fresh decoder is created only when the requested timestamp wraps.
     */
    private class LoopingBackgroundFrameSource(
        private val context: Context,
        private val uri: Uri,
        private val outputWidth: Int,
        private val outputHeight: Int
    ) {
        private val retriever = MediaMetadataRetriever()
        private val durationUs: Long
        private val rotationDegrees: Int
        private val videoTrack: Int
        private val videoFormat: MediaFormat
        private var decoder: SequentialVideoFrameDecoder
        private var previousTargetUs = -1L

        init {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(1L)
                ?: error("Could not read replacement background video duration.")
            durationUs = TimeUnit.MILLISECONDS.toMicros(durationMs).coerceAtLeast(1L)
            rotationDegrees = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull()?.let { ((it % 360) + 360) % 360 } ?: 0
            require(rotationDegrees % 90 == 0) {
                "Unsupported replacement background rotation: $rotationDegrees degrees."
            }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                var foundTrack = -1
                var foundFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val candidate = extractor.getTrackFormat(i)
                    if (candidate.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                        foundTrack = i
                        foundFormat = candidate
                        break
                    }
                }
                require(foundTrack >= 0 && foundFormat != null) {
                    "Could not find a video track in the replacement background."
                }
                videoTrack = foundTrack
                videoFormat = foundFormat!!
            } finally {
                extractor.release()
            }
            decoder = createDecoder()
        }

        private fun createDecoder() = SequentialVideoFrameDecoder(context, uri, videoTrack, videoFormat)

        fun frameAt(foregroundPtsUs: Long): Bitmap {
            val targetUs = foregroundPtsUs % durationUs
            if (previousTargetUs >= 0L && targetUs < previousTargetUs) {
                decoder.close()
                decoder = createDecoder()
            }
            val decoded = decoder.frameAt(targetUs)
                ?: error("Could not decode replacement background at ${targetUs / 1_000} ms.")
            previousTargetUs = targetUs
            val oriented = orientAndScaleEven(decoded, rotationDegrees)
            if (oriented !== decoded) decoded.recycle()
            return try {
                prepareBackgroundFrame(oriented, outputWidth, outputHeight)
            } finally {
                oriented.recycle()
            }
        }

        fun close() {
            decoder.close()
            retriever.release()
        }
    }
    /**
     * Decodes the source sequentially with MediaCodec. MediaMetadataRetriever on
     * some Android 8.x vendor builds can return the same bitmap for every timestamp.
     */
    private class SequentialVideoFrameDecoder(
        context: Context,
        sourceUri: Uri,
        videoTrack: Int,
        sourceFormat: MediaFormat
    ) {
        private val extractor = MediaExtractor()
        private val decoder: MediaCodec
        private var inputEos = false
        private var outputEos = false
        private var previousBitmap: Bitmap? = null
        private var previousPtsUs = -1L
        // Keep an independent copy of the most recently delivered frame so a
        // short/early EOS can still satisfy the final requested timestamp.
        private var lastDeliveredBitmap: Bitmap? = null
        private var nativeFrames = 0
        private var fallbackFrames = 0
        private var nativeConversionNs = 0L
        private var fallbackConversionNs = 0L
        private var bitmapCopyNs = 0L
        // Reuse the fallback conversion buffer across frames to avoid allocating
        // a full-frame IntArray on every decoder output.
        private var fallbackPixels: IntArray? = null
        // Reuse the native YUV conversion output buffer across decoded frames.
        private var nativePixels: IntArray? = null

        data class DecoderDiagnostics(
            val nativeFrames: Int,
            val fallbackFrames: Int,
            val nativeNs: Long,
            val fallbackNs: Long,
            val bitmapCopyNs: Long
        )

        fun diagnostics() = DecoderDiagnostics(
            nativeFrames, fallbackFrames, nativeConversionNs, fallbackConversionNs, bitmapCopyNs
        )

        init {
            extractor.setDataSource(context, sourceUri, null)
            extractor.selectTrack(videoTrack)
            val mime = sourceFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Video MIME type is unavailable.")
            decoder = MediaCodec.createDecoderByType(mime)
            sourceFormat.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            decoder.configure(sourceFormat, null, null, 0)
            decoder.start()
        }

        fun frameAt(targetPtsUs: Long): Bitmap? {
            val info = MediaCodec.BufferInfo()
            while (!outputEos) {
                if (!inputEos) {
                    val inputIndex = decoder.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val input = decoder.getInputBuffer(inputIndex)
                            ?: error("Video decoder input buffer is unavailable.")
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(
                                inputIndex, 0, 0,
                                extractor.sampleTime.coerceAtLeast(0L),
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEos = true
                        } else {
                            decoder.queueInputBuffer(
                                inputIndex, 0, size, extractor.sampleTime, extractor.sampleFlags
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)
                if (outputIndex >= 0) {
                    val isEos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    var current: Bitmap? = null
                    val currentPts = info.presentationTimeUs
                    if (info.size > 0) {
                        val image = decoder.getOutputImage(outputIndex)
                        if (image != null) {
                            current = try {
                                imageToBitmap(image)
                            } finally {
                                image.close()
                            }
                        }
                    }
                    decoder.releaseOutputBuffer(outputIndex, false)

                    if (current != null) {
                        if (currentPts >= targetPtsUs) {
                            val prior = previousBitmap
                            val selected = if (
                                prior != null &&
                                kotlin.math.abs(previousPtsUs - targetPtsUs) <=
                                kotlin.math.abs(currentPts - targetPtsUs)
                            ) prior else current
                            if (selected === prior) current.recycle() else prior?.recycle()
                            previousBitmap = null
                            cacheLastDeliveredFrame(selected)
                            return selected
                        }
                        previousBitmap?.recycle()
                        previousBitmap = current
                        previousPtsUs = currentPts
                    }
                    if (isEos) {
                        outputEos = true
                        val last = previousBitmap
                        previousBitmap = null
                        if (last != null) {
                            cacheLastDeliveredFrame(last)
                            return last
                        }
                        // Some device decoders signal EOS without delivering a
                        // bitmap for the final requested timestamp. Reuse the last
                        // valid frame rather than failing the entire export.
                        val copyStartedNs = System.nanoTime()
                        val result = lastDeliveredBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                        bitmapCopyNs += System.nanoTime() - copyStartedNs
                        return result
                    }
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // Output images are retrieved from the codec for each decoded frame.
                }
            }
            val last = previousBitmap
            previousBitmap = null
            if (last != null) {
                cacheLastDeliveredFrame(last)
                return last
            }
            val copyStartedNs = System.nanoTime()
            val result = lastDeliveredBitmap?.copy(Bitmap.Config.ARGB_8888, false)
            bitmapCopyNs += System.nanoTime() - copyStartedNs
            return result
        }

        private fun cacheLastDeliveredFrame(frame: Bitmap) {
            val copyStartedNs = System.nanoTime()
            val cached = try {
                frame.copy(Bitmap.Config.ARGB_8888, false)
                    ?: error("Could not cache the last decoded video frame.")
            } catch (failure: Throwable) {
                // The frame has been detached from decoder ownership; release it
                // here if making the retained fallback copy fails.
                if (!frame.isRecycled) frame.recycle()
                throw failure
            } finally {
                bitmapCopyNs += System.nanoTime() - copyStartedNs
            }
            lastDeliveredBitmap?.recycle()
            lastDeliveredBitmap = cached
        }

        fun close() {
            previousBitmap?.recycle()
            previousBitmap = null
            lastDeliveredBitmap?.recycle()
            lastDeliveredBitmap = null
            fallbackPixels = null
            nativePixels = null
            try { decoder.stop() } catch (_: Exception) {}
            decoder.release()
            extractor.release()
        }

        private fun imageToBitmap(image: android.media.Image): Bitmap {
            val nativeStartedNs = System.nanoTime()
            val crop = image.cropRect
            val nativePixelCount = crop.width() * crop.height()
            val reusableNativePixels = nativePixels?.takeIf { it.size == nativePixelCount }
                ?: IntArray(nativePixelCount).also { nativePixels = it }
            val nativeBitmap = BackgroundYuvConverter.convert(image, reusableNativePixels)
            val nativeElapsedNs = System.nanoTime() - nativeStartedNs
            if (nativeBitmap != null) {
                nativeFrames++
                nativeConversionNs += nativeElapsedNs
                return nativeBitmap
            }
            val fallbackStartedNs = System.nanoTime()
            val width = crop.width()
            val height = crop.height()
            require(image.planes.size >= 3) { "Decoder did not provide a YUV image." }
            val yPlane = image.planes[0]
            val uPlane = image.planes[1]
            val vPlane = image.planes[2]
            val yBuffer = yPlane.buffer
            val uBuffer = uPlane.buffer
            val vBuffer = vPlane.buffer
            val yBase = yBuffer.position()
            val uBase = uBuffer.position()
            val vBase = vBuffer.position()
            val pixelCount = width * height
            val pixels = fallbackPixels?.takeIf { it.size == pixelCount }
                ?: IntArray(pixelCount).also { fallbackPixels = it }
            for (row in 0 until height) {
                val sourceY = row + crop.top
                for (col in 0 until width) {
                    val sourceX = col + crop.left
                    val y = yBuffer.get(
                        yBase + sourceY * yPlane.rowStride + sourceX * yPlane.pixelStride
                    ).toInt() and 0xff
                    val uvX = sourceX / 2
                    val uvY = sourceY / 2
                    val u = (uBuffer.get(
                        uBase + uvY * uPlane.rowStride + uvX * uPlane.pixelStride
                    ).toInt() and 0xff) - 128
                    val v = (vBuffer.get(
                        vBase + uvY * vPlane.rowStride + uvX * vPlane.pixelStride
                    ).toInt() and 0xff) - 128
                    val c = (y - 16).coerceAtLeast(0)
                    val r = ((298 * c + 409 * v + 128) shr 8).coerceIn(0, 255)
                    val g = ((298 * c - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255)
                    val b = ((298 * c + 516 * u + 128) shr 8).coerceIn(0, 255)
                    pixels[row * width + col] =
                        (0xff shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            fallbackFrames++
            fallbackConversionNs += System.nanoTime() - fallbackStartedNs
            return bitmap
        }
    }

    /**
     * Applies source rotation and output sizing in one bitmap transform, avoiding
     * an intermediate full-resolution bitmap when rotation metadata is present.
     */
    private fun orientAndScaleEven(source: Bitmap, rotationDegrees: Int): Bitmap {
        // Rotation by 90/270 swaps the dimensions, but not the longest edge.
        val scale = OUTPUT_MAX_DIMENSION.toFloat() / maxOf(source.width, source.height)
        val targetWidth = ((source.width * scale).toInt().coerceAtLeast(2) / 2) * 2
        val targetHeight = ((source.height * scale).toInt().coerceAtLeast(2) / 2) * 2
        if (rotationDegrees == 0) {
            return if (source.width == targetWidth && source.height == targetHeight) source
            else Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
        }
        val matrix = Matrix().apply {
            postRotate(rotationDegrees.toFloat())
            postScale(scale, scale)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private data class MaskCoordinateMap(
        val x: IntArray,
        val y: IntArray
    )

    /**
     * Mask and output dimensions remain constant during one export. Precompute
     * the exact center-sampling coordinates instead of recalculating them for
     * every output pixel in every frame.
     */
    private fun createMaskCoordinateMap(
        sourceWidth: Int,
        sourceHeight: Int,
        maskWidth: Int,
        maskHeight: Int
    ): MaskCoordinateMap {
        val xMap = IntArray(sourceWidth) { x ->
            (((x + 0.5f) * maskWidth) / sourceWidth).toInt().coerceIn(0, maskWidth - 1)
        }
        val yMap = IntArray(sourceHeight) { y ->
            (((y + 0.5f) * maskHeight) / sourceHeight).toInt().coerceIn(0, maskHeight - 1)
        }
        return MaskCoordinateMap(xMap, yMap)
    }

    private fun prepareBackgroundFrame(background: Bitmap, width: Int, height: Int): Bitmap {
        val prepared = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(prepared)
        val scale = maxOf(width.toFloat() / background.width, height.toFloat() / background.height)
        val dw = background.width * scale
        val dh = background.height * scale
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            background,
            null,
            RectF((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f),
            paint
        )
        return prepared
    }

    private fun compositeWithMask(
        source: Bitmap,
        backgroundFrame: Bitmap,
        mask: PersonMask,
        coordinateMap: MaskCoordinateMap,
        foreground: IntArray
    ): Bitmap {
        // Keep Android's canonical Bitmap pixel conversion path. getPixels() returns
        // unpremultiplied ARGB and setPixels() applies Android's premultiplication,
        // avoiding direct byte-order/alpha-premultiplication artifacts.
        require(foreground.size == source.width * source.height)
        source.getPixels(foreground, 0, source.width, 0, 0, source.width, source.height)
        val nativeApplied = BackgroundYuvConverter.applyMask(
            foreground,
            mask.confidence,
            coordinateMap.x,
            coordinateMap.y,
            source.width,
            source.height,
            mask.width
        )
        if (!nativeApplied) {
            for (y in 0 until source.height) {
                val maskRowOffset = coordinateMap.y[y] * mask.width
                val sourceRowOffset = y * source.width
                for (x in 0 until source.width) {
                    val index = sourceRowOffset + x
                    val alpha = (mask.confidence[maskRowOffset + coordinateMap.x[x]]
                        .coerceIn(0f, 1f) * 255f).toInt()
                    foreground[index] = (foreground[index] and 0x00FFFFFF) or (alpha shl 24)
                }
            }
        }
        source.setPixels(foreground, 0, source.width, 0, 0, source.width, source.height)

        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(backgroundFrame, 0f, 0f, paint)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    /** Converts ARGB pixels to NV12 (Y followed by interleaved U/V). */
    private fun bitmapToNv12(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val output = ByteArray(width * height * 3 / 2)
        var yIndex = 0
        var uvIndex = width * height
        for (row in 0 until height) {
            for (col in 0 until width) {
                val color = pixels[row * width + col]
                val r = (color shr 16) and 0xff
                val g = (color shr 8) and 0xff
                val b = color and 0xff
                output[yIndex++] = ((66 * r + 129 * g + 25 * b + 128 shr 8) + 16).coerceIn(0, 255).toByte()
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128 shr 8) + 128).coerceIn(0, 255)
                    val v = ((112 * r - 94 * g - 18 * b + 128 shr 8) + 128).coerceIn(0, 255)
                    output[uvIndex++] = u.toByte()
                    output[uvIndex++] = v.toByte()
                }
            }
        }
        return output
    }
}
