package com.gitz.aieditor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation

/**
 * Per-clip directional motion transition.
 * The clip enters from one side and exits toward the opposite side.
 * This is a transform-based transition, not an overlapping cross-dissolve.
 */
@UnstableApi
object ClipMotionTransitionEffect {
    fun create(
        clipDurationMs: Long,
        transitionDurationMs: Int,
        style: String
    ): MatrixTransformation {
        val clipDurationUs = clipDurationMs.coerceAtLeast(1L) * 1_000L
        val requestedDurationUs = transitionDurationMs.coerceIn(150, 900) * 1_000L
        val activeDurationUs = requestedDurationUs.coerceAtMost((clipDurationUs / 2L).coerceAtLeast(1L))
        val distance = if (style.startsWith("Whip")) 1_350f else 1_080f
        val direction = if (style.endsWith("Right")) -1f else 1f

        fun ease(value: Float): Float {
            val t = value.coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        return MatrixTransformation { presentationTimeUs ->
            val time = presentationTimeUs.coerceIn(0L, clipDurationUs)
            val enter = if (time < activeDurationUs) {
                direction * distance * (1f - ease(time.toFloat() / activeDurationUs.toFloat()))
            } else 0f
            val remaining = clipDurationUs - time
            val leave = if (remaining < activeDurationUs) {
                -direction * distance * ease((activeDurationUs - remaining).toFloat() / activeDurationUs.toFloat())
            } else 0f
            Matrix().apply {
                postTranslate(enter + leave, 0f)
            }
        }
    }
}
