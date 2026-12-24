package com.gitz.aieditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import kotlin.math.max

/** Image overlay interval and transform, expressed in one exported item's local timeline. */
data class TimedImageOverlaySpec(
    val uri: Uri,
    val startMs: Long,
    val endMs: Long,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val opacity: Float
) {
    init {
        require(startMs >= 0L && endMs > startMs)
        require(scale in 0.1f..5f)
        require(offsetX in -1f..1f && offsetY in -1f..1f)
        require(opacity in 0f..1f)
    }
}

/** Draws a still image only during its assigned output interval. */
@UnstableApi
class TimedImageCanvasOverlay(
    context: Context,
    private val spec: TimedImageOverlaySpec
) : CanvasOverlay(true) {
    private var bitmap: Bitmap? = decode(context, spec.uri)
        ?: throw IllegalArgumentException("Unable to read the overlay image. Please select the image file again.")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        alpha = (spec.opacity * 255f).toInt().coerceIn(0, 255)
    }
    private val destination = RectF()

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val image = bitmap ?: return
        val timeMs = presentationTimeUs / 1_000L
        if (timeMs < spec.startMs || timeMs >= spec.endMs) return
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        if (width <= 0f || height <= 0f) return

        // Match Preview's ContentScale.Fit before applying the clip transform.
        val fitScale = minOf(width / image.width, height / image.height)
        val drawWidth = image.width * fitScale
        val drawHeight = image.height * fitScale
        destination.set(
            (width - drawWidth) / 2f,
            (height - drawHeight) / 2f,
            (width + drawWidth) / 2f,
            (height + drawHeight) / 2f
        )

        val saveCount = canvas.save()
        canvas.translate(width / 2f + spec.offsetX * width, height / 2f + spec.offsetY * height)
        canvas.scale(spec.scale, spec.scale)
        canvas.translate(-width / 2f, -height / 2f)
        canvas.drawBitmap(image, null, destination, paint)
        canvas.restoreToCount(saveCount)
    }

    override fun release() {
        bitmap?.recycle()
        bitmap = null
        super.release()
    }

    private companion object {
        fun decode(context: Context, uri: Uri): Bitmap? {
            return try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    var sample = 1
                    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
