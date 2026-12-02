package com.gitz.aieditor

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation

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
}
