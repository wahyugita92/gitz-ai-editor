package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Paint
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
    private val captionStyle: CaptionStyleConfig,
    typeface: Typeface,
    private val sequenceStartMs: Long = 0L,
    private val clipDurationMs: Long = Long.MAX_VALUE
) : CanvasOverlay(true) {
    private val localLines = buildCaptionLines(sourceWords, captionStyle.wordsPerLine)
    private val sequenceLines = buildCaptionLines(
        sourceWords.map { word ->
            CaptionWord(
                word.text,
                word.startMs + sequenceStartMs,
                word.endMs + sequenceStartMs
            )
        },
        captionStyle.wordsPerLine
    )
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.LEFT
        this.typeface = typeface
        setShadowLayer(5f, 0f, 2.5f, android.graphics.Color.BLACK)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        // Clear the previous frame before drawing the current timed caption.
        // Without this, a reused overlay canvas can retain old words and make
        // every subsequent caption appear stacked in the exported MP4.
        canvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        if (localLines.isEmpty() || canvas.width <= 0 || canvas.height <= 0) return
        val timeMs = presentationTimeUs / 1000L
        // Transformer versions may deliver either item-local timestamps or sequence-global
        // timestamps to an item's overlay. Support both so captions remain visible on every cut.
        val isSequenceTime = sequenceStartMs > 0L &&
            timeMs >= sequenceStartMs &&
            timeMs < sequenceStartMs + clipDurationMs
        val activeLines = if (isSequenceTime) sequenceLines else localLines
        val lineIndex = activeCaptionLineIndex(activeLines, timeMs)
        val line = activeLines.getOrNull(lineIndex) ?: return
        val activeIndex = activeCaptionWordIndex(line, timeMs)
        if (activeIndex < 0) return
        val emphasis = captionWordEmphasis(line, timeMs, captionStyle.animation)

        val scale = min(canvas.width / 1080f, canvas.height / 1920f).coerceAtLeast(0.35f)
        textPaint.textSize = captionStyle.fontSizeSp.coerceIn(12f, 48f) * 3f * scale
        val visible = when (captionStyle.animation) {
            CaptionAnimationMode.WORD_REPLACE -> listOf(activeIndex)
            CaptionAnimationMode.WORD_HIGHLIGHT -> line.words.indices.toList()
            CaptionAnimationMode.WORD_ACCUMULATE -> (0..activeIndex).toList()
        }
        val pieces = visible.map { index ->
            val word = line.words[index]
            val highlighted = emphasis.getOrElse(index) { false }
            Triple(word.text, if (highlighted) captionStyle.activeWordColor.toInt() else captionStyle.inactiveWordColor.toInt(), index)
        }
        if (pieces.isEmpty()) return

        val maxWidth = canvas.width * 0.90f
        val gap = textPaint.textSize * 0.22f
        val visualLines = mutableListOf<MutableList<Triple<String, Int, Int>>>()
        var currentLine = mutableListOf<Triple<String, Int, Int>>()
        var currentWidth = 0f
        pieces.forEach { piece ->
            val wordWidth = textPaint.measureText(piece.first)
            val nextWidth = if (currentLine.isEmpty()) wordWidth else currentWidth + gap + wordWidth
            if (currentLine.isNotEmpty() && nextWidth > maxWidth) {
                visualLines += currentLine
                currentLine = mutableListOf()
                currentWidth = 0f
            }
            currentLine += piece
            currentWidth = if (currentLine.size == 1) wordWidth else currentWidth + gap + wordWidth
        }
        if (currentLine.isNotEmpty()) visualLines += currentLine

        // Render every wrapped row; never discard overflow words from a spoken caption.
        val safeLines = visualLines
        if (safeLines.isEmpty()) return
        val lineWidths = safeLines.map { row ->
            row.sumOf { textPaint.measureText(it.first).toDouble() }.toFloat() +
                gap * (row.size - 1).coerceAtLeast(0)
        }
        val largestWidth = lineWidths.maxOrNull() ?: return
        if (largestWidth > maxWidth) {
            textPaint.textSize *= (maxWidth / largestWidth).coerceIn(0.55f, 1f)
        }
        val scaledGap = textPaint.textSize * 0.22f
        val rowHeight = textPaint.descent() - textPaint.ascent()
        val blockHeight = rowHeight * safeLines.size
        val anchorY = when (captionStyle.position) {
            CaptionPosition.TOP_CENTER -> canvas.height * 0.18f
            CaptionPosition.CENTER -> canvas.height * 0.50f
            CaptionPosition.BOTTOM_CENTER -> canvas.height * 0.82f
        }
        val centerY = (anchorY + canvas.height * captionStyle.offsetY)
            .coerceIn(blockHeight / 2f, canvas.height - blockHeight / 2f)
        val blockTop = centerY - blockHeight / 2f

        safeLines.forEachIndexed { rowIndex, row ->
            val widths = row.map { textPaint.measureText(it.first) }
            val rowWidth = widths.sum() + scaledGap * (row.size - 1).coerceAtLeast(0)
            var x = ((canvas.width - rowWidth) / 2f + canvas.width * captionStyle.offsetX)
                .coerceIn(0f, (canvas.width - rowWidth).coerceAtLeast(0f))
            val baseline = blockTop + rowHeight * rowIndex - textPaint.ascent()
            row.forEachIndexed { index, piece ->
                textPaint.color = piece.second
                canvas.drawText(piece.first, x, baseline, textPaint)
                x += widths[index] + scaledGap
            }
        }
    }
}
