package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTimelineTest {
    private fun image(
        id: String = "image-1",
        positionMs: Long = 2_000L,
        trimStartMs: Long = 500L,
        trimEndMs: Long = 4_500L
    ) = OverlayClip(
        id = id,
        sourceUri = "content://media/$id",
        mediaType = OverlayMediaType.IMAGE,
        sourceDurationMs = 5_000L,
        positionMs = positionMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs
    )

    @Test
    fun durationAndEndPositionUseTrimmedSourceRange() {
        val clip = image()
        assertEquals(4_000L, clip.durationMs)
        assertEquals(6_000L, clip.endPositionMs)
    }

    @Test
    fun timelineAddReplaceMoveAndRemoveKeepClipIdentity() {
        val first = image()
        val second = image(id = "image-2", positionMs = 8_000L)
        val timeline = OverlayTimeline().add(first).add(second)
        val changed = timeline.replace(first.copy(opacity = 0.4f))
        assertEquals(0.4f, changed.clips.first().opacity)
        val moved = changed.move("image-2", 0)
        assertEquals("image-2", moved.clips.first().id)
        assertEquals(listOf("image-2"), moved.remove("image-1").clips.map { it.id })
    }

    @Test
    fun codecRoundTripPreservesIndependentOverlaySettings() {
        val video = OverlayClip(
            id = "video-1",
            sourceUri = "content://media/video-1",
            mediaType = OverlayMediaType.VIDEO,
            sourceDurationMs = 12_000L,
            positionMs = 3_000L,
            trimStartMs = 1_000L,
            trimEndMs = 9_000L,
            scale = 1.7f,
            offsetX = -0.25f,
            offsetY = 0.35f,
            opacity = 0.75f,
            volume = 0.3f,
            muted = true,
            label = "B-roll"
        )
        val decoded = OverlayTimelineCodec.decode(
            OverlayTimelineCodec.encode(OverlayTimeline(listOf(video)))
        ).clips.single()

        assertEquals(video.id, decoded.id)
        assertEquals(video.sourceUri, decoded.sourceUri)
        assertEquals(video.mediaType, decoded.mediaType)
        assertEquals(video.positionMs, decoded.positionMs)
        assertEquals(video.trimStartMs, decoded.trimStartMs)
        assertEquals(video.trimEndMs, decoded.trimEndMs)
        assertEquals(video.scale, decoded.scale)
        assertEquals(video.offsetX, decoded.offsetX)
        assertEquals(video.offsetY, decoded.offsetY)
        assertEquals(video.opacity, decoded.opacity)
        assertEquals(video.volume, decoded.volume)
        assertTrue(decoded.muted)
        assertEquals(video.label, decoded.label)
    }

    @Test
    fun codecSkipsMalformedAndDuplicateIds() {
        val raw = """{"version":1,"clips":[
            {"id":"same","sourceUri":"content://one","mediaType":"IMAGE","sourceDurationMs":1000},
            {"id":"same","sourceUri":"content://two","mediaType":"IMAGE","sourceDurationMs":1000},
            {"id":"bad","sourceUri":"content://bad","mediaType":"IMAGE","sourceDurationMs":0}
        ]}"""
        val decoded = OverlayTimelineCodec.decode(raw)
        assertEquals(1, decoded.clips.size)
        assertEquals("same", decoded.clips.single().id)
        assertFalse(OverlayTimelineCodec.decode("""{"version":2,"clips":[]}""").clips.isNotEmpty())
    }
}
