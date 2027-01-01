package com.gitz.aieditor

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.roundToLong

/**
 * Online Indonesian speech-to-caption pipeline using the user's own Groq API key.
 * Audio is decoded and uploaded in bounded 30-second WAV chunks; the video itself
 * is never uploaded. Word-level timestamps are converted to the source-video timeline.
 */
object GroqTranscriptionPipeline {
    private const val ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"
    private const val MODEL = "whisper-large-v3-turbo"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 120_000

    fun transcribeVideo(
        context: Context,
        videoUri: Uri,
        apiKey: String,
        onChunkStarted: ((chunkNumber: Int) -> Unit)? = null,
        onChunkCompleted: ((chunkNumber: Int, wordsFound: Int) -> Unit)? = null
    ): List<CaptionWord> {
        require(apiKey.isNotBlank()) { "Groq API key is missing. Open Settings." }

        val allWords = ArrayList<CaptionWord>()
        var chunkNumber = 0
        VideoAudioChunkDecoder.decodeInChunks(context, videoUri) { samples, startMs ->
            chunkNumber++
            onChunkStarted?.invoke(chunkNumber)
            val chunkWords = transcribeChunk(apiKey, samples, startMs)
            allWords += chunkWords
            onChunkCompleted?.invoke(chunkNumber, chunkWords.size)
        }
        return allWords.sortedBy { it.startMs }
    }

    fun transcribeTimeline(
        context: Context,
        footage: List<FootageClip>,
        apiKey: String,
        onClipStarted: ((clipNumber: Int, clipCount: Int) -> Unit)? = null,
        onChunkStarted: ((clipNumber: Int, chunkNumber: Int) -> Unit)? = null,
        onChunkCompleted: ((clipNumber: Int, chunkNumber: Int, wordsFound: Int) -> Unit)? = null
    ): List<CaptionWord> {
        require(footage.isNotEmpty()) { "There are no clips on the timeline." }
        val combined = ArrayList<CaptionWord>()
        var timelineOffsetMs = 0L
        val videoClips = footage.filter { it.mediaType == FootageMediaType.VIDEO }
        require(videoClips.isNotEmpty()) { "There is no video on the timeline to analyze." }
        footage.forEachIndexed { index, clip ->
            if (clip.mediaType == FootageMediaType.IMAGE) {
                timelineOffsetMs += clip.durationMs
                return@forEachIndexed
            }
            val videoIndex = videoClips.indexOfFirst { it.id == clip.id } + 1
            onClipStarted?.invoke(videoIndex, videoClips.size)
            val sourceWords = transcribeVideo(
                context = context,
                videoUri = Uri.parse(clip.sourceUri),
                apiKey = apiKey,
                onChunkStarted = { chunk -> onChunkStarted?.invoke(videoIndex, chunk) },
                onChunkCompleted = { chunk, count -> onChunkCompleted?.invoke(videoIndex, chunk, count) }
            )
            sourceWords.forEach { word ->
                // Whisper timestamps are relative to the original source file.
                // Keep only words inside this clip's selected source range, then
                // translate them onto the concatenated timeline.
                if (word.endMs > clip.trimStartMs && word.startMs < clip.trimEndMs) {
                    val start = (word.startMs.coerceAtLeast(clip.trimStartMs) - clip.trimStartMs) + timelineOffsetMs
                    val end = (word.endMs.coerceAtMost(clip.trimEndMs) - clip.trimStartMs) + timelineOffsetMs
                    if (end > start) combined += CaptionWord(word.text, start, end, ownerClipId = clip.id)
                }
            }
            timelineOffsetMs += clip.durationMs
        }
        return combined.sortedBy { it.startMs }
    }

    private fun transcribeChunk(
        apiKey: String,
        samples: FloatArray,
        offsetMs: Long
    ): List<CaptionWord> {
        val wav = encodeWav16kMono(samples)
        // WAV is normally under 1 MB for a 30-second chunk, below Groq's 25 MB free-tier upload cap.
        val boundary = "----GitzCaption${UUID.randomUUID().toString().replace("-", "")}"
        val body = buildMultipartBody(boundary, wav)
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            useCaches = false
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
            setFixedLengthStreamingMode(body.size)
        }

