package com.gitz.aieditor

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads the optional multilingual Whisper Tiny Q5_1 model.
 *
 * This is deliberately opt-in: constructing the app or opening its home screen
 * never downloads or loads a speech model. Call download() only after the user
 * chooses Auto Caption. The native whisper.cpp runtime is loaded separately.
 */
object WhisperModelStore {
    const val MODEL_FILE_NAME = "ggml-tiny-q5_1.bin"
    const val MODEL_SIZE_BYTES = 33_763_328L
    private const val MODEL_URL =
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin"
    private const val EXPECTED_SHA1 = "2827a03e495b1ed3048ef28a6a4620537db4ee51"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000

    fun modelFile(context: Context): File =
        File(File(context.filesDir, "whisper"), MODEL_FILE_NAME)

    fun isModelReady(context: Context): Boolean {
        val file = modelFile(context)
        return file.isFile && file.length() > 0L && sha1(file) == EXPECTED_SHA1
    }

    /**
     * Starts a background download. Callbacks run on the worker thread.
     * The returned handle can cancel an in-progress transfer.
     */
    fun download(
        context: Context,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onComplete: (Result<File>) -> Unit
    ): DownloadHandle {
        val cancelled = AtomicBoolean(false)
        val handle = DownloadHandle(cancelled)
        Thread({
            var connection: HttpURLConnection? = null
            val directory = File(context.filesDir, "whisper")
            val destination = File(directory, MODEL_FILE_NAME)
            val temporary = File(directory, "$MODEL_FILE_NAME.part")
            try {
                if (isModelReady(context)) {
                    onComplete(Result.success(destination))
                    return@Thread
                }
                if (!directory.exists() && !directory.mkdirs()) {
                    error("Tidak bisa membuat folder model")
                }
                val available = StatFs(directory.absolutePath).availableBytes
                if (available < MODEL_SIZE_BYTES + 10L * 1024L * 1024L) {
                    error("Penyimpanan kosong tidak cukup untuk model Whisper (butuh sekitar 33 MB)")
                }

                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "GitzAIEditor/1.0")
                }
                connection.connect()
                val status = connection.responseCode
                if (status !in 200..299) error("Download model gagal (HTTP $status)")

                val total = connection.contentLengthLong.takeIf { it > 0L } ?: MODEL_SIZE_BYTES
                var downloaded = 0L
                var lastProgressReport = 0L
                temporary.delete()
                connection.inputStream.use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled.get()) throw InterruptedException("Download dibatalkan")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (downloaded - lastProgressReport >= 512L * 1024L || downloaded >= total) {
                                onProgress(downloaded, total)
                                lastProgressReport = downloaded
                            }
                        }
                        output.fd.sync()
                    }
                }
                if (cancelled.get()) throw InterruptedException("Download dibatalkan")
                if (downloaded == 0L) error("File model kosong")
                if (sha1(temporary) != EXPECTED_SHA1) {
                    error("Pemeriksaan keamanan model gagal. Coba unduh ulang.")
                }
                if (destination.exists() && !destination.delete()) {
                    error("Tidak bisa mengganti file model lama")
                }
                if (!temporary.renameTo(destination)) {
                    error("Tidak bisa menyimpan file model")
                }
                onComplete(Result.success(destination))
            } catch (error: Throwable) {
                temporary.delete()
                onComplete(Result.failure(error))
            } finally {
                connection?.disconnect()
            }
        }, "Gitz-Whisper-Model-Download").start()
        return handle
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    class DownloadHandle internal constructor(private val cancelled: AtomicBoolean) {
        fun cancel() {
            cancelled.set(true)
        }
    }
}
