package com.gitz.aieditor

/**
 * One Whisper text token and its native token timestamps.
 * Whisper exposes these timestamps in centiseconds (10 ms units).
 */
data class TimedTranscriptToken(
    val text: String,
    val startCentiseconds: Long,
    val endCentiseconds: Long
)

/**
 * Joins Whisper subword tokens into display words for word-by-word captions.
 *
 * Whisper commonly prefixes a new word token with whitespace. Subword pieces
 * without a leading space are appended to the current word, and punctuation
 * tokens are kept attached. The output timeline is milliseconds.
 */
fun assembleCaptionWords(tokens: List<TimedTranscriptToken>): List<CaptionWord> {
    if (tokens.isEmpty()) return emptyList()

    val ordered = tokens
        .filter { it.text.isNotBlank() && it.startCentiseconds >= 0L && it.endCentiseconds > it.startCentiseconds }
        .sortedWith(compareBy<TimedTranscriptToken> { it.startCentiseconds }.thenBy { it.endCentiseconds })

    val result = mutableListOf<CaptionWord>()
    var currentText = StringBuilder()
    var currentStart = Long.MAX_VALUE
    var currentEnd = 0L

    fun flush() {
        val word = currentText.toString().trim()
        if (word.isNotEmpty() && currentStart != Long.MAX_VALUE && currentEnd > currentStart) {
            result += CaptionWord(word, currentStart * 10L, currentEnd * 10L)
        }
        currentText = StringBuilder()
        currentStart = Long.MAX_VALUE
        currentEnd = 0L
    }

    for (token in ordered) {
        val startsNewWord = token.text.firstOrNull()?.isWhitespace() == true
        if (startsNewWord && currentText.isNotEmpty()) flush()

        val piece = token.text.trim()
        if (piece.isEmpty()) continue
        currentText.append(piece)
        currentStart = minOf(currentStart, token.startCentiseconds)
        currentEnd = maxOf(currentEnd, token.endCentiseconds)
    }
    flush()
    return result
}