        try {
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val responseText = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            if (status !in 200..299) {
                val detail = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                when (status) {
                    401 -> error("Groq rejected the API key (HTTP 401). Make sure the key is active, has not been revoked, and was copied in full in Settings.")
                    403 -> error("The Groq account or project does not have permission for this request (HTTP 403)." + if (detail.isNotBlank()) " Details from Groq: $detail" else " Check project/model access in the Groq Console.")
                    413 -> error("The audio file is too large to upload. Try a shorter video.")
                    429 -> error("The Groq free-tier quota limit has been reached. Try again when quota is available.")
                    else -> error("The caption service returned HTTP $status" + if (detail.isNotBlank()) ": $detail" else "")
                }
            }

            val json = JSONObject(responseText)
            val wordArray = json.optJSONArray("words")
                ?: error("The service did not return word-level timestamps. Please try again in a moment.")
            val result = ArrayList<CaptionWord>(wordArray.length())
            for (index in 0 until wordArray.length()) {
                val item = wordArray.optJSONObject(index) ?: continue
                val word = item.optString("word").trim()
                if (word.isBlank()) continue
                val startSeconds = item.optDouble("start", Double.NaN)
                val endSeconds = item.optDouble("end", Double.NaN)
                if (!startSeconds.isFinite() || !endSeconds.isFinite() || endSeconds <= startSeconds) continue
                val startMs = offsetMs + (startSeconds * 1000.0).roundToLong()
                val endMs = offsetMs + (endSeconds * 1000.0).roundToLong()
                if (endMs > startMs) result += CaptionWord(word, startMs.coerceAtLeast(0L), endMs)
            }
            return result
        } finally {
            connection.disconnect()
        }
    }

    private fun buildMultipartBody(boundary: String, wav: ByteArray): ByteArray {
        val output = ByteArrayOutputStream(wav.size + 1024)
        val data = DataOutputStream(output)
        fun field(name: String, value: String) {
            data.writeBytes("--$boundary\r\n")
            data.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
            data.write(value.toByteArray(Charsets.UTF_8))
            data.writeBytes("\r\n")
        }

        field("model", MODEL)
        field("language", "id")
        field("response_format", "verbose_json")
        field("timestamp_granularities[]", "word")
        field("temperature", "0")
        data.writeBytes("--$boundary\r\n")
        data.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"gitz-audio.wav\"\r\n")
        data.writeBytes("Content-Type: audio/wav\r\n\r\n")
        data.write(wav)
        data.writeBytes("\r\n--$boundary--\r\n")
        data.flush()
        return output.toByteArray()
    }

    private fun encodeWav16kMono(samples: FloatArray): ByteArray {
        val pcmSize = samples.size * 2
        val output = ByteArrayOutputStream(44 + pcmSize)
        val data = DataOutputStream(output)
        data.writeBytes("RIFF")
        writeIntLe(data, 36 + pcmSize)
        data.writeBytes("WAVE")
        data.writeBytes("fmt ")
        writeIntLe(data, 16)
        writeShortLe(data, 1)
        writeShortLe(data, 1)
        writeIntLe(data, 16_000)
        writeIntLe(data, 32_000)
        writeShortLe(data, 2)
        writeShortLe(data, 16)
        data.writeBytes("data")
        writeIntLe(data, pcmSize)
        for (sample in samples) {
            val scaled = (sample.coerceIn(-1f, 1f) * 32767f).roundToLong().toInt()
            writeShortLe(data, scaled)
        }
        data.flush()
        return output.toByteArray()
    }

    private fun writeIntLe(output: DataOutputStream, value: Int) {
        output.writeByte(value and 0xff)
        output.writeByte((value ushr 8) and 0xff)
        output.writeByte((value ushr 16) and 0xff)
        output.writeByte((value ushr 24) and 0xff)
    }

    private fun writeShortLe(output: DataOutputStream, value: Int) {
        output.writeByte(value and 0xff)
        output.writeByte((value ushr 8) and 0xff)
    }
}
