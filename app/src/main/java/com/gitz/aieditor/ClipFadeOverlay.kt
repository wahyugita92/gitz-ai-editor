package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

/** Fade overlay positioned on a clip's local timeline. */
@UnstableApi
class ClipFadeOverlay(
    private val clipDurationUs: Long,
    private val fadeDurationUs: Long,
    fadeColor: Int = Color.BLACK,
    private val fadeInEnabled: Boolean = true,
    private val fadeOutEnabled: Boolean = true,
    private val fadeInStartUs: Long = 0L,
    private val fadeOutStartUs: Long = (clipDurationUs - fadeDurationUs).coerceAtLeast(0L)
) : CanvasOverlay(true) {
    private val paint = Paint().apply {
        color = fadeColor
        style = Paint.Style.FILL
        isAntiAlias = false
    }
    private var firstPresentationTimeUs: Long? = null

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        // CanvasOverlay reuses its bitmap; clear the previous frame before drawing this one.
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        // Normalize timestamps to this clipped item's first frame. Some export paths
        // retain the source PTS after clipping instead of restarting at zero.
        val origin = firstPresentationTimeUs ?: presentationTimeUs.also {
            firstPresentationTimeUs = it
        }
        val time = (presentationTimeUs - origin).coerceIn(0L, clipDurationUs.coerceAtLeast(1L))
        val duration = fadeDurationUs.coerceAtLeast(1L).coerceAtMost(clipDurationUs.coerceAtLeast(1L))
        val fadeInEnd = fadeInStartUs + duration
        val fadeInAlpha = if (fadeInEnabled && time in fadeInStartUs until fadeInEnd) {
            (255f * (1f - smoothRenderTransitionProgress((time - fadeInStartUs).toFloat() / duration.toFloat()))).toInt()
        } else 0
        val fadeOutEnd = fadeOutStartUs + duration
        val fadeOutAlpha = if (fadeOutEnabled && time in fadeOutStartUs until fadeOutEnd) {
            (255f * smoothRenderTransitionProgress((time - fadeOutStartUs).toFloat() / duration.toFloat())).toInt()
        } else 0
        paint.alpha = maxOf(fadeInAlpha, fadeOutAlpha).coerceIn(0, 255)
        if (paint.alpha > 0) {
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        }
    }
}
