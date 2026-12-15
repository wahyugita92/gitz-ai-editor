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

    @Test
    fun timelinePlanShortensOutputOnlyByCrossDissolveOverlaps() {
        val clips = listOf(clip("a"), clip("b"), clip("c"))
        val transitions = mapOf(
            "a|b" to ClipTransitionConfig("Cross Dissolve", 2_000),
            "b|c" to ClipTransitionConfig("Cut", 0)
        )

        val plan = CrossDissolveEngine.createTimelinePlan(clips, transitions)

        assertEquals(28_000L, plan.outputDurationMs)
        assertEquals(0L, plan.videoLayers[0].startMs)
        assertEquals(8_000L, plan.videoLayers[1].startMs)
        assertEquals(18_000L, plan.videoLayers[2].startMs)
        assertEquals(2_000L, plan.videoLayers[0].fadeOutMs)
        assertEquals(2_000L, plan.videoLayers[1].fadeInMs)
        assertEquals(0L, plan.videoLayers[1].fadeOutMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun timelinePlanRejectsOverlappingTransitionsThatConsumeMiddleClip() {
        val clips = listOf(clip("a", duration = 3_000L), clip("b", duration = 3_000L), clip("c", duration = 3_000L))
        val transitions = mapOf(
            "a|b" to ClipTransitionConfig("Cross Dissolve", 2_000),
            "b|c" to ClipTransitionConfig("Cross Dissolve", 2_000)
        )
        CrossDissolveEngine.createTimelinePlan(clips, transitions)
    }

    @Test
    fun incomingLayerUsesSmoothstepAndOutgoingLayerStaysOpaqueUnderIt() {
        val incoming = CrossDissolveVideoLayer(
            startMs = 2_000L,
            durationMs = 10_000L,
            fadeInMs = 2_000L,
            fadeOutMs = 0L
        )
        val outgoing = CrossDissolveVideoLayer(
            startMs = 0L,
            durationMs = 10_000L,
            fadeInMs = 0L,
            fadeOutMs = 2_000L
        )

        assertEquals(0f, incoming.alphaAt(1_999L), 0.0001f)
        assertEquals(0f, incoming.alphaAt(2_000L), 0.0001f)
        assertEquals(0.5f, incoming.alphaAt(3_000L), 0.0001f)
        assertEquals(1f, incoming.alphaAt(4_000L), 0.0001f)
        assertEquals(1f, outgoing.alphaAt(8_000L), 0.0001f)
        assertEquals(1f, outgoing.alphaAt(9_000L), 0.0001f)
        assertEquals(1f, outgoing.alphaAt(9_999L), 0.0001f)
        assertEquals(0f, outgoing.alphaAt(10_000L), 0.0001f)
    }

}
