package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

/**
 * Fade-through-black at the head and tail of each retained clip.
 * Each clip is rendered independently, so this avoids pretending to be a
 * cross-dissolve between two simultaneously visible source frames.
 */
@UnstableApi
class ClipFadeOverlay(
    private val clipDurationUs: Long,
    private val fadeDurationUs: Long,
    fadeColor: Int = Color.BLACK,
    private val fadeInEnabled: Boolean = true,
    private val fadeOutEnabled: Boolean = true
) : CanvasOverlay(true) {
    private val paint = Paint().apply {
        color = fadeColor
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val duration = fadeDurationUs.coerceAtLeast(1L)
            .coerceAtMost((clipDurationUs / 2L).coerceAtLeast(1L))
        val time = presentationTimeUs.coerceAtLeast(0L)
        val fadeInAlpha = if (fadeInEnabled && time < duration) {
            (255f * (1f - time.toFloat() / duration.toFloat())).toInt()
        } else 0
        val remainingUs = (clipDurationUs - time).coerceAtLeast(0L)
        val fadeOutAlpha = if (fadeOutEnabled && remainingUs < duration) {
            (255f * (1f - remainingUs.toFloat() / duration.toFloat())).toInt()
        } else 0
        paint.alpha = maxOf(fadeInAlpha, fadeOutAlpha).coerceIn(0, 255)
        if (paint.alpha > 0) {
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        }
    }
}
