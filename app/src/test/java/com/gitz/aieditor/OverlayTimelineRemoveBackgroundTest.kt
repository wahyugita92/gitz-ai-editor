package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayTimelineRemoveBackgroundTest {
    @Test
    fun removeBackgroundSettingSurvivesVersionOneRoundTrip() {
        val clip = OverlayClip(
            id = "overlay-test",
            sourceUri = "content://media/test",
            mediaType = OverlayMediaType.VIDEO,
            sourceDurationMs = 4_000L,
            removeBackground = true
        )

        val restored = OverlayTimelineCodec.decode(
            OverlayTimelineCodec.encode(OverlayTimeline(listOf(clip)))
        ).clips.single()

        assertEquals(true, restored.removeBackground)
    }

    @Test
    fun oldVersionOneRecordsDefaultRemoveBackgroundToOff() {
        val oldRecord = """{"version":1,"clips":[{"id":"old","sourceUri":"content://media/old","mediaType":"VIDEO","sourceDurationMs":4000}]}"""

        val restored = OverlayTimelineCodec.decode(oldRecord).clips.single()

        assertEquals(false, restored.removeBackground)
    }
}
