package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayVideoSequencePlannerTest {
    @Test
    fun mapsVideoOverlayAcrossAdjacentFootageSegmentsWithoutLosingSourceTime() {
        val overlay = OverlayClip(
            id = "video-overlay",
            sourceUri = "content://video/overlay",
            mediaType = OverlayMediaType.VIDEO,
            sourceDurationMs = 10000L,
            positionMs = 3000L,
            trimStartMs = 1000L,
            trimEndMs = 9000L,
            scale = 0.5f,
            offsetX = 0.25f,
            offsetY = -0.2f,
            opacity = 0.7f
        )
        val segments = listOf(
            OverlayRenderSegment("main-a", 0L, 5000L),
            OverlayRenderSegment("main-b", 5000L, 4000L)
        )

        val plans = OverlayVideoSequencePlanner.plan(listOf(overlay), segments)

        assertEquals(2, plans.size)
        assertEquals(3000L, plans[0].timelineStartMs)
        assertEquals(5000L, plans[0].timelineEndMs)
        assertEquals(1000L, plans[0].sourceStartMs)
        assertEquals(3000L, plans[0].sourceEndMs)
        assertEquals(5000L, plans[1].timelineStartMs)
        assertEquals(9000L, plans[1].timelineEndMs)
        assertEquals(3000L, plans[1].sourceStartMs)
        assertEquals(7000L, plans[1].sourceEndMs)
        assertEquals(0.5f, plans[1].scale)
        assertEquals(0.25f, plans[1].offsetX)
        assertEquals(-0.2f, plans[1].offsetY)
        assertEquals(0.7f, plans[1].opacity)
    }

    @Test
    fun ignoresImageOverlaysAndVideoOutsideExportedTimeline() {
        val image = OverlayClip(
            id = "image",
            sourceUri = "content://image",
            mediaType = OverlayMediaType.IMAGE,
            sourceDurationMs = 3000L
        )
        val video = OverlayClip(
            id = "video",
            sourceUri = "content://video",
            mediaType = OverlayMediaType.VIDEO,
            sourceDurationMs = 3000L,
            positionMs = 5000L
        )

        val plans = OverlayVideoSequencePlanner.plan(
            listOf(image, video),
            listOf(OverlayRenderSegment("main", 0L, 4000L))
        )

        assertTrue(plans.isEmpty())
    }
}
