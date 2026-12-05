package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Test

class TransitionEngineTest {
    private fun clip(
        id: String,
        duration: Long = 10_000L,
        start: Long = 0L,
        end: Long = duration
    ) = FootageClip(id, "content://$id", duration, start, end, id)

    @Test
    fun transitionUsesVisibleTailAndHeadAtTheCut() {
        val left = clip("left", start = 0L, end = 9_000L)
        val right = clip("right", start = 1_000L, end = 10_000L)

        val plan = TransitionEngine.createCenteredPlan(left, right, 5_000L, 1_000)

        assertEquals(4_500L, plan.timelineStartMs)
        assertEquals(5_500L, plan.timelineEndMs)
        assertEquals(8_500L, plan.leftSourceStartMs)
        assertEquals(9_000L, plan.leftSourceEndMs)
        assertEquals(1_000L, plan.rightSourceStartMs)
        assertEquals(1_500L, plan.rightSourceEndMs)
    }

    @Test
    fun durationIsLimitedByTheShorterVisibleClip() {
        val left = clip("left", duration = 700L, end = 700L)
        val right = clip("right", duration = 2_000L, start = 400L, end = 1_600L)

        assertEquals(1_400, TransitionEngine.maxCenteredDurationMs(left, right))
        assertEquals(1_400, TransitionEngine.createCenteredPlan(left, right, 5_000L, 1_500).durationMs)
    }

    @Test
    fun fullLengthClipsCanUseTheirVisibleEndsForTransition() {
        val left = clip("left")
        val right = clip("right")

        assertEquals(2_000, TransitionEngine.maxCenteredDurationMs(left, right))
        assertEquals(500, TransitionEngine.createCenteredPlan(left, right, 5_000L, 500).durationMs)
    }
}
