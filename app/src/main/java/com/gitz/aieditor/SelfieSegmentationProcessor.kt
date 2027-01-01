package com.gitz.aieditor

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.Closeable
import java.nio.ByteOrder

/**
 * On-device person segmentation for video-frame cutouts.
 *
 * Call from a worker thread. The caller owns the returned confidence mask and
 * must composite it with the background/motion-graphics layers.
 */
class SelfieSegmentationProcessor(
    private val maxInputDimension: Int = 480
) : Closeable {
    private val segmenter: Segmenter = Segmentation.getClient(
        SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
            .enableRawSizeMask()
            .build()
    )

    fun process(bitmap: Bitmap): Task<PersonMask> {
        val inputBitmap = downscale(bitmap, maxInputDimension)
        val ownsInputBitmap = inputBitmap !== bitmap

        val segmentationTask = try {
            segmenter.process(InputImage.fromBitmap(inputBitmap, 0))
        } catch (error: Throwable) {
            if (ownsInputBitmap && !inputBitmap.isRecycled) {
                inputBitmap.recycle()
            }
            throw error
        }

        return segmentationTask.continueWith { task ->
            try {
                if (!task.isSuccessful) {
                    throw task.exception ?: IllegalStateException("Subject segmentation failed.")
                }
                val mask = task.result
                val buffer = mask.buffer
                    .duplicate()
                    .order(ByteOrder.nativeOrder())
                buffer.rewind()
                val confidence = FloatArray(mask.width * mask.height)
                buffer.asFloatBuffer().get(confidence)
                PersonMask(mask.width, mask.height, confidence)
            } finally {
                // ML Kit has completed processing before this continuation runs.
                // Never recycle the caller-owned source bitmap.
                if (ownsInputBitmap && !inputBitmap.isRecycled) {
                    inputBitmap.recycle()
                }
            }
        }
    }

    private fun downscale(source: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(source.width, source.height)
        if (largest <= maxDimension) return source
        val scale = maxDimension.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    override fun close() {
        segmenter.close()
    }
}

/** Confidence values are in the 0..1 range; higher values indicate person pixels. */
data class PersonMask(
    val width: Int,
    val height: Int,
    val confidence: FloatArray
) {
    init {
        require(width > 0 && height > 0)
        require(confidence.size == width * height)
    }

    fun threshold(cutoff: Float): ByteArray {
        val limit = cutoff.coerceIn(0f, 1f)
        return ByteArray(confidence.size) { index ->
            if (confidence[index] >= limit) 0xFF.toByte() else 0
        }
    }
}

/**
 * User-facing controls map to actual mask operations:
 * - threshold controls how much uncertain background is discarded
 * - expansion grows/shrinks the person matte
 * - feather softens the matte edge
 */
data class BackgroundRemovalConfig(
    val threshold: Float = 0.55f,
    val maskExpandPixels: Int = 0,
    val edgeFeatherPixels: Int = 2
) {
    init {
        require(threshold in 0f..1f)
        require(maskExpandPixels in -24..24)
        require(edgeFeatherPixels in 0..24)
    }
}
