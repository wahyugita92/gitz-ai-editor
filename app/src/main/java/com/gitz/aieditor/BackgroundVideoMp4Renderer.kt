package com.gitz.aieditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
import java.util.zip.CRC32
import com.google.android.gms.tasks.Tasks

/**
 * Isolated, short-form Remove Background exporter.
 * It does not use or modify the editor's normal render pipeline.
 */
internal object BackgroundVideoMp4Renderer {
    private const val TAG = "GitzRemoveBgDiag"
    private const val MAX_DURATION_US = 5_000_000L
    private const val FRAME_INTERVAL_US = 100_000L // 10 fps
    private const val MAX_DIMENSION = 480
    private const val MIME = "video/avc"

    fun render(
        context: Context,
        sourceUri: Uri,
        background: Bitmap,
        output: File,
        onProgress: (Int) -> Unit = {},
        diagnosticOutput: File? = null
    ) {
        require(output.parentFile?.exists() == true) { "Output folder is unavailable." }
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        var frameDecoder: SequentialVideoFrameDecoder? = null
        val processor = SelfieSegmentationProcessor(MAX_DIMENSION)
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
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
            val durationUs = minOf(TimeUnit.MILLISECONDS.toMicros(durationMs), MAX_DURATION_US)
            val first = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: error("Could not decode the first video frame.")
            val scaledFirst = scaleEven(first)
            if (scaledFirst !== first) first.recycle()
            val width = scaledFirst.width
            val height = scaledFirst.height
            scaledFirst.recycle()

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

            val format = MediaFormat.createVideoFormat(MIME, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)
                setInteger(MediaFormat.KEY_BIT_RATE, 1_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 10)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MIME)
            val capabilities = encoder.codecInfo.getCapabilitiesForType(MIME)
            require(capabilities.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)) {
                "This device's video encoder does not support the required YUV format."
            }
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val encoderInputFormat = try {
                encoder.inputFormat
            } catch (failure: Exception) {
                null
            }
            if (encoderInputFormat != null) {
                fun inputFormatValue(key: String): String =
                    if (encoderInputFormat.containsKey(key)) encoderInputFormat.getInteger(key).toString()
                    else "n/a"
                recordDiagnostic(
                    "ENCODER_INPUT_FORMAT width=${inputFormatValue(MediaFormat.KEY_WIDTH)} " +
                        "height=${inputFormatValue(MediaFormat.KEY_HEIGHT)} " +
                        "colorFormat=${inputFormatValue(MediaFormat.KEY_COLOR_FORMAT)} " +
                        "stride=${inputFormatValue(MediaFormat.KEY_STRIDE)} " +
                        "sliceHeight=${inputFormatValue(MediaFormat.KEY_SLICE_HEIGHT)}"
                )
            } else {
                recordDiagnostic("ENCODER_INPUT_FORMAT unavailable")
            }
            recordDiagnostic("START codec=${encoder.codecInfo.name} size=${width}x${height} durationUs=${durationUs} frameCount=${((durationUs + FRAME_INTERVAL_US - 1) / FRAME_INTERVAL_US).coerceIn(1, 50)}")

            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerAudioTrack = if (audioFormat != null) muxer.addTrack(audioFormat) else -1
            var muxerVideoTrack = -1
            var muxerStarted = false
            var videoDone = false
            var inputEosQueued = false
            var frameIndex = 0
            var queuedInputFrames = 0
            var outputVideoSamples = 0
            var lastOutputPtsUs = -1L
            val frameCount = ((durationUs + FRAME_INTERVAL_US - 1) / FRAME_INTERVAL_US).toInt()
                .coerceIn(1, 50)
            val info = MediaCodec.BufferInfo()

            fun startMuxerIfReady() {
                if (!muxerStarted && muxerVideoTrack >= 0) {
                    muxer!!.start()
                    muxerStarted = true
                }
            }

            while (!videoDone) {
                if (frameIndex < frameCount) {
                    val inputIndex = encoder.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val ptsUs = frameIndex * FRAME_INTERVAL_US
                        val raw = frameDecoder!!.frameAt(ptsUs)
                            ?: error("Could not decode video frame at ${ptsUs / 1_000} ms.")
                        val frame = scaleEven(raw)
                        if (frame !== raw) raw.recycle()
                        val sourceCrc = bitmapCrc32(frame)
                        val composed = try {
                            val mask = Tasks.await(processor.process(frame))
                            compositeWithMask(frame, background, mask)
                        } finally {
                            frame.recycle()
                        }
                        try {
                            val composedCrc = bitmapCrc32(composed)
                            val input = encoder.getInputBuffer(inputIndex)
                                ?: error("Video encoder input buffer is unavailable.")
                            input.clear()
                            val inputCapacity = input.remaining()
                            val yuv = bitmapToNv12(composed)
                            require(yuv.size <= input.remaining()) { "Frame exceeds encoder input capacity." }
                            input.put(yuv)
                            encoder.queueInputBuffer(inputIndex, 0, yuv.size, ptsUs, 0)
                            queuedInputFrames++
                            recordDiagnostic("INPUT idx=${frameIndex} ptsUs=${ptsUs} sourceCrc=${sourceCrc} composedCrc=${composedCrc} yuvBytes=${yuv.size} inputCapacity=${inputCapacity}")
                        } finally {
                            composed.recycle()
                        }
                        frameIndex++
                        onProgress((frameIndex * 85 / frameCount).coerceIn(1, 85))
                    } else {
                        Thread.sleep(3)
                    }
                } else if (!inputEosQueued) {
                    // Queue EOS exactly once. Repeated EOS buffers can terminate or
                    // confuse encoders on some Android 8.x hardware implementations.
                    val inputIndex = encoder.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        encoder.queueInputBuffer(
                            inputIndex, 0, 0, durationUs,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        inputEosQueued = true
                    }
                }

                var outputIndex = encoder.dequeueOutputBuffer(info, 10_000)
                while (outputIndex >= 0) {
                    val encoded = encoder.getOutputBuffer(outputIndex)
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
                    encoder.releaseOutputBuffer(outputIndex, false)
                    outputIndex = encoder.dequeueOutputBuffer(info, 0)
                }
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    muxerVideoTrack = muxer!!.addTrack(encoder.outputFormat)
                    startMuxerIfReady()
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                    // ByteBuffer access is refreshed on each dequeue.
                }
            }

            if (audioTrack >= 0 && muxerStarted) {
                extractor.selectTrack(audioTrack)
                extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val audioInfo = MediaCodec.BufferInfo()
                val buffer = ByteBuffer.allocate(256 * 1024)
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val pts = extractor.sampleTime
                    if (pts < 0 || pts > durationUs) break
                    audioInfo.set(0, size, pts, extractor.sampleFlags)
                    buffer.position(0)
                    buffer.limit(size)
                    muxer!!.writeSampleData(muxerAudioTrack, buffer, audioInfo)
                    if (!extractor.advance()) break
                }
            }
            check(muxerStarted) { "No MP4 video samples were produced." }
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
            try { encoder?.stop() } catch (_: Exception) {}
            encoder?.release()
            try { muxer?.stop() } catch (_: Exception) {}
            muxer?.release()
            try { frameDecoder?.close() } catch (_: Exception) {}
            extractor.release()
            retriever.release()
            processor.close()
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
                            lastDeliveredBitmap?.recycle()
                            lastDeliveredBitmap = selected.copy(Bitmap.Config.ARGB_8888, false)
                                ?: error("Could not cache the last decoded video frame.")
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
                            lastDeliveredBitmap?.recycle()
                            lastDeliveredBitmap = last.copy(Bitmap.Config.ARGB_8888, false)
                                ?: error("Could not cache the final decoded video frame.")
                            return last
                        }
                        // Some device decoders signal EOS without delivering a
                        // bitmap for the final requested timestamp. Reuse the last
                        // valid frame rather than failing the entire export.
                        return lastDeliveredBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                    }
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // Output images are retrieved from the codec for each decoded frame.
                }
            }
            val last = previousBitmap
            previousBitmap = null
            if (last != null) {
                lastDeliveredBitmap?.recycle()
                lastDeliveredBitmap = last.copy(Bitmap.Config.ARGB_8888, false)
                    ?: error("Could not cache the last decoded video frame.")
                return last
            }
            return lastDeliveredBitmap?.copy(Bitmap.Config.ARGB_8888, false)
        }

        fun close() {
            previousBitmap?.recycle()
            previousBitmap = null
            lastDeliveredBitmap?.recycle()
            lastDeliveredBitmap = null
            try { decoder.stop() } catch (_: Exception) {}
            decoder.release()
            extractor.release()
        }

        private fun imageToBitmap(image: android.media.Image): Bitmap {
            val crop = image.cropRect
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
            val pixels = IntArray(width * height)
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
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }
    }

    private fun bitmapCrc32(bitmap: Bitmap): Long {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val crc = CRC32()
        for (pixel in pixels) {
            crc.update((pixel ushr 24) and 0xff)
            crc.update((pixel ushr 16) and 0xff)
            crc.update((pixel ushr 8) and 0xff)
            crc.update(pixel and 0xff)
        }
        return crc.value
    }

    private fun scaleEven(source: Bitmap): Bitmap {
        val scale = minOf(1f, MAX_DIMENSION.toFloat() / maxOf(source.width, source.height))
        val width = ((source.width * scale).toInt().coerceAtLeast(2) / 2) * 2
        val height = ((source.height * scale).toInt().coerceAtLeast(2) / 2) * 2
        return if (source.width == width && source.height == height) source
        else Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun compositeWithMask(source: Bitmap, background: Bitmap, mask: PersonMask): Bitmap {
        val foreground = IntArray(source.width * source.height)
        source.getPixels(foreground, 0, source.width, 0, 0, source.width, source.height)
        for (y in 0 until source.height) {
            val my = (((y + 0.5f) * mask.height) / source.height).toInt().coerceIn(0, mask.height - 1)
            for (x in 0 until source.width) {
                val mx = (((x + 0.5f) * mask.width) / source.width).toInt().coerceIn(0, mask.width - 1)
                val index = y * source.width + x
                val alpha = (mask.confidence[my * mask.width + mx].coerceIn(0f, 1f) * 255f).toInt()
                foreground[index] = (foreground[index] and 0x00FFFFFF) or (alpha shl 24)
            }
        }
        val cutout = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        cutout.setPixels(foreground, 0, source.width, 0, 0, source.width, source.height)
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val scale = maxOf(source.width.toFloat() / background.width, source.height.toFloat() / background.height)
        val dw = background.width * scale
        val dh = background.height * scale
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(background, null, RectF((source.width - dw) / 2f, (source.height - dh) / 2f,
            (source.width + dw) / 2f, (source.height + dh) / 2f), paint)
        canvas.drawBitmap(cutout, 0f, 0f, paint)
        cutout.recycle()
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
