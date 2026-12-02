package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import kotlin.math.max
import kotlin.math.min

/**
 * A small animated lower-third rendered into the exported video.
 * It slides in during the first 450 ms, holds, then fades away.
 */
@UnstableApi
class IntroLowerThirdOverlay : CanvasOverlay(true) {
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(220, 9, 11, 18)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(139, 92, 246)
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 0f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val timeMs = presentationTimeUs / 1000f
        if (timeMs < 0f || timeMs > 2600f) return

        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        if (width <= 0f || height <= 0f) return

        val scale = min(width / 1080f, height / 1920f).coerceAtLeast(0.45f)
        val left = width * 0.07f
        val panelWidth = width * 0.72f
        val panelHeight = 112f * scale
        val bottom = height * 0.82f

        val slide = (timeMs / 420f).coerceIn(0f, 1f)
        val eased = 1f - (1f - slide) * (1f - slide)
        val x = left - panelWidth * (1f - eased)
        val fadeOut = if (timeMs <= 2200f) 1f else (1f - (timeMs - 2200f) / 400f).coerceIn(0f, 1f)
        val alpha = (220 * fadeOut).toInt().coerceIn(0, 220)
        if (alpha <= 0) return

        panelPaint.alpha = alpha
        accentPaint.alpha = (255 * fadeOut).toInt().coerceIn(0, 255)
        titlePaint.alpha = (255 * fadeOut).toInt().coerceIn(0, 255)
        subtitlePaint.alpha = (220 * fadeOut).toInt().coerceIn(0, 220)

        val top = bottom - panelHeight
        val rect = RectF(x, top, x + panelWidth, bottom)
        canvas.drawRoundRect(rect, 18f * scale, 18f * scale, panelPaint)
        canvas.drawRoundRect(
            RectF(x, top, x + 7f * scale, bottom),
            4f * scale, 4f * scale, accentPaint
        )

        titlePaint.textSize = 31f * scale
        subtitlePaint.textSize = 19f * scale
        val textX = x + 28f * scale
        canvas.drawText("GITZ AI EDITOR", textX, top + 47f * scale, titlePaint)
        canvas.drawText("AUTO EDIT", textX, top + 79f * scale, subtitlePaint)
    }
}
