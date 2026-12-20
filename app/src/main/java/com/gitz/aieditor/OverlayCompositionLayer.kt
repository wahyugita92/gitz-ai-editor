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
 * One independently composited OVERLAY slice. List order follows OverlayTimeline.clips:
 * later clips are submitted later to the compositor and therefore sit above earlier ones.
 */
data class OverlayCompositionLayerPlan(
    val overlayId: String,
    val mediaType: OverlayMediaType,
    val sourceUri: String,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val opacity: Float
)

@UnstableApi
data class BuiltOverlayCompositionLayer(
    val overlayId: String,
    val sequence: EditedMediaItemSequence,
    val settings: OverlaySettings
)

internal fun overlayLayerIndexForInput(inputId: Int, layerCount: Int): Int =
    layerCount - 1 - inputId

internal fun mainVideoInputIndex(inputCount: Int): Int = inputCount - 1

object OverlayCompositionLayerPlanner {
    fun plan(
        overlays: List<OverlayClip>,
        segments: List<OverlayRenderSegment>
    ): List<OverlayCompositionLayerPlan> {
        if (overlays.isEmpty() || segments.isEmpty()) return emptyList()
        val byId = overlays.associateBy { it.id }
        return OverlayTimelineMapper.map(overlays, segments).mapNotNull { slice ->
            val clip = byId[slice.overlayId] ?: return@mapNotNull null
            val segment = segments.firstOrNull { it.footageId == slice.footageId }
                ?: return@mapNotNull null
            OverlayCompositionLayerPlan(
                overlayId = clip.id,
                mediaType = clip.mediaType,
                sourceUri = clip.sourceUri,
                timelineStartMs = segment.timelineStartMs + slice.itemStartMs,
                timelineEndMs = segment.timelineStartMs + slice.itemEndMs,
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
object OverlayCompositionLayerFactory {
    fun build(
        plans: List<OverlayCompositionLayerPlan>,
        totalDurationMs: Long
    ): List<BuiltOverlayCompositionLayer> {
        if (totalDurationMs <= 0L) return emptyList()
        return plans.mapNotNull { plan ->
            val startMs = plan.timelineStartMs.coerceIn(0L, totalDurationMs)
            val endMs = plan.timelineEndMs.coerceIn(startMs, totalDurationMs)
            if (endMs <= startMs) return@mapNotNull null

            val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(plan.sourceUri))
            val editedItemBuilder: EditedMediaItem.Builder
            when (plan.mediaType) {
                OverlayMediaType.IMAGE -> {
                    mediaItemBuilder.setImageDurationMs(endMs - startMs)
                    editedItemBuilder = EditedMediaItem.Builder(mediaItemBuilder.build())
                        .setFrameRate(30)
                }
                OverlayMediaType.VIDEO -> {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(plan.sourceStartMs)
                            .setEndPositionMs(plan.sourceEndMs)
                            .build()
                    )
                    editedItemBuilder = EditedMediaItem.Builder(mediaItemBuilder.build())
                        .setRemoveAudio(true)
                }
            }

            val sequenceBuilder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
            if (startMs > 0L) sequenceBuilder.addGap(startMs * 1000L)
            sequenceBuilder.addItem(editedItemBuilder.build())
            val trailingGapMs = totalDurationMs - endMs
            if (trailingGapMs > 0L) sequenceBuilder.addGap(trailingGapMs * 1000L)

            val settings = StaticOverlaySettings.Builder()
                .setScale(plan.scale, plan.scale)
                .setAlphaScale(plan.opacity)
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(plan.offsetX, plan.offsetY)
                .build()
            BuiltOverlayCompositionLayer(plan.overlayId, sequenceBuilder.build(), settings)
        }
    }

    fun compositorSettings(
        layerSettings: List<OverlaySettings>
    ): VideoCompositorSettings = object : VideoCompositorSettings {
        // Composition's compositor draws the first registered input on top.
        // The main VIDEO sequence is deliberately placed last, so it is the bottom layer.
        override fun getOutputSize(inputSizes: List<Size>): Size = inputSizes[mainVideoInputIndex(inputSizes.size)]

        override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
            // Sequences are ordered highest-z overlay first, then lower-z overlays,
            // with the main VIDEO sequence last.
            val layerIndex = overlayLayerIndexForInput(inputId, layerSettings.size)
            return if (layerIndex in layerSettings.indices) {
                layerSettings[layerIndex]
            } else {
                VideoCompositorSettings.DEFAULT.getOverlaySettings(inputId, presentationTimeUs)
            }
        }
    }
}
