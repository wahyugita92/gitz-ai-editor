package com.gitz.aieditor

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence

/**
 * A video-overlay slice aligned to the final edited timeline.
 * Timeline values are output milliseconds; source values retain the overlay's
 * original IN/OUT range.
 */
data class OverlayVideoSequencePlan(
    val overlayId: String,
    val sourceUri: String,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val opacity: Float
) {
    init {
        require(overlayId.isNotBlank())
        require(sourceUri.isNotBlank())
        require(timelineStartMs >= 0L && timelineEndMs > timelineStartMs)
        require(sourceStartMs >= 0L && sourceEndMs > sourceStartMs)
        require(scale in 0.1f..5f)
        require(offsetX in -1f..1f && offsetY in -1f..1f)
        require(opacity in 0f..1f)
    }
}

object OverlayVideoSequencePlanner {
    fun plan(
        overlays: List<OverlayClip>,
        segments: List<OverlayRenderSegment>
    ): List<OverlayVideoSequencePlan> {
        val videos = overlays.filter { it.mediaType == OverlayMediaType.VIDEO }
        if (videos.isEmpty() || segments.isEmpty()) return emptyList()
        val byId = videos.associateBy { it.id }
        return OverlayTimelineMapper.map(videos, segments).mapNotNull { slice ->
            val clip = byId[slice.overlayId] ?: return@mapNotNull null
            OverlayVideoSequencePlan(
                overlayId = clip.id,
                sourceUri = clip.sourceUri,
                timelineStartMs = slice.itemStartMs + segments.first { it.footageId == slice.footageId }.timelineStartMs,
                timelineEndMs = slice.itemEndMs + segments.first { it.footageId == slice.footageId }.timelineStartMs,
                sourceStartMs = slice.sourceStartMs,
                sourceEndMs = slice.sourceEndMs,
                scale = clip.scale,
                offsetX = clip.offsetX,
                offsetY = clip.offsetY,
                opacity = clip.opacity
            )
        }
    }
}

@UnstableApi
data class BuiltOverlayVideoSequence(
    val sequence: EditedMediaItemSequence,
    val settings: OverlaySettings
)

@UnstableApi
object OverlayVideoSequenceFactory {
    fun build(
        plans: List<OverlayVideoSequencePlan>,
        totalDurationMs: Long
    ): List<BuiltOverlayVideoSequence> {
        if (totalDurationMs <= 0L) return emptyList()
        return plans.mapNotNull { plan ->
            val startMs = plan.timelineStartMs.coerceIn(0L, totalDurationMs)
            val endMs = plan.timelineEndMs.coerceIn(startMs, totalDurationMs)
            if (endMs <= startMs) return@mapNotNull null

            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(plan.sourceUri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(plan.sourceStartMs)
                        .setEndPositionMs(plan.sourceEndMs)
                        .build()
                )
                .build()
            val editedItem = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(true)
                .build()
            val sequenceBuilder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
            if (startMs > 0L) sequenceBuilder.addGap(startMs * 1000L)
            sequenceBuilder.addItem(editedItem)
            val trailingGapMs = totalDurationMs - endMs
            if (trailingGapMs > 0L) sequenceBuilder.addGap(trailingGapMs * 1000L)

            val settings = StaticOverlaySettings.Builder()
                .setScale(plan.scale, plan.scale)
                .setAlphaScale(plan.opacity)
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(plan.offsetX, plan.offsetY)
                .build()
            BuiltOverlayVideoSequence(sequenceBuilder.build(), settings)
        }
    }

    fun compositorSettings(
        overlaySettings: List<OverlaySettings>
    ): VideoCompositorSettings = object : VideoCompositorSettings {
        override fun getOutputSize(inputSizes: List<Size>): Size = inputSizes.first()

        override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
            // Sequence 0 is the main footage; overlay sequences follow it in order.
            return if (inputId == 0) {
                VideoCompositorSettings.DEFAULT.getOverlaySettings(inputId, presentationTimeUs)
            } else {
                overlaySettings.getOrNull(inputId - 1)
                    ?: VideoCompositorSettings.DEFAULT.getOverlaySettings(inputId, presentationTimeUs)
            }
        }
    }
}
