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


/**
 * One clip's position and opacity envelope in the composed output timeline.
 * All times are milliseconds on the final, overlapped timeline.
 */
data class CrossDissolveVideoLayer(
    val startMs: Long,
    val durationMs: Long,
    val fadeInMs: Long,
    val fadeOutMs: Long
) {
    fun alphaAt(presentationTimeMs: Long): Float {
        val endMs = startMs + durationMs
        if (presentationTimeMs < startMs || presentationTimeMs >= endMs) return 0f

        // Keep the outgoing/base layer fully opaque. Only the incoming
        // layer fades in above it; fading both layers would attenuate the
        // composite twice and create a brightness dip in the middle.
        if (fadeInMs > 0L && presentationTimeMs < startMs + fadeInMs) {
            val linear = ((presentationTimeMs - startMs).toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
            // Smoothstep eases the opacity at both ends without changing duration.
            return linear * linear * (3f - 2f * linear)
        }
        return 1f
    }
}

data class CrossDissolveTimelinePlan(
    val videoLayers: List<CrossDissolveVideoLayer>,
    val outputDurationMs: Long
)

object CrossDissolveEngine {
    const val DEFAULT_DURATION_MS = 2_000
    const val MAX_DURATION_MS = 6_000

    /**
     * Builds output-time layer positions for a multi-clip composition.
     * Only Cross Dissolve boundaries shorten the timeline; other transition
     * styles retain their existing timing and rendering path.
     */
    fun createTimelinePlan(
        footage: List<FootageClip>,
        transitionConfigs: Map<String, ClipTransitionConfig>
    ): CrossDissolveTimelinePlan {
        require(footage.isNotEmpty()) { "Tambahkan minimal satu footage." }
        val layers = ArrayList<CrossDissolveVideoLayer>(footage.size)
        var outputStartMs = 0L

        footage.forEachIndexed { index, clip ->
            val incoming = if (index > 0) {
                transitionConfigs["${footage[index - 1].id}|${clip.id}"]
                    ?.takeIf { it.style == "Cross Dissolve" && it.durationMs > 0 }
                    ?.durationMs?.toLong() ?: 0L
            } else 0L
            val outgoing = if (index < footage.lastIndex) {
                transitionConfigs["${clip.id}|${footage[index + 1].id}"]
                    ?.takeIf { it.style == "Cross Dissolve" && it.durationMs > 0 }
                    ?.durationMs?.toLong() ?: 0L
            } else 0L

            require(incoming <= MAX_DURATION_MS && outgoing <= MAX_DURATION_MS) {
                "Durasi Cross Dissolve melebihi batas maksimum."
            }
            require(incoming <= clip.durationMs && outgoing <= clip.durationMs) {
                "Footage terlalu pendek untuk Cross Dissolve."
            }
            require(incoming + outgoing <= clip.durationMs) {
                "Dua Cross Dissolve pada footage yang sama saling bertabrakan."
            }

            layers.add(
                CrossDissolveVideoLayer(
                    startMs = outputStartMs,
                    durationMs = clip.durationMs,
                    fadeInMs = incoming,
                    fadeOutMs = outgoing
                )
            )
            outputStartMs += clip.durationMs - outgoing
        }

        return CrossDissolveTimelinePlan(
            videoLayers = layers,
            outputDurationMs = outputStartMs
        )
    }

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
