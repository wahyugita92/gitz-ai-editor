package com.gitz.aieditor

/**
 * A renderable caption line built from consecutive timed words.
 * Word timestamps remain absolute source-video milliseconds.
 */
data class CaptionLine(
    val words: List<CaptionWord>,
    val startMs: Long,
    val endMs: Long
) {
    val text: String get() = words.joinToString(" ") { it.text }
}

/**
 * Converts Whisper word timestamps into readable caption lines.
 * Starts a new line at punctuation or the configured word limit.
 * The input is expected to be in chronological order.
 */
fun buildCaptionLines(
    words: List<CaptionWord>,
    wordsPerLine: Int = 6
): List<CaptionLine> {
    require(wordsPerLine in 1..10) { "Words per line must be between 1 and 10" }
    if (words.isEmpty()) return emptyList()

    val sorted = words.sortedWith(compareBy<CaptionWord> { it.startMs }.thenBy { it.endMs })
    val result = mutableListOf<CaptionLine>()
    var current = mutableListOf<CaptionWord>()

    fun flush() {
        if (current.isNotEmpty()) {
            result += CaptionLine(
                words = current.toList(),
                startMs = current.first().startMs,
                endMs = current.last().endMs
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
 * Resolves which words should be shown for each supported animation mode.
 * The returned Boolean list is aligned with CaptionLine.words:
 * true means the word should use the active/highlight color.
 */
fun captionWordVisibility(
    line: CaptionLine,
    positionMs: Long,
    mode: CaptionAnimationMode
): List<Boolean> {
    val active = line.words.indexOfFirst {
        positionMs >= it.startMs && positionMs < it.endMs
    }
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
    return lines.indexOfFirst { positionMs >= it.startMs && positionMs < it.endMs }
}
