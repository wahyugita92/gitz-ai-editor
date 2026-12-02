package com.gitz.aieditor

import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Creates a lightweight, royalty-free transition whoosh track.
 * The generated WAV contains silence except for short sounds at clip joins.
 */
object AutoSoundEffects {
    fun createWhooshTrack(outputFile: File, clips: List<Pair<Long, Long>>) {
        require(clips.isNotEmpty()) { "Tidak ada klip untuk diberi efek suara." }
        val sampleRate = 44100
        val totalDurationMs = clips.sumOf { (start, end) -> (end - start).coerceAtLeast(0L) }
        val totalSamples = ((totalDurationMs * sampleRate) / 1000L).coerceAtLeast(1L)
        require(totalSamples <= Int.MAX_VALUE / 2) { "Video terlalu panjang untuk membuat track efek suara." }

        val pcm = ShortArray(totalSamples.toInt())
        val soundDurationMs = 180
        val soundSamples = sampleRate * soundDurationMs / 1000
        val random = Random(741)
        var timelineMs = 0L

        // Place one quiet whoosh at each cut, not at the beginning or end.
        for (index in 0 until clips.lastIndex) {
            timelineMs += (clips[index].second - clips[index].first).coerceAtLeast(0L)
            val start = ((timelineMs * sampleRate) / 1000L).toInt()
            val available = minOf(soundSamples, pcm.size - start)
            if (available <= 0) continue

            for (i in 0 until available) {
                val progress = i.toDouble() / soundSamples.toDouble()
                val attack = (progress / 0.16).coerceIn(0.0, 1.0)
                val release = ((1.0 - progress) / 0.55).coerceIn(0.0, 1.0)
                val envelope = sin(progress * PI).coerceAtLeast(0.0) * minOf(attack, release)
                val noise = random.nextDouble(-1.0, 1.0)
                val lowSweep = sin(2.0 * PI * (180.0 - 95.0 * progress) * i / sampleRate)
                val sample = (noise * 0.62 + lowSweep * 0.38) * envelope * 0.16
                val mixed = pcm[start + i] + (sample * Short.MAX_VALUE).toInt()
                pcm[start + i] = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { stream ->
            val dataSize = pcm.size * 2
            val byteRate = sampleRate * 2
            fun writeInt(value: Int) {
                stream.write(value and 0xFF)
                stream.write((value shr 8) and 0xFF)
                stream.write((value shr 16) and 0xFF)
                stream.write((value shr 24) and 0xFF)
            }
            fun writeShort(value: Int) {
                stream.write(value and 0xFF)
                stream.write((value shr 8) and 0xFF)
            }
            stream.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeInt(36 + dataSize)
            stream.write("WAVE".toByteArray(Charsets.US_ASCII))
            stream.write("fmt ".toByteArray(Charsets.US_ASCII))
            writeInt(16)
            writeShort(1)
            writeShort(1)
            writeInt(sampleRate)
            writeInt(byteRate)
            writeShort(2)
            writeShort(16)
            stream.write("data".toByteArray(Charsets.US_ASCII))
            writeInt(dataSize)
            pcm.forEach { writeShort(it.toInt()) }
        }
    }
}
