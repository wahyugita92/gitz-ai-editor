package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

@UnstableApi
class ClipFlashOverlay(
    private val clipDurationUs: Long,
    private val flashDurationUs: Long
) : CanvasOverlay(true) {
    private val paint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val duration = flashDurationUs.coerceAtLeast(1L)
            .coerceAtMost((clipDurationUs / 2L).coerceAtLeast(1L))
        val time = presentationTimeUs.coerceAtLeast(0L)
        val headProgress = (1f - time.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val remaining = (clipDurationUs - time).coerceAtLeast(0L)
        val tailProgress = (1f - remaining.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val pulse = maxOf(headProgress, tailProgress)
        paint.alpha = (190f * pulse * pulse).toInt().coerceIn(0, 190)
        if (paint.alpha > 0) {
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        }
    }
}
