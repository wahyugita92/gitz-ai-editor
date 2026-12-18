package com.gitz.aieditor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation

/** A manual transform point on the original source-video timeline. */
data class ZoomKeyframe(
    val timeMs: Long,
    val scale: Float,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    init {
        require(timeMs >= 0L)
        require(scale in 1f..2.5f)
        require(offsetX in -1f..1f && offsetY in -1f..1f)
    }
}

/** Builds a manual per-clip transform from keyframes expressed in source-video time. */
@UnstableApi
object ManualZoomEffect {
    /** Uses the same smooth interpolation for Preview and every rendered clip. */
    fun interpolateKeyframe(keyframes: List<ZoomKeyframe>, timeMs: Long): ZoomKeyframe? {
        if (keyframes.isEmpty()) return null
        val points = keyframes.sortedBy { it.timeMs }.toMutableList()
        if (points.first().timeMs > 0L) points.add(0, ZoomKeyframe(0L, 1f))
        if (timeMs <= points.first().timeMs) return points.first()
        if (timeMs >= points.last().timeMs) return points.last()
        val rightIndex = points.indexOfFirst { it.timeMs >= timeMs }.coerceAtLeast(1)
        val left = points[rightIndex - 1]
        val right = points[rightIndex]
        val span = (right.timeMs - left.timeMs).coerceAtLeast(1L)
        val t = ((timeMs - left.timeMs).toFloat() / span).coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        return ZoomKeyframe(
            timeMs = timeMs,
            scale = left.scale + (right.scale - left.scale) * eased,
            offsetX = left.offsetX + (right.offsetX - left.offsetX) * eased,
            offsetY = left.offsetY + (right.offsetY - left.offsetY) * eased
        )
    }

    /**
     * Combines the keyframe zoom and per-footage pinch transform into one matrix.
     * Preview applies both in one graphicsLayer; keeping one render matrix avoids
     * effect-order multiplication that can scale a pan offset a second time.
     */
    fun createCombined(
        keyframes: List<ZoomKeyframe>,
        clipStartMs: Long,
        canvasScale: Float,
        canvasOffsetX: Float,
        canvasOffsetY: Float
    ): MatrixTransformation? {
        val safeCanvasScale = canvasScale.coerceIn(0.5f, 4f)
        // Preview keeps the live pan offset without a magnitude clamp. Do the same
        // in Render; clamping here made large pans export at a different position.
        val safeOffsetX = canvasOffsetX.takeIf { it.isFinite() } ?: 0f
        val safeOffsetY = canvasOffsetY.takeIf { it.isFinite() } ?: 0f
        if (keyframes.isEmpty() && safeCanvasScale == 1f && safeOffsetX == 0f && safeOffsetY == 0f) {
            return null
        }

        return MatrixTransformation { presentationTimeUs ->
            val sourceTimeMs = clipStartMs + presentationTimeUs.coerceAtLeast(0L) / 1000L
            val point = interpolateKeyframe(keyframes, sourceTimeMs) ?: ZoomKeyframe(sourceTimeMs, 1f)
            Matrix().apply {
                postScale(safeCanvasScale * point.scale, safeCanvasScale * point.scale)
                // Media3 uses normalized device coordinates (-1..1), with positive Y upward.
                // Preview uses pixels and positive Y downward. These translations are equivalent.
                postTranslate(safeOffsetX * 2f + point.offsetX, -(safeOffsetY * 2f + point.offsetY))
            }
        }
    }
}
