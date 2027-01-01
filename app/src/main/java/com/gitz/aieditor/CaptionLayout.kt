package com.gitz.aieditor

/**
 * A renderable caption line built from consecutive timed words.
 * Word timestamps remain absolute source-video milliseconds.
 */
data class CaptionLine(
    val words: List<CaptionWord>,
    val startMs: Long,
    val endMs: Long,
    val id: String = words.firstOrNull()?.blockId.orEmpty()
) {
    val text: String get() = words.joinToString(" ") { it.text }
}

/** Finds a caption's current position using its permanent block ID. */
fun captionBlockIndex(lines: List<CaptionLine>, blockId: String): Int =
    lines.indexOfFirst { it.id == blockId }

/** Returns the adjacent block ID from the current ordering, or null at either boundary. */
fun adjacentCaptionBlockId(
    lines: List<CaptionLine>,
    currentBlockId: String,
    offset: Int
): String? {
    require(offset == -1 || offset == 1) { "Caption navigation offset must be -1 or 1" }
    val currentIndex = captionBlockIndex(lines, currentBlockId)
    if (currentIndex < 0) return null
    return lines.getOrNull(currentIndex + offset)?.id
}

/**
 * Builds one editing/navigation unit per permanent block ID.
 * Unlike render lines, a block remains a single unit even when its word
 * timestamps overlap words belonging to another block.
 */
fun buildCaptionBlocksById(words: List<CaptionWord>): List<CaptionLine> {
    if (words.isEmpty()) return emptyList()
    val identified = words.filter { it.blockId.isNotBlank() }
    val groups = identified.groupBy { it.blockId }
    return groups.map { (id, blockWords) ->
        val orderedWords = blockWords.sortedWith(compareBy<CaptionWord> { it.startMs }.thenBy { it.endMs })
        CaptionLine(
            words = orderedWords,
            startMs = orderedWords.minOf { it.startMs },
            endMs = orderedWords.maxOf { it.endMs },
            id = id
        )
    }.sortedWith(compareBy<CaptionLine> { it.startMs }.thenBy { it.endMs })
}

/** Replaces every word carrying [blockId], without touching neighboring block IDs. */
fun replaceCaptionBlockText(
    words: List<CaptionWord>,
    blockId: String,
    replacementText: String
): List<CaptionWord> {
    require(blockId.isNotBlank()) { "Caption block ID is required" }
    val block = buildCaptionBlocksById(words).firstOrNull { it.id == blockId }
        ?: throw IllegalArgumentException("Caption block ID was not found")
    val tokens = replacementText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    require(tokens.isNotEmpty()) { "Caption text cannot be empty; keep the block identity intact" }
    val replacement = if (tokens.size == block.words.size) {
        tokens.mapIndexed { index, token ->
            CaptionWord(token, block.words[index].startMs, block.words[index].endMs, blockId, block.words[index].ownerClipId)
        }
    } else {
        val duration = block.endMs - block.startMs
        require(duration >= tokens.size.toLong()) { "Too many words for this caption timing interval" }
        tokens.mapIndexed { index, token ->
            val start = block.startMs + duration * index / tokens.size
            val end = block.startMs + duration * (index + 1) / tokens.size
            CaptionWord(token, start, end, blockId, block.words.first().ownerClipId)
        }
    }

    val firstSourceIndex = words.indexOfFirst { it.blockId == blockId }
    require(firstSourceIndex >= 0) { "Caption block words are not present in the source list" }
    return words.toMutableList().apply {
        removeAll { it.blockId == blockId }
        addAll(firstSourceIndex.coerceAtMost(size), replacement)
    }
}

/**
 * Converts Whisper word timestamps into readable caption lines.
 * Starts a new line at punctuation or the configured word limit.
 * The input is expected to be in chronological order.
 */
