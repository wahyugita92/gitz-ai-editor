package com.gitz.aieditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Text
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Lightweight caption overlay for the in-app preview.
 *
 * The caller supplies the current source-video position, so this composable
 * does not start a timer or perform any background work of its own.
 */
@Composable
fun CaptionPreviewOverlay(
    line: CaptionLine?,
    positionMs: Long,
    style: CaptionStyleConfig,
    modifier: Modifier = Modifier,
    onPositionChange: (Float, Float) -> Unit = { _, _ -> },
    onFontSizeChange: (Float) -> Unit = {}
) {
    if (line == null) return

    val activeIndex = line.words.indexOfFirst {
        positionMs >= it.startMs && positionMs < it.endMs
    }
    if (activeIndex < 0) return

    val alignment = when (style.position) {
        CaptionPosition.TOP_CENTER -> Alignment.TopCenter
        CaptionPosition.CENTER -> Alignment.Center
        CaptionPosition.BOTTOM_CENTER -> Alignment.BottomCenter
    }
    val activeIndex = line.words.indexOfFirst { positionMs >= it.startMs && positionMs < it.endMs }
    val emphasis = captionWordEmphasis(line, positionMs, style.animation)
    val visibleIndices = when (style.animation) {
        CaptionAnimationMode.WORD_REPLACE -> listOf(activeIndex)
        CaptionAnimationMode.WORD_HIGHLIGHT -> line.words.indices.toList()
        CaptionAnimationMode.WORD_ACCUMULATE -> (0..activeIndex).toList()
    }.filter { it in line.words.indices }
    val captionFontFamily = remember(style.font) { style.font.composeFontFamily() }
    val currentOffsetX = rememberUpdatedState(style.offsetX)
    val currentOffsetY = rememberUpdatedState(style.offsetY)
    val positionChange = rememberUpdatedState(onPositionChange)
    val fontSizeChange = rememberUpdatedState(onFontSizeChange)
    val currentFontSize = rememberUpdatedState(style.fontSizeSp)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = alignment
    ) {
        val previewWidthDp = maxWidth
        val previewHeightDp = maxHeight
        val density = LocalDensity.current
        val previewWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val previewHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

        Box(
            modifier = Modifier.fillMaxSize().pointerInput(previewWidthPx, previewHeightPx) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextX = (currentOffsetX.value + pan.x / previewWidthPx).coerceIn(-0.45f, 0.45f)
                    val nextY = (currentOffsetY.value + pan.y / previewHeightPx).coerceIn(-0.45f, 0.45f)
                    if (pan.x != 0f || pan.y != 0f) positionChange.value(nextX, nextY)
                    if (zoom != 1f) {
                        fontSizeChange.value((currentFontSize.value * zoom).coerceIn(12f, 48f))
                    }
                }
            },
            contentAlignment = alignment
        ) {
        val captionText = buildAnnotatedString {
            visibleIndices.forEachIndexed { visibleIndex, index ->
                val word = line.words[index]
                val highlighted = emphasis.getOrElse(index) { false }
                val wordColor = if (highlighted) Color(style.activeWordColor) else Color(style.inactiveWordColor)
                withStyle(SpanStyle(color = wordColor)) { append(word.text) }
                if (visibleIndex < visibleIndices.lastIndex) append(" ")
            }
        }
        Text(
            text = captionText,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .offset(x = previewWidthDp * style.offsetX, y = previewHeightDp * style.offsetY),
            fontSize = style.fontSizeSp.coerceIn(12f, 48f).sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = captionFontFamily,
            textAlign = TextAlign.Center,
            lineHeight = (style.fontSizeSp.coerceIn(12f, 48f) * 1.12f).sp,
            maxLines = 2,
            softWrap = true,
            style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.95f), Offset(1.5f, 2f), 4f))
        )
        }
    }
}
