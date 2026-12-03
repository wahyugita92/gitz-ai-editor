package com.gitz.aieditor

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.max

/**
 * Decodes the selected video's audio to mono 16 kHz float PCM in bounded chunks.
 * It never holds the complete soundtrack in memory.
 */
object VideoAudioChunkDecoder {
    private const val TARGET_RATE = 16_000
    private const val CHUNK_SECONDS = 30
    private const val TIMEOUT_US = 10_000L

    fun decodeInChunks(
        context: Context,
        uri: Uri,
        onChunk: (samples16k: FloatArray, startMs: Long) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = index
                    audioFormat = candidate
                    break
                }
            }
            check(audioTrack >= 0 && audioFormat != null) { "Video tidak memiliki audio" }
            extractor.selectTrack(audioTrack)

            val mime = audioFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Format audio tidak dikenal")
            // Prefer a software audio decoder when available. On older phones,
            // decoding the soundtrack with a hardware codec at the same time as
            // ExoPlayer decodes video can stall the live preview during Auto Caption.
            val softwareDecoder = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
                .firstOrNull { info ->
                    !info.isEncoder &&
                        info.supportedTypes.any { it.equals(mime, ignoreCase = true) } &&
                        (info.name.contains("google", ignoreCase = true) ||
                         info.name.startsWith("c2.android", ignoreCase = true))
                }
            codec = if (softwareDecoder != null) {
                MediaCodec.createByCodecName(softwareDecoder.name)
            } else {
                MediaCodec.createDecoderByType(mime)
            }
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            var inputDone = false
            var outputDone = false
            var sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            val chunkCapacity = TARGET_RATE * CHUNK_SECONDS
            val chunk = FloatArray(chunkCapacity)
            var chunkCount = 0
            var totalOutputSamples = 0L
            var sourceFrameIndex = 0L
            var nextOutputSourceFrame = 0.0
            val info = MediaCodec.BufferInfo()

            fun emitChunk() {
                if (chunkCount == 0) return
                val startMs = totalOutputSamples * 1000L / TARGET_RATE
                onChunk(chunk.copyOf(chunkCount), startMs)
                totalOutputSamples += chunkCount
                chunkCount = 0
            }

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: error("Buffer input decoder tidak tersedia")
                        inputBuffer.clear()
                        val size = extractor.readSampleData(inputBuffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex, 0, size, extractor.sampleTime, 0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = codec.outputFormat
                        sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (out.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            out.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else AudioFormat.ENCODING_PCM_16BIT
                    }
                    outputIndex >= 0 -> {
                        val pending = ArrayList<Pair<FloatArray, Long>>(1)
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && info.size > 0) {
                            val buffer = outputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytesPerSample = when (pcmEncoding) {
                                AudioFormat.ENCODING_PCM_FLOAT -> 4
                                AudioFormat.ENCODING_PCM_8BIT -> 1
                                else -> 2
                            }
                            val frameBytes = bytesPerSample * max(1, channels)
                            val frameCount = buffer.remaining() / frameBytes
                            for (frame in 0 until frameCount) {
                                var mono = 0f
                                repeat(max(1, channels)) {
                                    val value = when (pcmEncoding) {
                                        AudioFormat.ENCODING_PCM_FLOAT -> buffer.float.coerceIn(-1f, 1f)
                                        AudioFormat.ENCODING_PCM_8BIT ->
                                            ((buffer.get().toInt() and 0xff) - 128) / 128f
                                        else -> buffer.short / 32768f
                                    }
                                    mono += value
                                }
                                mono /= max(1, channels)
                                if (sourceFrameIndex.toDouble() >= nextOutputSourceFrame) {
                                    if (chunkCount == chunkCapacity) {
                                        val readyStartMs = totalOutputSamples * 1000L / TARGET_RATE
                                        pending += chunk.copyOf(chunkCount) to readyStartMs
                                        totalOutputSamples += chunkCount
                                        chunkCount = 0
                                    }
                                    chunk[chunkCount++] = mono
                                    nextOutputSourceFrame += sampleRate.toDouble() / TARGET_RATE
                                }
                                sourceFrameIndex++
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        // Run potentially expensive transcription only after releasing codec buffers.
                        for ((ready, startMs) in pending) onChunk(ready, startMs)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                            emitChunk()
                        }
                    }
                }
            }
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            codec?.release()
            extractor.release()
        }
    }
}
