package com.gitz.aieditor

/**
 * Stable data contract shared by transcription, caption preview and video rendering.
 * Times are absolute milliseconds on the source-video timeline.
 */
data class CaptionWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val blockId: String = "",
    /** Stable ID of the Main Video clip that owns this caption. Empty only for legacy/unassigned captions. */
    val ownerClipId: String = ""
) {
    init {
        require(text.isNotBlank()) { "Caption word must not be blank" }
        require(startMs >= 0L) { "Caption start time cannot be negative" }
        require(endMs > startMs) { "Caption end must be after start" }
    }
}

enum class CaptionAnimationMode {
    WORD_HIGHLIGHT,
    WORD_REPLACE,
    WORD_ACCUMULATE
}

enum class CaptionFontPreset(val displayName: String) {
    POPPINS_SEMIBOLD("Poppins SemiBold"),
    MONTSERRAT("Montserrat"),
    INTER("Inter"),
    ROBOTO_CONDENSED("Roboto Condensed")
}

data class CaptionStyleConfig(
    val font: CaptionFontPreset = CaptionFontPreset.POPPINS_SEMIBOLD,
    val animation: CaptionAnimationMode = CaptionAnimationMode.WORD_HIGHLIGHT,
    val activeWordColor: Long = 0xFFFFD54F,
    val inactiveWordColor: Long = 0xFFFFFFFF,
    val position: CaptionPosition = CaptionPosition.BOTTOM_CENTER,
    val fontSizeSp: Float = 16f,
    val wordsPerLine: Int = 3,
    // Normalized offsets from the preset anchor; values are fractions of preview size.
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    init {
        require(fontSizeSp in 12f..64f) { "Caption font size must be between 12 and 64sp" }
        require(wordsPerLine in 1..10) { "Words per line must be between 1 and 10" }
        require(offsetX in -0.45f..0.45f && offsetY in -0.45f..0.45f) { "Caption position is outside the preview bounds" }
    }
}

enum class CaptionPosition {
    TOP_CENTER,
    CENTER,
    BOTTOM_CENTER
}

/** Presets use ARGB values so they can be passed directly to Android Color. */
object CaptionColorPresets {
    val colors: Map<String, Long> = linkedMapOf(
        "Kuning" to 0xFFFFD54F,
        "Putih" to 0xFFFFFFFF,
        "Cyan" to 0xFF22D3EE,
        "Hijau" to 0xFF4ADE80,
        "Merah" to 0xFFEF4444,
        "Ungu" to 0xFFA78BFA,
        "Pink" to 0xFFF472B6
    )
}

/**
 * Returns the index of the word currently spoken at a playback position.
 * -1 means no word is active at that moment.
 */
fun activeCaptionWordIndex(words: List<CaptionWord>, positionMs: Long): Int {
    if (positionMs < 0L) return -1
    return words.indexOfFirst { positionMs >= it.startMs && positionMs < it.endMs }
}


/** Assigns one persisted identity to each legacy caption line exactly once. */
fun ensureCaptionBlockIds(words: List<CaptionWord>, wordsPerLine: Int = 6): List<CaptionWord> {
    if (words.isEmpty() || words.all { it.blockId.isNotBlank() }) return words
    val legacyLines = buildCaptionLines(words, wordsPerLine, useStoredBlocks = false)
    val ids = MutableList(words.size) { "" }
    legacyLines.forEach { line ->
        val id = java.util.UUID.randomUUID().toString()
        line.words.forEach { word ->
            val index = words.indices.firstOrNull { ids[it].isEmpty() && words[it] == word }
            if (index != null) ids[index] = id
        }
    }
    return words.mapIndexed { index, word ->
        word.copy(blockId = ids[index].ifBlank { java.util.UUID.randomUUID().toString() })
    }
}
