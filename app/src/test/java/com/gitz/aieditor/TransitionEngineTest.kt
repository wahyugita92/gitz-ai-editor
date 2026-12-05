package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TransitionEngineTest {
    private fun clip(
        id: String,
        duration: Long = 10_000L,
        start: Long = 0L,
        end: Long = duration
    ) = FootageClip(id, "content://$id", duration, start, end, id)

    @Test
    fun centeredOneSecondTransitionSplitsEvenlyAroundEditPoint() {
        val left = clip("left", start = 0L, end = 9_000L)
        val right = clip("right", start = 1_000L, end = 10_000L)

        val plan = TransitionEngine.createCenteredPlan(left, right, 5_000L, 1_000)

        assertEquals(4_500L, plan.timelineStartMs)
        assertEquals(5_500L, plan.timelineEndMs)
        assertEquals(8_500L, plan.leftSourceStartMs)
        assertEquals(9_500L, plan.leftSourceEndMs)
        assertEquals(500L, plan.rightSourceStartMs)
        assertEquals(1_500L, plan.rightSourceEndMs)
    }

    @Test
    fun durationIsLimitedByTheSmallerAvailableHandle() {
        val left = clip("left", end = 9_000L) // 1s after the visible out point
        val right = clip("right", start = 400L) // 400ms before the visible in point

        assertEquals(800, TransitionEngine.maxCenteredDurationMs(left, right))
        assertEquals(800, TransitionEngine.createCenteredPlan(left, right, 5_000L, 1_500).durationMs)
    }

    @Test
    fun fullLengthClipsDoNotPretendToHaveCenteredHandles() {
        val left = clip("left")
        val right = clip("right")

        assertEquals(0, TransitionEngine.maxCenteredDurationMs(left, right))
        assertThrows(IllegalArgumentException::class.java) {
            TransitionEngine.createCenteredPlan(left, right, 5_000L, 500)
        }
    }
}
