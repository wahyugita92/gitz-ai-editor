package com.gitz.aieditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import kotlin.math.max

/**
 * Optional still-image cutaway for the beginning of the first retained clip.
 * The source image is decoded once, downsampled, and reused during export.
 */
@UnstableApi
class ImageCutawayOverlay(
    context: Context,
    imageUri: Uri,
    private val durationUs: Long = 2_000_000L
) : CanvasOverlay(true) {

    private var image: Bitmap? = decodeImage(context, imageUri)
        ?: throw IllegalArgumentException("Unable to read the B-roll image. Please select another image file.")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sourceRect = Rect()

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val bitmap = image ?: return
        if (presentationTimeUs < 0L || presentationTimeUs >= durationUs) return

        val canvasWidth = canvas.width
        val canvasHeight = canvas.height
        if (canvasWidth <= 0 || canvasHeight <= 0) return

        val sourceRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val targetRatio = canvasWidth.toFloat() / canvasHeight.toFloat()
        if (sourceRatio > targetRatio) {
            val cropWidth = (bitmap.height * targetRatio).toInt().coerceAtLeast(1)
            val left = ((bitmap.width - cropWidth) / 2).coerceAtLeast(0)
            sourceRect.set(left, 0, (left + cropWidth).coerceAtMost(bitmap.width), bitmap.height)
        } else {
            val cropHeight = (bitmap.width / targetRatio).toInt().coerceAtLeast(1)
            val top = ((bitmap.height - cropHeight) / 2).coerceAtLeast(0)
            sourceRect.set(0, top, bitmap.width, (top + cropHeight).coerceAtMost(bitmap.height))
        }
        canvas.drawBitmap(bitmap, sourceRect, Rect(0, 0, canvasWidth, canvasHeight), paint)
    }

    override fun release() {
        image?.recycle()
        image = null
        super.release()
    }

    private companion object {
        fun decodeImage(context: Context, uri: Uri): Bitmap? {
            return try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

                var sampleSize = 1
                while (max(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= 1280) {
                    sampleSize *= 2
                }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            } catch (_: Exception) {
                null
            }
        }
    }
}
