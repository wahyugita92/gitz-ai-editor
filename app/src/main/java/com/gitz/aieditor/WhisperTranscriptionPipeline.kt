package com.gitz.aieditor

import android.content.Context
import android.net.Uri

/**
 * Runs the local speech-to-caption pipeline. Invoke from a background dispatcher.
 * The model context is opened once for the whole job and released in all cases.
 */
object WhisperTranscriptionPipeline {

    fun transcribeVideo(
        context: Context,
        videoUri: Uri,
        language: String = "id",
        threads: Int = 2,
        onChunkStarted: ((chunkNumber: Int) -> Unit)? = null,
        onChunkCompleted: ((chunkNumber: Int, wordsFound: Int) -> Unit)? = null
    ): List<CaptionWord> {
        require(threads in 1..2) { "Gunakan 1 atau 2 thread pada perangkat ringan" }
        check(WhisperModelStore.isModelReady(context)) {
            "Model Whisper belum diunduh. Unduh model terlebih dahulu."
        }

        val words = ArrayList<CaptionWord>()
        var completedChunks = 0
        WhisperNativeEngine.open(WhisperModelStore.modelFile(context).absolutePath).use { engine ->
            WhisperAudioDecoder.decodeInChunks(context, videoUri) { samples, startMs ->
                completedChunks++
                val currentChunk = completedChunks
                onChunkStarted?.invoke(currentChunk)
                val offsetCentiseconds = startMs / 10L
                val timedTokens = engine.transcribe(
                    samples, language, threads,
                    onProgress = { /* Whisper reports coarse internal progress; do not present it as user progress. */ }
                ).map { token ->
                    token.copy(
                        startCentiseconds = token.startCentiseconds + offsetCentiseconds,
                        endCentiseconds = token.endCentiseconds + offsetCentiseconds
                    )
                }
                val chunkWords = assembleCaptionWords(timedTokens)
                words += chunkWords
                onChunkCompleted?.invoke(currentChunk, chunkWords.size)
            }
        }
        return words.sortedBy { it.startMs }
    }
}