fun buildCaptionLines(
    words: List<CaptionWord>,
    wordsPerLine: Int = 6,
    useStoredBlocks: Boolean = true
): List<CaptionLine> {
    require(wordsPerLine in 1..10) { "Words per line must be between 1 and 10" }
    if (words.isEmpty()) return emptyList()

    val ordered = words.sortedWith(compareBy<CaptionWord> { it.startMs }.thenBy { it.endMs })
    if (useStoredBlocks && ordered.all { it.blockId.isNotBlank() }) {
        val result = mutableListOf<CaptionLine>()
        var current = mutableListOf<CaptionWord>()
        var currentId = ""
        fun flushStored() {
            if (current.isNotEmpty()) {
                result += CaptionLine(current.toList(), current.first().startMs, current.last().endMs, currentId)
                current = mutableListOf()
            }
        }
        ordered.forEach { word ->
            if (current.isNotEmpty() && word.blockId != currentId) flushStored()
            if (current.isEmpty()) currentId = word.blockId
            current += word
        }
        flushStored()
        return result
    }
    // Whisper can return overlapping word intervals. Trim each word at the
    // next word's start so only one timed word can be active at a time.
    // If two words share a start time, keep the later-ending recognition.
    val sorted = ordered.mapIndexedNotNull { index, word ->
        val next = ordered.getOrNull(index + 1)
        val safeEnd = if (next != null && next.startMs > word.startMs) {
            minOf(word.endMs, next.startMs)
        } else if (next != null && next.startMs == word.startMs) {
            word.startMs
        } else {
            word.endMs
        }
        if (safeEnd > word.startMs) word.copy(endMs = safeEnd) else null
    }
    if (sorted.isEmpty()) return emptyList()
    val result = mutableListOf<CaptionLine>()
    var current = mutableListOf<CaptionWord>()

    fun flush() {
        if (current.isNotEmpty()) {
            result += CaptionLine(
                words = current.toList(),
                startMs = current.first().startMs,
                endMs = current.last().endMs,
                id = current.first().blockId
            )
            current = mutableListOf()
        }
    }

    for (word in sorted) {
        if (current.isNotEmpty() && current.size >= wordsPerLine) flush()
        current += word
        val trimmed = word.text.trimEnd()
        val endsSentence = trimmed.endsWith(".") ||
            trimmed.endsWith("?") ||
            trimmed.endsWith("!") ||
            trimmed.endsWith(",") ||
            trimmed.endsWith(";") ||
            trimmed.endsWith(":")
        if (endsSentence) flush()
    }
    flush()
    return result
}

/**
 * Resolves the active/emphasized word state for each animation mode.
 * The returned Boolean list is aligned with CaptionLine.words:
 * - WORD_HIGHLIGHT: only the active word is highlighted; all words remain visible.
 * - WORD_REPLACE: only the active word is rendered by the caller.
 * - WORD_ACCUMULATE: words up to and including the active word are emphasized.
 */
fun activeCaptionWordIndex(line: CaptionLine, positionMs: Long): Int {
    // Whisper timestamps can overlap slightly. Prefer the word that started
    // most recently so WORD_REPLACE never keeps an older word on screen.
    return line.words.indices
        .filter { index ->
            val word = line.words[index]
            positionMs >= word.startMs && positionMs < word.endMs
        }
        .maxByOrNull { line.words[it].startMs } ?: -1
}

fun captionWordEmphasis(
    line: CaptionLine,
    positionMs: Long,
    mode: CaptionAnimationMode
): List<Boolean> {
    val active = activeCaptionWordIndex(line, positionMs)
    return line.words.mapIndexed { index, word ->
        when (mode) {
            CaptionAnimationMode.WORD_HIGHLIGHT -> index == active
            CaptionAnimationMode.WORD_REPLACE -> index == active
            CaptionAnimationMode.WORD_ACCUMULATE ->
                active >= 0 && index <= active
        }
    }
}

/** Finds the caption line visible at the requested source-video position. */
fun activeCaptionLineIndex(lines: List<CaptionLine>, positionMs: Long): Int {
    if (positionMs < 0L) return -1
    // Adjacent Whisper lines can overlap by a few milliseconds. Select the
    // newest line that has actually started, not the older line first in the list.
    return lines.indices
        .filter { index ->
            val line = lines[index]
            positionMs >= line.startMs && positionMs < line.endMs
        }
        .maxByOrNull { lines[it].startMs } ?: -1
}

/**
 * Converts source-video caption timestamps to the local timeline of a retained clip.
 * Words outside [clipStartMs, clipEndMs) are dropped and crossing words are clipped.
 */
fun mapCaptionWordsToClip(
    words: List<CaptionWord>,
    clipStartMs: Long,
    clipEndMs: Long
): List<CaptionWord> {
    require(clipStartMs >= 0L && clipEndMs > clipStartMs) {
        "Clip range must be a positive, non-empty interval"
    }
    return words.mapNotNull { word ->
        if (word.endMs <= clipStartMs || word.startMs >= clipEndMs) {
            null
        } else {
            val localStart = (word.startMs - clipStartMs).coerceAtLeast(0L)
            val localEnd = (word.endMs - clipStartMs).coerceAtMost(clipEndMs - clipStartMs)
            if (localEnd > localStart) word.copy(startMs = localStart, endMs = localEnd) else null
        }
    }
}

