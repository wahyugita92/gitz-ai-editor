package com.gitz.aieditor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation

@UnstableApi
object ClipSpinTransitionEffect {
    fun create(clipDurationMs: Long, transitionDurationMs: Int): MatrixTransformation {
        val clipDurationUs = clipDurationMs.coerceAtLeast(1L) * 1_000L
        val requestedUs = transitionDurationMs.coerceIn(150, 900) * 1_000L
        val activeUs = requestedUs.coerceAtMost((clipDurationUs / 2L).coerceAtLeast(1L))
        fun ease(value: Float): Float {
            val t = value.coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        return MatrixTransformation { presentationTimeUs ->
            val time = presentationTimeUs.coerceIn(0L, clipDurationUs)
            val enterProgress = if (time < activeUs) 1f - time.toFloat() / activeUs.toFloat() else 0f
            val remaining = clipDurationUs - time
            val exitProgress = if (remaining < activeUs) 1f - remaining.toFloat() / activeUs.toFloat() else 0f
            val angle = 360f * (ease(enterProgress) - ease(exitProgress))
            Matrix().apply { postRotate(angle) }
        }
    }
}
