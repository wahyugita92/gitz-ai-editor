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
    fun exportedTransitionEasingMatchesPreviewAtEverySample() {
        val samples = listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1f)
        samples.forEach { progress ->
            assertEquals(
                smoothTransitionProgress(progress),
                smoothRenderTransitionProgress(progress),
                0f
            )
        }
    }

    @Test
    fun sharedTransitionEasingClampsProgressToZeroAndOne() {
        assertEquals(0f, smoothRenderTransitionProgress(-0.5f), 0f)
        assertEquals(1f, smoothRenderTransitionProgress(1.5f), 0f)
    }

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

        assertEquals(6_000, TransitionEngine.maxCenteredDurationMs(left, right))
        assertEquals(500, TransitionEngine.createCenteredPlan(left, right, 5_000L, 500).durationMs)
    }
    @Test
    fun transitionCanStartAtTheCutAndUseOnlyIncomingFrames() {
        val left = clip("left")
        val right = clip("right", start = 1_000L)
        val plan = TransitionEngine.createPlan(left, right, 5_000L, 800, 0)

        assertEquals(5_000L, plan.timelineStartMs)
        assertEquals(5_800L, plan.timelineEndMs)
        assertEquals(10_000L, plan.leftSourceStartMs)
        assertEquals(10_000L, plan.leftSourceEndMs)
        assertEquals(1_000L, plan.rightSourceStartMs)
        assertEquals(1_800L, plan.rightSourceEndMs)
    }

    @Test
    fun transitionCanEndAtTheCutAndUseOnlyOutgoingFrames() {
        val left = clip("left")
        val right = clip("right")
        val plan = TransitionEngine.createPlan(left, right, 5_000L, 800, -800)

        assertEquals(4_200L, plan.timelineStartMs)
        assertEquals(5_000L, plan.timelineEndMs)
        assertEquals(9_200L, plan.leftSourceStartMs)
        assertEquals(10_000L, plan.leftSourceEndMs)
        assertEquals(0L, plan.rightSourceStartMs)
        assertEquals(0L, plan.rightSourceEndMs)
    }

    @Test
    fun shiftedTransitionUsesTheCorrectOutgoingAndIncomingHandles() {
        val left = clip("left")
        val right = clip("right", start = 500L)
        val plan = TransitionEngine.createPlan(left, right, 5_000L, 1_000, -300)

        assertEquals(4_700L, plan.timelineStartMs)
        assertEquals(5_700L, plan.timelineEndMs)
        assertEquals(9_700L, plan.leftSourceStartMs)
        assertEquals(10_000L, plan.leftSourceEndMs)
        assertEquals(500L, plan.rightSourceStartMs)
        assertEquals(1_200L, plan.rightSourceEndMs)
    }


    @Test
    fun centeredDipSplitsFadeEvenlyAcrossTheCut() {
        val plan = TransitionEdgeFadePlan.create(-500, 1_000, 5_000)
        assertEquals(0, plan.fadeInStartMs)
        assertEquals(500, plan.fadeInDurationMs)
        assertEquals(4_500, plan.fadeOutStartMs)
        assertEquals(500, plan.fadeOutDurationMs)
    }

    @Test
    fun movingLeftHandleChangesOnlyOutgoingFadeLength() {
        val centered = TransitionEdgeFadePlan.create(-500, 1_000, 5_000)
        val shifted = TransitionEdgeFadePlan.create(-800, 1_300, 5_000)
        assertEquals(centered.fadeInStartMs, shifted.fadeInStartMs)
        assertEquals(centered.fadeInDurationMs, shifted.fadeInDurationMs)
        assertEquals(4_200, shifted.fadeOutStartMs)
        assertEquals(centered.fadeOutDurationMs + 300, shifted.fadeOutDurationMs)
    }

    @Test
    fun movingRightHandleChangesOnlyIncomingFadeLength() {
        val centered = TransitionEdgeFadePlan.create(-500, 1_000, 5_000)
        val shifted = TransitionEdgeFadePlan.create(-500, 1_300, 5_000)
        assertEquals(centered.fadeInDurationMs + 300, shifted.fadeInDurationMs)
        assertEquals(centered.fadeOutDurationMs, shifted.fadeOutDurationMs)
        assertEquals(centered.fadeOutStartMs, shifted.fadeOutStartMs)
    }

    @Test
    fun transitionEntirelyAfterCutUsesOnlyIncomingFade() {
        val plan = TransitionEdgeFadePlan.create(0, 800, 5_000)
        assertEquals(0, plan.fadeOutDurationMs)
        assertEquals(0, plan.fadeInStartMs)
        assertEquals(800, plan.fadeInDurationMs)
    }

    @Test
    fun transitionEntirelyBeforeCutUsesOnlyOutgoingFade() {
        val plan = TransitionEdgeFadePlan.create(-800, 800, 5_000)
        assertEquals(800, plan.fadeOutDurationMs)
        assertEquals(4_200, plan.fadeOutStartMs)
        assertEquals(0, plan.fadeInDurationMs)
    }
}
