package com.gitz.aieditor

/**
 * Source and output timing for a true, normal-speed cross dissolve.
 *
 * A transition of D milliseconds uses D milliseconds from the outgoing clip's
 * tail and D milliseconds from the incoming clip's head. Both source ranges
 * are rendered simultaneously for D milliseconds, so the assembled timeline
 * becomes shorter by D milliseconds at this boundary.
 */
data class CrossDissolvePlan(
    val durationMs: Int,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val outgoingSourceStartMs: Long,
    val outgoingSourceEndMs: Long,
    val incomingSourceStartMs: Long,
    val incomingSourceEndMs: Long
) {
    fun outgoingAlphaAt(elapsedMs: Long): Float {
        val progress = (elapsedMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        return 1f - progress
    }

    fun incomingAlphaAt(elapsedMs: Long): Float {
        val progress = (elapsedMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        return progress
    }
}

object CrossDissolveEngine {
    const val DEFAULT_DURATION_MS = 2_000
    const val MAX_DURATION_MS = 6_000

    /**
     * The transition interval begins D milliseconds before the original cut.
     * The outgoing and incoming source segments each span the full D duration.
     */
    fun createPlan(
        left: FootageClip,
        right: FootageClip,
        editPointMs: Long,
        requestedDurationMs: Int
    ): CrossDissolvePlan {
        require(requestedDurationMs > 0) { "Cross Dissolve duration must be positive." }
        val duration = requestedDurationMs.coerceAtMost(MAX_DURATION_MS)
        require(left.durationMs >= duration && right.durationMs >= duration) {
            "Cross Dissolve membutuhkan footage minimal ${duration} ms dari masing-masing klip."
        }
        return CrossDissolvePlan(
            durationMs = duration,
            timelineStartMs = editPointMs - duration,
            timelineEndMs = editPointMs,
            outgoingSourceStartMs = left.trimEndMs - duration,
            outgoingSourceEndMs = left.trimEndMs,
            incomingSourceStartMs = right.trimStartMs,
            incomingSourceEndMs = right.trimStartMs + duration
        )
    }
}
