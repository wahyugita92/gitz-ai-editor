package com.gitz.aieditor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Caption preview with center snapping guides. Offsets are normalized to the
 * video frame, matching the normalized coordinates consumed by the exporter.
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

    val activeIndex = activeCaptionWordIndex(line, positionMs)
    if (activeIndex < 0) return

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
    var showVerticalGuide by remember { mutableStateOf(false) }
    var showHorizontalGuide by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val previewWidthDp = maxWidth
        val previewHeightDp = maxHeight
        val density = LocalDensity.current
        val previewWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val previewHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
        // Match CaptionCanvasOverlay's pixel font scale (1080x1920 reference),
        // then convert pixels back to Compose sp for this device density.
        val exportScale = kotlin.math.min(previewWidthPx / 1080f, previewHeightPx / 1920f).coerceAtLeast(0.35f)
        val previewFontSizeSp = (style.fontSizeSp.coerceIn(12f, 48f) * 3f * exportScale / density.density).coerceAtLeast(1f)
        val baseY = when (style.position) {
            CaptionPosition.TOP_CENTER -> -0.32f
            CaptionPosition.CENTER -> 0f
            CaptionPosition.BOTTOM_CENTER -> 0.32f
        }

        Box(
            modifier = Modifier.fillMaxSize().pointerInput(previewWidthPx, previewHeightPx, style.position) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (pan.x != 0f || pan.y != 0f) {
                        val rawX = (currentOffsetX.value + pan.x / previewWidthPx).coerceIn(-0.45f, 0.45f)
                        val rawY = (currentOffsetY.value + pan.y / previewHeightPx).coerceIn(-0.45f, 0.45f)
                        val snapThreshold = 0.022f
                        val snapX = kotlin.math.abs(rawX) <= snapThreshold
                        val centerOffsetY = -baseY
                        val snapY = kotlin.math.abs(rawY - centerOffsetY) <= snapThreshold
                        val nextX = if (snapX) 0f else rawX
                        val nextY = if (snapY) centerOffsetY else rawY
                        showVerticalGuide = snapX
                        showHorizontalGuide = snapY
                        positionChange.value(nextX, nextY)
                    } else {
                        showVerticalGuide = false
                        showHorizontalGuide = false
                    }
                    if (zoom != 1f) {
                        fontSizeChange.value((currentFontSize.value * zoom).coerceIn(12f, 48f))
                    }
                }
                showVerticalGuide = false
                showHorizontalGuide = false
            },
            contentAlignment = Alignment.Center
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
                    .fillMaxWidth(0.90f)
                    .wrapContentHeight()
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .offset(
                        x = previewWidthDp * style.offsetX,
                        y = previewHeightDp * (baseY + style.offsetY)
                    ),
                fontSize = previewFontSizeSp.sp,
                maxLines = if (style.animation == CaptionAnimationMode.WORD_REPLACE) 1 else Int.MAX_VALUE,
                softWrap = style.animation != CaptionAnimationMode.WORD_REPLACE,
                fontWeight = FontWeight.SemiBold,
                fontFamily = captionFontFamily,
                textAlign = TextAlign.Center,
                lineHeight = (previewFontSizeSp * 1.12f).sp,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = Shadow(Color.Black.copy(alpha = 0.95f), Offset(1.5f, 2f), 4f)
                )
            )
        }

        // Guides are drawn over the video only while the caption is snapped to center.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val guideColor = Color(0xFF36E5FF).copy(alpha = 0.9f)
            val stroke = 1.dp.toPx()
            if (showVerticalGuide) {
                drawLine(guideColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), stroke)
            }
            if (showHorizontalGuide) {
                drawLine(guideColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), stroke)
            }
        }
    }
}
