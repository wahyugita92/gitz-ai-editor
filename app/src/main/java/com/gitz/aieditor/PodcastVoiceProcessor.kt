package com.gitz.aieditor

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight offline voice polish for talking-head recordings.
 * This is a gentle expander/EQ/compressor, not AI spectral denoising.
 */
@UnstableApi
class PodcastVoiceProcessor(private val strength: Float = 1f) : BaseAudioProcessor() {
    private val mix = strength.coerceIn(0f, 1f)
    private var channels = 0
    private var sampleRate = 0
    private var previousInput = FloatArray(0)
    private var previousHighPass = FloatArray(0)
    private var previousPresence = FloatArray(0)
    private var envelope = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount
        sampleRate = inputAudioFormat.sampleRate
        if (channels <= 0 || sampleRate <= 0) return AudioProcessor.AudioFormat.NOT_SET
        resetState()
        return inputAudioFormat
    }

    @Suppress("DEPRECATION")
    override fun onFlush() {
        resetState()
    }

    override fun onReset() {
        channels = 0
        sampleRate = 0
        previousInput = FloatArray(0)
        previousHighPass = FloatArray(0)
        previousPresence = FloatArray(0)
        envelope = FloatArray(0)
    }

    private fun resetState() {
        previousInput = FloatArray(channels)
        previousHighPass = FloatArray(channels)
        previousPresence = FloatArray(channels)
        envelope = FloatArray(channels)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining() || channels == 0) return

        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val bytesPerSample = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val usableBytes = input.remaining() - (input.remaining() % (bytesPerSample * channels))
        val output = replaceOutputBuffer(usableBytes).order(ByteOrder.nativeOrder())

        val highPassAlpha = (sampleRate / (sampleRate + 2.0 * Math.PI * 78.0)).toFloat()
        val presenceAlpha = (1.0 - kotlin.math.exp(-2.0 * Math.PI * 2800.0 / sampleRate)).toFloat()
        val envelopeRelease = kotlin.math.exp(-1.0 / (sampleRate * 0.085)).toFloat()
        val envelopeAttack = kotlin.math.exp(-1.0 / (sampleRate * 0.008)).toFloat()

        var processed = 0
        while (processed < usableBytes) {
            val channel = (processed / bytesPerSample) % channels
            val raw = if (bytesPerSample == 4) input.getFloat() else input.getShort() / 32768f

            // 78 Hz high-pass removes handling noise and low-frequency rumble.
            val highPassed = highPassAlpha * (previousHighPass[channel] + raw - previousInput[channel])
            previousInput[channel] = raw
            previousHighPass[channel] = highPassed

            // A subtle presence lift helps speech articulation without a harsh treble boost.
            val highFrequency = highPassed - previousPresence[channel]
            previousPresence[channel] += presenceAlpha * highFrequency
            val eqSample = highPassed + highFrequency * (0.10f * mix)

            // Gentle downward expansion reduces low-level room noise between phrases.
            val level = abs(eqSample)
            val coefficient = if (level > envelope[channel]) envelopeAttack else envelopeRelease
            envelope[channel] = coefficient * envelope[channel] + (1f - coefficient) * level
            val targetGateGain = if (envelope[channel] < 0.006f) {
                0.58f + 0.42f * (envelope[channel] / 0.006f).coerceIn(0f, 1f)
            } else {
                1f
            }
            val gateGain = 1f + (targetGateGain - 1f) * mix

            // Soft 2.5:1 compression above roughly -12 dB, with modest makeup gain.
            val gained = eqSample * gateGain * (1f + 0.18f * mix)
            val magnitude = abs(gained)
            val compressedTarget = if (magnitude > 0.25f) {
                (0.25f + (magnitude - 0.25f) / 2.5f) * if (gained < 0f) -1f else 1f
            } else {
                gained
            }
            val compressed = gained + (compressedTarget - gained) * mix
            val limited = compressed.coerceIn(-0.96f, 0.96f)

            if (bytesPerSample == 4) {
                output.putFloat(limited)
            } else {
                output.putShort((limited * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
            processed += bytesPerSample
        }

        // getShort()/getFloat() already advanced the input buffer by usableBytes.
        output.flip()
    }
}
