package com.gitz.aieditor

import java.io.Closeable

/**
 * Thin JNI bridge to whisper.cpp.
 *
 * Create and use this engine on a worker thread (Dispatchers.IO), never on the
 * UI thread. Close it as soon as a transcription job finishes to release RAM.
 * Audio must be mono Float32 PCM at 16 kHz.
 */
class WhisperNativeEngine private constructor(private var handle: Long) : Closeable {

    fun transcribe(
        monoPcm16k: FloatArray,
        language: String = "id",
        threads: Int = 2
    ): List<TimedTranscriptToken> {
        check(handle != 0L) { "Whisper engine sudah ditutup" }
        require(monoPcm16k.isNotEmpty()) { "Audio kosong" }
        require(threads in 1..2) { "Whisper dibatasi maksimal 2 thread di perangkat ringan" }

        val status = nativeTranscribe(handle, monoPcm16k, language, threads)
        check(status == 0) { "Transkripsi Whisper gagal (kode $status)" }

        val result = ArrayList<TimedTranscriptToken>()
        val segmentCount = nativeSegmentCount(handle)
        for (segment in 0 until segmentCount) {
            val tokenCount = nativeTokenCount(handle, segment)
            for (token in 0 until tokenCount) {
                val text = nativeTokenText(handle, segment, token)
                val start = nativeTokenStart(handle, segment, token)
                val end = nativeTokenEnd(handle, segment, token)
                if (text.isNotBlank() && start >= 0L && end > start) {
                    result += TimedTranscriptToken(text, start, end)
                }
            }
        }
        return result
    }

    override fun close() {
        val current = handle
        if (current != 0L) {
            handle = 0L
            nativeFree(current)
        }
    }

    companion object {
        init {
            System.loadLibrary("gitz_whisper")
        }

        fun open(modelPath: String): WhisperNativeEngine {
            require(modelPath.isNotBlank()) { "Lokasi model belum tersedia" }
            val pointer = nativeInit(modelPath)
            check(pointer != 0L) { "Model Whisper tidak bisa dibuka" }
            return WhisperNativeEngine(pointer)
        }

        @JvmStatic private external fun nativeInit(modelPath: String): Long
        @JvmStatic private external fun nativeFree(handle: Long)
        @JvmStatic private external fun nativeTranscribe(
            handle: Long, audio: FloatArray, language: String, threads: Int
        ): Int
        @JvmStatic private external fun nativeSegmentCount(handle: Long): Int
        @JvmStatic private external fun nativeTokenCount(handle: Long, segment: Int): Int
        @JvmStatic private external fun nativeTokenText(handle: Long, segment: Int, token: Int): String
        @JvmStatic private external fun nativeTokenStart(handle: Long, segment: Int, token: Int): Long
        @JvmStatic private external fun nativeTokenEnd(handle: Long, segment: Int, token: Int): Long
    }
}
