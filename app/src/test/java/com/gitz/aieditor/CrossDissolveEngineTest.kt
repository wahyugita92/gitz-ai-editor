package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Test

class CrossDissolveEngineTest {
    private fun clip(
        id: String,
        duration: Long = 10_000L,
        start: Long = 0L,
        end: Long = duration
    ) = FootageClip(id, "content://$id", duration, start, end, id)

    @Test
    fun twoSecondDissolveUsesTwoSecondsFromEachClipAtNormalSpeed() {
        val left = clip("left", start = 0L, end = 9_000L)
        val right = clip("right", start = 1_000L, end = 10_000L)

        val plan = CrossDissolveEngine.createPlan(left, right, 9_000L, 2_000)

        assertEquals(2_000, plan.durationMs)
        assertEquals(7_000L, plan.timelineStartMs)
        assertEquals(9_000L, plan.timelineEndMs)
        assertEquals(7_000L, plan.outgoingSourceStartMs)
        assertEquals(9_000L, plan.outgoingSourceEndMs)
        assertEquals(1_000L, plan.incomingSourceStartMs)
        assertEquals(3_000L, plan.incomingSourceEndMs)
    }

    @Test
    fun alphaMovesLinearlyAcrossTheWholeOverlap() {
        val plan = CrossDissolveEngine.createPlan(clip("left"), clip("right"), 10_000L, 2_000)

        assertEquals(1f, plan.outgoingAlphaAt(0L), 0.0001f)
        assertEquals(0.5f, plan.outgoingAlphaAt(1_000L), 0.0001f)
        assertEquals(0f, plan.outgoingAlphaAt(2_000L), 0.0001f)
        assertEquals(0f, plan.incomingAlphaAt(0L), 0.0001f)
        assertEquals(0.5f, plan.incomingAlphaAt(1_000L), 0.0001f)
        assertEquals(1f, plan.incomingAlphaAt(2_000L), 0.0001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun shortClipIsNotSilentlySlowedToFillTheDissolve() {
        CrossDissolveEngine.createPlan(clip("left", duration = 1_000L), clip("right"), 10_000L, 2_000)
    }
}
