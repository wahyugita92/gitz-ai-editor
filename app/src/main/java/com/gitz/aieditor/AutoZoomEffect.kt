package com.gitz.aieditor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import kotlin.math.max
import kotlin.math.min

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

/**
 * A restrained push-in for talking-head footage.
 * Each retained clip starts at 1.0x and eases to 1.06x over 1.4 seconds.
 */
@UnstableApi
object AutoZoomEffect {
    const val DURATION_US = 1_400_000L
    const val MAX_SCALE = 1.06f

    fun scaleAt(presentationTimeUs: Long): Float {
        val progress = (presentationTimeUs.toFloat() / DURATION_US.toFloat()).coerceIn(0f, 1f)
        val eased = progress * progress * (3f - 2f * progress)
        return 1f + (MAX_SCALE - 1f) * eased
    }

    fun create(): MatrixTransformation = MatrixTransformation { presentationTimeUs ->
        val scale = scaleAt(presentationTimeUs)
        Matrix().apply { postScale(scale, scale) }
    }

    /** Builds a per-clip transform from keyframes expressed in source-video time. */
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
        // If the first manual point is later than the clip start, begin at 1.0x
        // and animate toward that point instead of jumping to its scale immediately.
        if (points.first().timeMs > 0L) {
            points.add(0, ZoomKeyframe(0L, 1f))
        }

        fun interpolate(timeMs: Long): ZoomKeyframe {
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

        return MatrixTransformation { presentationTimeUs ->
            val point = interpolate(presentationTimeUs.coerceAtLeast(0L) / 1000L)
            Matrix().apply {
                postScale(point.scale, point.scale)
                postTranslate(point.offsetX * 500f, point.offsetY * 500f)
            }
        }
    }
}
