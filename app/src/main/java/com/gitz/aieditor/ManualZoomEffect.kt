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

    fun createManual(
        keyframes: List<ZoomKeyframe>,
        clipStartMs: Long,
        clipEndMs: Long
    ): MatrixTransformation? {
        val points = keyframes
            .filter { it.timeMs >= clipStartMs && it.timeMs <= clipEndMs }
            .sortedBy { it.timeMs }
            .map { it.copy(timeMs = it.timeMs - clipStartMs) }
            .toMutableList()
        if (points.isEmpty()) return null
        if (points.first().timeMs > 0L) points.add(0, ZoomKeyframe(0L, 1f))

        return MatrixTransformation { presentationTimeUs ->
            val point = interpolateKeyframe(points, presentationTimeUs.coerceAtLeast(0L) / 1000L)
                ?: ZoomKeyframe(0L, 1f)
            Matrix().apply {
                postScale(point.scale, point.scale)
                // MatrixTransformation operates in normalized device coordinates (-1..1).
                // A unit offset moves the image by half the output frame, matching Preview.
                // Preview positive Y is downward; Media3 normalized device coordinates are upward.
                postTranslate(point.offsetX, -point.offsetY)
            }
        }
    }
}
