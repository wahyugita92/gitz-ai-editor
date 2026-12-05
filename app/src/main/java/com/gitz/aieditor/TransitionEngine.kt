package com.gitz.aieditor

/**
 * Shared timing math for transitions placed directly on a cut.
 *
 * The outgoing transition uses the visible tail of the left clip and the
 * incoming transition uses the visible head of the right clip. The original
 * source files and trim values remain non-destructive.
 */
data class CenteredTransitionPlan(
    val durationMs: Int,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val leftSourceStartMs: Long,
    val leftSourceEndMs: Long,
    val rightSourceStartMs: Long,
    val rightSourceEndMs: Long
)

object TransitionEngine {
    const val MAX_TRANSITION_DURATION_MS = 2_000

    fun maxCenteredDurationMs(left: FootageClip, right: FootageClip): Int {
        val available = minOf(
            left.durationMs * 2L,
            right.durationMs * 2L,
            MAX_TRANSITION_DURATION_MS.toLong()
        )
        return available.coerceAtLeast(0L).toInt()
    }

    fun createCenteredPlan(
        left: FootageClip,
        right: FootageClip,
        editPointMs: Long,
        requestedDurationMs: Int
    ): CenteredTransitionPlan {
        require(requestedDurationMs > 0) { "Transition duration must be positive." }
        val duration = requestedDurationMs.coerceAtMost(maxCenteredDurationMs(left, right))
        require(duration > 0) { "Both clips must contain visible frames for a transition." }
        val before = duration / 2L
        val after = duration - before
        return CenteredTransitionPlan(
            durationMs = duration,
            timelineStartMs = editPointMs - before,
            timelineEndMs = editPointMs + after,
            leftSourceStartMs = left.trimEndMs - before,
            leftSourceEndMs = left.trimEndMs,
            rightSourceStartMs = right.trimStartMs,
            rightSourceEndMs = right.trimStartMs + after
        )
    }
}
