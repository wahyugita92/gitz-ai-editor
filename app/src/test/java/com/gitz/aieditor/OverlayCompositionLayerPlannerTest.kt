package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayCompositionLayerPlannerTest {
    @Test
    fun keepsMixedImageAndVideoLayersInOverlayTrackOrder() {
        val image = OverlayClip(
            id = "image-first",
            sourceUri = "content://image/1",
            mediaType = OverlayMediaType.IMAGE,
            sourceDurationMs = 5000L,
            positionMs = 1000L,
            scale = 0.6f,
            opacity = 0.8f
        )
        val video = OverlayClip(
            id = "video-second",
            sourceUri = "content://video/2",
            mediaType = OverlayMediaType.VIDEO,
            sourceDurationMs = 5000L,
            positionMs = 2000L,
            scale = 0.4f,
            opacity = 0.5f
        )
        val imageLast = OverlayClip(
            id = "image-last",
            sourceUri = "content://image/3",
            mediaType = OverlayMediaType.IMAGE,
            sourceDurationMs = 5000L,
            positionMs = 2500L
        )

        val plans = OverlayCompositionLayerPlanner.plan(
            listOf(image, video, imageLast),
            listOf(OverlayRenderSegment("main", 0L, 5000L))
        )

        assertEquals(listOf("image-first", "video-second", "image-last"), plans.map { it.overlayId })
        assertEquals(
            listOf(OverlayMediaType.IMAGE, OverlayMediaType.VIDEO, OverlayMediaType.IMAGE),
            plans.map { it.mediaType }
        )
        assertEquals(1000L, plans[0].timelineStartMs)
        assertEquals(2000L, plans[1].timelineStartMs)
        assertEquals(2500L, plans[2].timelineStartMs)
        assertEquals(0.6f, plans[0].scale)
        assertEquals(0.5f, plans[1].opacity)
    }

    @Test
    fun splitsEachMixedLayerAtMainFootageBoundaries() {
        val image = OverlayClip(
            id = "image",
            sourceUri = "content://image",
            mediaType = OverlayMediaType.IMAGE,
            sourceDurationMs = 8000L,
            positionMs = 3000L,
            trimStartMs = 1000L,
            trimEndMs = 7000L
        )
        val video = OverlayClip(
            id = "video",
            sourceUri = "content://video",
            mediaType = OverlayMediaType.VIDEO,
            sourceDurationMs = 8000L,
            positionMs = 3000L,
            trimStartMs = 1000L,
            trimEndMs = 7000L
        )
        val segments = listOf(
            OverlayRenderSegment("main-a", 0L, 5000L),
            OverlayRenderSegment("main-b", 5000L, 4000L)
        )

        val plans = OverlayCompositionLayerPlanner.plan(listOf(image, video), segments)

        assertEquals(4, plans.size)
        assertEquals(listOf("image", "image", "video", "video"), plans.map { it.overlayId })
        assertEquals(listOf(3000L, 5000L, 3000L, 5000L), plans.map { it.timelineStartMs })
        assertEquals(listOf(5000L, 9000L, 5000L, 9000L), plans.map { it.timelineEndMs })
        assertTrue(plans.all { it.sourceEndMs > it.sourceStartMs })
    }
    @Test
    fun compositorMapsTopmostOverlayToFirstInputAndMainVideoToLastInput() {
        assertEquals(1, overlayLayerIndexForInput(inputId = 0, layerCount = 2))
        assertEquals(0, overlayLayerIndexForInput(inputId = 1, layerCount = 2))
        assertEquals(2, mainVideoInputIndex(inputCount = 3))
    }

    @Test
    fun overlayGapFramesAreHiddenAndActiveIntervalsAreHalfOpen() {
        assertEquals(false, isOverlayLayerVisibleAt(999_999L, 1000L, 5000L))
        assertEquals(true, isOverlayLayerVisibleAt(1_000_000L, 1000L, 5000L))
        assertEquals(true, isOverlayLayerVisibleAt(4_999_999L, 1000L, 5000L))
        assertEquals(false, isOverlayLayerVisibleAt(5_000_000L, 1000L, 5000L))
    }

}
