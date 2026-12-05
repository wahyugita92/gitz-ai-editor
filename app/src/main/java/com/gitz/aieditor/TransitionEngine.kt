package com.gitz.aieditor

/**
 * Shared timing math for Premiere-style centered transitions.
 *
 * A centered transition of D milliseconds spans D/2 before the edit point and
 * D/2 after it. The source ranges deliberately include handles outside each
 * clip's visible trim range; source media itself is never modified.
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
        val leftHandleMs = (left.sourceDurationMs - left.trimEndMs).coerceAtLeast(0L)
        val rightHandleMs = right.trimStartMs.coerceAtLeast(0L)
        val available = minOf(
            leftHandleMs * 2L,
            rightHandleMs * 2L,
            left.durationMs,
            right.durationMs,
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
        require(duration > 0) {
            "Not enough source handles for a centered transition. Trim the end of the left clip and the start of the right clip to create handles."
        }
        val before = duration / 2L
        val after = duration - before
        return CenteredTransitionPlan(
            durationMs = duration,
            timelineStartMs = editPointMs - before,
            timelineEndMs = editPointMs + after,
            leftSourceStartMs = left.trimEndMs - before,
            leftSourceEndMs = left.trimEndMs + after,
            rightSourceStartMs = right.trimStartMs - before,
            rightSourceEndMs = right.trimStartMs + after
        )
    }
}
