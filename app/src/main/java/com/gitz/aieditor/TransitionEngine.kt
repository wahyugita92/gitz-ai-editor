package com.gitz.aieditor

/**
 * Timing for a transition interval relative to the edit point.
 * The outgoing side consumes the visible tail of the left clip; the incoming
 * side consumes the visible head of the right clip. Clips remain butted together.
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
    const val MAX_TRANSITION_DURATION_MS = 6_000
    const val MIN_TRANSITION_DURATION_MS = 100

    fun maxCenteredDurationMs(left: FootageClip, right: FootageClip): Int {
        val available = minOf(
            left.durationMs * 2L,
            right.durationMs * 2L,
            MAX_TRANSITION_DURATION_MS.toLong()
        )
        return available.coerceAtLeast(0L).toInt()
    }

    /** Default Premiere alignment: Center at Cut. */
    fun createCenteredPlan(
        left: FootageClip,
        right: FootageClip,
        editPointMs: Long,
        requestedDurationMs: Int
    ): CenteredTransitionPlan = createPlan(
        left, right, editPointMs, requestedDurationMs, -(requestedDurationMs / 2)
    )

    /**
     * Create a plan for a transition whose start can be shifted relative to the cut.
     * startOffsetMs = -duration/2 centers it; 0 aligns its start to the cut;
     * -duration aligns its end to the cut.
     */
    fun createPlan(
        left: FootageClip,
        right: FootageClip,
        editPointMs: Long,
        requestedDurationMs: Int,
        startOffsetMs: Int
    ): CenteredTransitionPlan {
        require(requestedDurationMs > 0) { "Transition duration must be positive." }
        val maxDuration = maxCenteredDurationMs(left, right)
        require(maxDuration > 0) { "Both clips must contain visible frames for a transition." }
        val duration = requestedDurationMs.coerceAtMost(maxDuration)
        val leftLimit = -left.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val rightLimit = right.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val start = startOffsetMs.coerceIn(leftLimit, rightLimit - duration)
        val end = start + duration
        val outgoingMs = (minOf(end, 0) - start).coerceAtLeast(0)
        val incomingMs = (end - maxOf(start, 0)).coerceAtLeast(0)
        return CenteredTransitionPlan(
            durationMs = duration,
            timelineStartMs = editPointMs + start,
            timelineEndMs = editPointMs + end,
            leftSourceStartMs = left.trimEndMs - outgoingMs,
            leftSourceEndMs = left.trimEndMs,
            rightSourceStartMs = right.trimStartMs,
            rightSourceEndMs = right.trimStartMs + incomingMs
        )
    }
}

/**
 * Per-clip overlay timing for a transition interval positioned around a cut.
 * The left and right sides are calculated independently so moving one handle
 * never changes the other side's duration.
 */
data class TransitionEdgeFadePlan(
    val fadeInStartMs: Int,
    val fadeInDurationMs: Int,
    val fadeOutStartMs: Int,
    val fadeOutDurationMs: Int
) {
    companion object {
        fun create(startOffsetMs: Int, durationMs: Int, clipDurationMs: Int): TransitionEdgeFadePlan {
            val duration = durationMs.coerceAtLeast(0)
            val clipDuration = clipDurationMs.coerceAtLeast(0)
            val end = startOffsetMs.toLong() + duration.toLong()
            val incomingStart = maxOf(startOffsetMs.toLong(), 0L)
            val incomingDuration = (end - incomingStart).coerceAtLeast(0L)
                .coerceAtMost(clipDuration.toLong()).toInt()
            val outgoingDuration = (minOf(end, 0L) - startOffsetMs.toLong())
                .coerceAtLeast(0L).coerceAtMost(clipDuration.toLong()).toInt()
            return TransitionEdgeFadePlan(
                fadeInStartMs = incomingStart.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                fadeInDurationMs = incomingDuration,
                fadeOutStartMs = clipDuration - outgoingDuration,
                fadeOutDurationMs = outgoingDuration
            )
        }
    }
}

/** Cubic smoothstep easing shared by transition preview and export. */
internal fun smoothTransitionProgress(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Quintic easing for exported transition overlays; leaves preview timing untouched. */
internal fun smoothRenderTransitionProgress(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}