/**
 * Replaces the text of one caption line while preserving its timing.
 * If the number of words changes, the original line interval is divided evenly.
 * An empty replacement removes the selected line.
 */
fun replaceCaptionLineText(
    words: List<CaptionWord>,
    lineIndex: Int,
    replacementText: String,
    wordsPerLine: Int = 6
): List<CaptionWord> {
    val lines = buildCaptionLines(words, wordsPerLine)
    require(lineIndex in lines.indices) { "Caption line index is out of range" }
    val line = lines[lineIndex]
    val tokens = replacementText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    require(tokens.isNotEmpty()) { "Caption text cannot be empty; keep the block identity intact" }
    val replacement = when {
        tokens.size == line.words.size -> tokens.mapIndexed { index, token ->
            CaptionWord(token, line.words[index].startMs, line.words[index].endMs, line.id, line.words[index].ownerClipId)
        }
        else -> {
            val duration = line.endMs - line.startMs
            require(duration >= tokens.size.toLong()) { "Too many words for this caption timing interval" }
            tokens.mapIndexed { index, token ->
                val start = line.startMs + duration * index / tokens.size
                val end = line.startMs + duration * (index + 1) / tokens.size
                CaptionWord(token, start, end, line.id, line.words.first().ownerClipId)
            }
        }
    }

    val firstIndex = words.indexOf(line.words.first())
    val lastIndex = words.indexOf(line.words.last())
    require(firstIndex >= 0 && lastIndex >= firstIndex) { "Caption words are not present in the source list" }
    return words.toMutableList().apply {
        subList(firstIndex, lastIndex + 1).clear()
        addAll(firstIndex, replacement)
    }
}


/**
 * Keeps captions attached to their source Main Video clips when the timeline order or
 * membership changes. Caption timestamps remain timeline-absolute for preview/render,
 * while ownerClipId provides stable identity. Legacy captions are associated by their
 * old timeline interval before their new position is calculated.
 */
fun rebaseCaptionWordsForTimeline(
    words: List<CaptionWord>,
    oldClips: List<FootageClip>,
    newClips: List<FootageClip>
): List<CaptionWord> {
    fun starts(clips: List<FootageClip>): Map<String, Long> {
        var cursor = 0L
        val result = LinkedHashMap<String, Long>()
        clips.forEach { clip ->
            result[clip.id] = cursor
            cursor += clip.durationMs
        }
        return result
    }

    val oldStarts = starts(oldClips)
    val newStarts = starts(newClips)
    val oldById = oldClips.associateBy { it.id }

    return words.mapNotNull { word ->
        val ownerId = word.ownerClipId.ifBlank {
            oldClips.firstOrNull { clip ->
                val start = oldStarts[clip.id] ?: return@firstOrNull false
                word.startMs >= start && word.startMs < start + clip.durationMs
            }?.id.orEmpty()
        }
        if (ownerId.isBlank()) return@mapNotNull word
        val oldStart = oldStarts[ownerId] ?: return@mapNotNull word
        val newStart = newStarts[ownerId] ?: return@mapNotNull null
        val oldOwner = oldById[ownerId] ?: return@mapNotNull word
        val newOwner = newClips.firstOrNull { it.id == ownerId } ?: return@mapNotNull null
        // Convert the old timeline timestamp back to source time, then map it through
        // the new trim range. This also keeps captions correct when a clip is trimmed.
        val sourceStart = oldOwner.trimStartMs + (word.startMs - oldStart)
        val sourceEnd = oldOwner.trimStartMs + (word.endMs - oldStart)
        val localStart = (sourceStart - newOwner.trimStartMs).coerceAtLeast(0L)
        val localEnd = (sourceEnd - newOwner.trimStartMs).coerceAtMost(newOwner.durationMs)
        if (localEnd <= localStart || sourceEnd <= newOwner.trimStartMs ||
            sourceStart >= newOwner.trimEndMs) null
        else word.copy(
            startMs = newStart + localStart,
            endMs = newStart + localEnd,
            ownerClipId = ownerId
        )
    }.sortedBy { it.startMs }
}
