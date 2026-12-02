package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import kotlin.math.min

/**
 * Burns timed word captions into the exported video.
 * Word times are remapped from the source timeline to each retained clip.
 */
@UnstableApi
class CaptionCanvasOverlay(
    sourceWords: List<CaptionWord>,
    private val captionStyle: CaptionStyleConfig
) : CanvasOverlay(true) {
    private val lines = buildCaptionLines(sourceWords, captionStyle.wordsPerLine)
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(170, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(
            if (captionStyle.font == CaptionFontPreset.ROBOTO_CONDENSED) "sans-serif-condensed" else "sans-serif",
            Typeface.BOLD
        )
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        if (lines.isEmpty() || canvas.width <= 0 || canvas.height <= 0) return
        val timeMs = presentationTimeUs / 1000L
        val lineIndex = activeCaptionLineIndex(lines, timeMs)
        val line = lines.getOrNull(lineIndex) ?: return
        val activeIndex = line.words.indexOfFirst { timeMs >= it.startMs && timeMs < it.endMs }
        if (activeIndex < 0) return

        val scale = min(canvas.width / 1080f, canvas.height / 1920f).coerceAtLeast(0.35f)
        textPaint.textSize = captionStyle.fontSizeSp * 3f * scale
        val visible = when (captionStyle.animation) {
            CaptionAnimationMode.WORD_REPLACE -> listOf(activeIndex)
            CaptionAnimationMode.WORD_HIGHLIGHT -> line.words.indices.toList()
            CaptionAnimationMode.WORD_ACCUMULATE -> (0..activeIndex).toList()
        }
        val pieces = visible.map { index ->
            val word = line.words[index]
            val highlighted = when (captionStyle.animation) {
                CaptionAnimationMode.WORD_HIGHLIGHT -> index == activeIndex
                CaptionAnimationMode.WORD_REPLACE -> true
                CaptionAnimationMode.WORD_ACCUMULATE -> index == activeIndex
            }
            Triple(word.text, if (highlighted) captionStyle.activeWordColor.toInt() else captionStyle.inactiveWordColor.toInt(), index)
        }
        if (pieces.isEmpty()) return

        val gap = textPaint.textSize * 0.22f
        val widths = pieces.map { textPaint.measureText(it.first) }
        val totalWidth = widths.sum() + gap * (pieces.size - 1).coerceAtLeast(0)
        val maxWidth = canvas.width * 0.90f
        val fit = if (totalWidth > maxWidth) maxWidth / totalWidth else 1f
        if (fit < 1f) textPaint.textSize *= fit
        val finalGap = gap * fit
        val finalWidths = pieces.map { textPaint.measureText(it.first) }
        val finalTotal = finalWidths.sum() + finalGap * (pieces.size - 1).coerceAtLeast(0)

        val horizontalPadding = 22f * scale
        val verticalPadding = 13f * scale
        val boxWidth = finalTotal + horizontalPadding * 2f
        val boxHeight = textPaint.textSize + verticalPadding * 2f
        val left = (canvas.width - boxWidth) / 2f
        val centerY = when (captionStyle.position) {
            CaptionPosition.TOP_CENTER -> canvas.height * 0.18f
            CaptionPosition.CENTER -> canvas.height * 0.50f
            CaptionPosition.BOTTOM_CENTER -> canvas.height * 0.82f
        }
        val top = centerY - boxHeight / 2f
        canvas.drawRoundRect(
            RectF(left, top, left + boxWidth, top + boxHeight),
            14f * scale, 14f * scale, panelPaint
        )

        var x = left + horizontalPadding
        val baseline = top + verticalPadding - textPaint.ascent()
        pieces.forEachIndexed { index, piece ->
            textPaint.color = piece.second
            canvas.drawText(piece.first, x, baseline, textPaint)
            x += finalWidths[index] + finalGap
        }
    }
}
