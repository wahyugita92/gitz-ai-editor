package com.gitz.aieditor

import android.util.Size
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.StaticOverlaySettings

/**
 * One video layer in the final composition. Times are expressed on the output
 * timeline, after accounting for transition overlaps.
 */
data class CrossDissolveVideoLayer(
    val startMs: Long,
    val durationMs: Long,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
) {
    init {
        require(startMs >= 0L)
        require(durationMs > 0L)
        require(fadeInMs in 0L..durationMs)
        require(fadeOutMs in 0L..durationMs)
    }

    fun alphaAt(outputTimeMs: Long): Float {
        val localMs = outputTimeMs - startMs
        if (localMs < 0L || localMs > durationMs) return 0f

        // Later sequences are composited above earlier sequences. Keep the
        // outgoing layer fully opaque; fading it as well as the incoming layer
        // would blend both against transparency and create an unintended dip.
        // The incoming layer alone ramps from transparent to opaque.
        if (fadeInMs > 0L && localMs < fadeInMs) {
            return (localMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        return 1f
    }
}

/**
 * Applies per-sequence alpha ramps for overlapping footage layers.
 *
 * The composition must list sequences in the same order as [layers].
 */
@UnstableApi
class CrossDissolveVideoCompositorSettings(
    private val layers: List<CrossDissolveVideoLayer>
) : VideoCompositorSettings {
    init {
        require(layers.isNotEmpty()) { "At least one video layer is required." }
    }

    override fun getOutputSize(inputSizes: MutableList<Size>): Size {
        require(inputSizes.isNotEmpty()) { "Video compositor received no input sizes." }
        return inputSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }!!
    }

    override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
        val layer = layers.getOrNull(inputId)
            ?: return StaticOverlaySettings.Builder().setAlphaScale(0f).build()
        val outputTimeMs = presentationTimeUs / 1_000L
        return StaticOverlaySettings.Builder()
            .setAlphaScale(layer.alphaAt(outputTimeMs))
            .build()
    }
}
