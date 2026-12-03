package com.gitz.aieditor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation

/**
 * Lightweight per-clip zoom transition.
 * Zoom In settles from 1.12x to 1x at the clip head.
 * Zoom Out grows from 1x to 1.12x at the clip tail.
 */
@UnstableApi
object ClipZoomTransitionEffect {
    fun create(
        clipDurationMs: Long,
        transitionDurationMs: Int,
        zoomIn: Boolean
    ): MatrixTransformation {
        val durationUs = transitionDurationMs.coerceIn(150, 900) * 1_000L
        val clipDurationUs = clipDurationMs.coerceAtLeast(1L) * 1_000L
        val activeDurationUs = durationUs.coerceAtMost(clipDurationUs)
        return MatrixTransformation { presentationTimeUs ->
            val timeUs = presentationTimeUs.coerceIn(0L, clipDurationUs)
            val progress = if (zoomIn) {
                (timeUs.toFloat() / activeDurationUs.toFloat()).coerceIn(0f, 1f)
            } else {
                ((clipDurationUs - timeUs).toFloat() / activeDurationUs.toFloat()).coerceIn(0f, 1f)
            }
            val eased = progress * progress * (3f - 2f * progress)
            val scale = if (zoomIn) 1.12f - 0.12f * eased else 1f + 0.12f * eased
            Matrix().apply { postScale(scale, scale) }
        }
    }
}
