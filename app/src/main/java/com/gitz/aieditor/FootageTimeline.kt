package com.gitz.aieditor

/**
 * Immutable edit-timeline model. Each clip keeps its own source URI and trim range,
 * so reordering clips never changes the identity of its source audio/caption timing.
 */
data class FootageClip(
    val id: String,
    val sourceUri: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val label: String = "Footage",
    val colorIndex: Int = 0
) {
    init {
        require(id.isNotBlank()) { "Clip id cannot be blank." }
        require(sourceUri.isNotBlank()) { "Clip source cannot be blank." }
        require(sourceDurationMs > 0L) { "Source duration must be positive." }
        require(trimStartMs >= 0L) { "Trim start cannot be negative." }
        require(trimEndMs <= sourceDurationMs) { "Trim end exceeds source duration." }
        require(trimEndMs > trimStartMs) { "Clip must retain a positive duration." }
    }

    val durationMs: Long get() = trimEndMs - trimStartMs
}

/** Ordered list of source clips used by the future multi-footage editor. */
data class FootageTimeline(val clips: List<FootageClip> = emptyList()) {
    init {
        require(clips.map { it.id }.distinct().size == clips.size) {
            "Every timeline clip must have a unique id."
        }
    }

    val totalDurationMs: Long get() = clips.sumOf { it.durationMs }

    fun add(clip: FootageClip, index: Int = clips.size): FootageTimeline {
        require(clips.none { it.id == clip.id }) { "Clip already exists in timeline." }
        require(index in 0..clips.size) { "Insert position is outside the timeline." }
        return copy(clips = clips.toMutableList().apply { add(index, clip) })
    }

    /** Split one clip at a source-time position while retaining the original media. */
    fun split(
        clipId: String,
        sourceSplitMs: Long,
        leftId: String,
        rightId: String
    ): FootageTimeline {
        val index = clips.indexOfFirst { it.id == clipId }
        require(index >= 0) { "Clip was not found." }
        require(leftId.isNotBlank() && rightId.isNotBlank() && leftId != rightId)
        require(clips.none { it.id == leftId || it.id == rightId }) { "New clip id already exists." }
        val original = clips[index]
        require(sourceSplitMs > original.trimStartMs && sourceSplitMs < original.trimEndMs) {
            "Split position must be inside the selected clip."
        }
        val left = original.copy(id = leftId, trimEndMs = sourceSplitMs)
        val right = original.copy(id = rightId, trimStartMs = sourceSplitMs)
        return copy(clips = clips.toMutableList().apply {
            removeAt(index)
            add(index, left)
            add(index + 1, right)
        })
    }

    /** Insert a second timeline instance of the selected source clip immediately after it. */
    fun duplicate(clipId: String, newId: String): FootageTimeline {
        val index = clips.indexOfFirst { it.id == clipId }
        require(index >= 0) { "Clip was not found." }
        require(newId.isNotBlank() && clips.none { it.id == newId }) { "New clip id already exists." }
        val duplicate = clips[index].copy(id = newId)
        return copy(clips = clips.toMutableList().apply { add(index + 1, duplicate) })
    }

    fun remove(clipId: String): FootageTimeline =
        copy(clips = clips.filterNot { it.id == clipId })

    /** Move a clip to its new index; all other clip identities and trim ranges stay intact. */
    fun move(clipId: String, toIndex: Int): FootageTimeline {
        val fromIndex = clips.indexOfFirst { it.id == clipId }
        require(fromIndex >= 0) { "Clip was not found." }
        require(toIndex in clips.indices) { "Destination is outside the timeline." }
        if (fromIndex == toIndex) return this
        val reordered = clips.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)
        return copy(clips = reordered)
    }

    /** Replace the media source while preserving the clip's timeline identity and position. */
    fun replaceSource(
        clipId: String,
        sourceUri: String,
        sourceDurationMs: Long,
        label: String = "Footage"
    ): FootageTimeline {
        require(sourceUri.isNotBlank()) { "Replacement source cannot be blank." }
        require(sourceDurationMs > 0L) { "Replacement duration must be positive." }
        val index = clips.indexOfFirst { it.id == clipId }
        require(index >= 0) { "Clip was not found." }
        val old = clips[index]
        val start = old.trimStartMs.coerceAtMost(sourceDurationMs - 1L)
        val end = old.trimEndMs.coerceIn(start + 1L, sourceDurationMs)
        val updated = old.copy(
            sourceUri = sourceUri,
            sourceDurationMs = sourceDurationMs,
            trimStartMs = start,
            trimEndMs = end,
            label = label
        )
        return copy(clips = clips.toMutableList().apply { set(index, updated) })
    }

    fun trim(clipId: String, startMs: Long, endMs: Long): FootageTimeline {
        val index = clips.indexOfFirst { it.id == clipId }
        require(index >= 0) { "Clip was not found." }
        val old = clips[index]
        val updated = old.copy(
            trimStartMs = startMs.coerceIn(0L, old.sourceDurationMs - 1L),
            trimEndMs = endMs.coerceIn(1L, old.sourceDurationMs)
        )
        require(updated.trimEndMs > updated.trimStartMs) {
            "Trim range must retain at least one millisecond."
        }
        return copy(clips = clips.toMutableList().apply { set(index, updated) })
    }
}

/** Transition selected for the boundary between two adjacent footage clips. */
data class ClipTransitionConfig(
    val style: String = "Cut",
    val durationMs: Int = 0,
    /** Transition start relative to the cut: negative starts on the outgoing clip. */
    val startOffsetMs: Int = -(durationMs / 2)
)
