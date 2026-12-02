package com.gitz.aieditor

import java.io.Closeable

/**
 * Thin JNI bridge to whisper.cpp.
 * Create and use this engine on a worker thread, never on the UI thread.
 * Audio input must be mono Float32 PCM at 16 kHz.
 */
class WhisperNativeEngine private constructor(private var handle: Long) : Closeable {

    private fun interface NativeProgressCallback {
        fun onProgress(percent: Int)
    }

    private external fun nativeInit(modelPath: String): Long
    private external fun nativeFree(handle: Long)
    private external fun nativeTranscribe(
        handle: Long, audio: FloatArray, language: String, threads: Int,
        progressCallback: NativeProgressCallback
    ): Int
    private external fun nativeSegmentCount(handle: Long): Int
    private external fun nativeTokenCount(handle: Long, segment: Int): Int
    private external fun nativeTokenText(handle: Long, segment: Int, token: Int): String
    private external fun nativeTokenStart(handle: Long, segment: Int, token: Int): Long
    private external fun nativeTokenEnd(handle: Long, segment: Int, token: Int): Long

    fun transcribe(
        monoPcm16k: FloatArray,
        language: String = "id",
        threads: Int = 2,
        onProgress: ((percent: Int) -> Unit)? = null
    ): List<TimedTranscriptToken> {
        check(handle != 0L) { "Whisper engine sudah ditutup" }
        require(monoPcm16k.isNotEmpty()) { "Audio kosong" }
        require(threads in 1..2) { "Whisper dibatasi maksimal 2 thread di perangkat ringan" }

        val callback = NativeProgressCallback { percent -> onProgress?.invoke(percent) }
        val status = nativeTranscribe(handle, monoPcm16k, language, threads, callback)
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
            val engine = WhisperNativeEngine(0L)
            val pointer = engine.nativeInit(modelPath)
            check(pointer != 0L) { "Model Whisper tidak bisa dibuka" }
            engine.handle = pointer
            return engine
        }
    }
}
