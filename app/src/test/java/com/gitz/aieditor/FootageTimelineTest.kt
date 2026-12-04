package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FootageTimelineTest {
    private fun clip(id: String, uri: String, duration: Long = 10_000L) =
        FootageClip(id = id, sourceUri = uri, sourceDurationMs = duration, label = id)

    @Test
    fun addAndReorderKeepsClipIdentityAndTrim() {
        val first = clip("a", "content://a").copy(trimStartMs = 1_000L, trimEndMs = 8_000L)
        val second = clip("b", "content://b")
        val timeline = FootageTimeline().add(first).add(second)
        val reordered = timeline.move("b", 0)

        assertEquals(listOf("b", "a"), reordered.clips.map { it.id })
        assertEquals("content://a", reordered.clips[1].sourceUri)
        assertEquals(1_000L, reordered.clips[1].trimStartMs)
        assertEquals(8_000L, reordered.clips[1].trimEndMs)
        assertEquals(17_000L, reordered.totalDurationMs)
    }

    @Test
    fun replacingSourcePreservesClipIdAndTimelinePosition() {
        val timeline = FootageTimeline().add(clip("a", "content://old"))
        val replaced = timeline.replaceSource("a", "content://new", 5_000L, "New shot")

        assertEquals("a", replaced.clips.single().id)
        assertEquals("content://new", replaced.clips.single().sourceUri)
        assertEquals("New shot", replaced.clips.single().label)
        assertEquals(5_000L, replaced.clips.single().durationMs)
    }

    @Test
    fun trimAndRemoveOnlyAffectSelectedClip() {
        val timeline = FootageTimeline().add(clip("a", "content://a")).add(clip("b", "content://b"))
        val edited = timeline.trim("a", 2_000L, 7_000L).remove("b")

        assertEquals(listOf("a"), edited.clips.map { it.id })
        assertEquals(5_000L, edited.totalDurationMs)
        assertEquals(20_000L, timeline.totalDurationMs)
    }

    @Test
    fun duplicateIdsAreRejected() {
        val first = clip("same", "content://a")
        assertThrows(IllegalArgumentException::class.java) {
            FootageTimeline().add(first).add(first.copy(sourceUri = "content://b"))
        }
    }

    @Test
    fun movingToSamePositionDoesNotChangeTimeline() {
        val timeline = FootageTimeline().add(clip("a", "content://a")).add(clip("b", "content://b"))
        assertEquals(timeline, timeline.move("a", 0))
        assertNotEquals(timeline.clips[0].id, timeline.move("a", 1).clips[0].id)
    }
}
