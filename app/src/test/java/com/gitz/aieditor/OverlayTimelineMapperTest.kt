package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayTimelineMapperTest {
    private fun image(
        id: String,
        positionMs: Long,
        trimStartMs: Long,
        trimEndMs: Long
    ) = OverlayClip(
        id = id,
        sourceUri = "content://media/$id",
        mediaType = OverlayMediaType.IMAGE,
        sourceDurationMs = 10_000L,
        positionMs = positionMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs
    )

    @Test
    fun mapsOverlayAcrossTwoAdjacentFootageItems() {
        val overlay = image("overlay", 8_000L, 1_000L, 6_000L)
        val segments = listOf(
            OverlayRenderSegment("footage-a", 0L, 10_000L),
            OverlayRenderSegment("footage-b", 10_000L, 10_000L)
        )

        val slices = OverlayTimelineMapper.map(listOf(overlay), segments)

        assertEquals(2, slices.size)
        assertEquals(8_000L, slices[0].itemStartMs)
        assertEquals(10_000L, slices[0].itemEndMs)
        assertEquals(1_000L, slices[0].sourceStartMs)
        assertEquals(3_000L, slices[0].sourceEndMs)
        assertEquals(0L, slices[1].itemStartMs)
        assertEquals(4_000L, slices[1].itemEndMs)
        assertEquals(3_000L, slices[1].sourceStartMs)
        assertEquals(7_000L, slices[1].sourceEndMs)
    }

    @Test
    fun usesHalfOpenIntervalsAtExactFootageBoundary() {
        val overlay = image("overlay", 0L, 0L, 10_000L)
        val segments = listOf(
            OverlayRenderSegment("footage-a", 0L, 5_000L),
            OverlayRenderSegment("footage-b", 5_000L, 5_000L)
        )

        val slices = OverlayTimelineMapper.map(listOf(overlay), segments)

        assertEquals(2, slices.size)
        assertEquals(5_000L, slices[0].itemEndMs)
        assertEquals(0L, slices[1].itemStartMs)
        assertEquals(5_000L, slices[1].sourceStartMs)
    }

    @Test
    fun ignoresOverlaysOutsideExportedTimeline() {
        val before = image("before", 0L, 0L, 1_000L)
        val after = image("after", 9_000L, 0L, 1_000L)
        val segments = listOf(OverlayRenderSegment("footage", 2_000L, 5_000L))

        assertEquals(emptyList<OverlayRenderSlice>(), OverlayTimelineMapper.map(listOf(before, after), segments))
    }

    @Test
    fun rejectsOverlappingOutputSegments() {
        val segments = listOf(
            OverlayRenderSegment("a", 0L, 6_000L),
            OverlayRenderSegment("b", 5_000L, 4_000L)
        )
        try {
            OverlayTimelineMapper.map(listOf(image("overlay", 0L, 0L, 1_000L)), segments)
            throw AssertionError("Expected overlapping segments to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: mapping must not silently double-composite across output items.
        }
    }
}
