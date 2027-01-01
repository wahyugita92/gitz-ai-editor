package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptionTimingTest {
    @Test
    fun activeWordUsesStartInclusiveAndEndExclusiveBounds() {
        val words = listOf(
            CaptionWord("Halo", 100L, 300L),
            CaptionWord("dunia!", 300L, 550L)
        )

        assertEquals(0, activeCaptionWordIndex(words, 100L))
        assertEquals(0, activeCaptionWordIndex(words, 299L))
        assertEquals(1, activeCaptionWordIndex(words, 300L))
        assertEquals(-1, activeCaptionWordIndex(words, 550L))
        assertEquals(-1, activeCaptionWordIndex(words, -1L))
    }

    @Test
    fun captionLinesSplitAtPunctuationAndWordLimit() {
        val words = listOf(
            CaptionWord("Halo,", 0L, 100L),
            CaptionWord("semua.", 110L, 220L),
            CaptionWord("Apa", 300L, 380L),
            CaptionWord("kabar", 390L, 470L),
            CaptionWord("hari", 480L, 540L),
            CaptionWord("ini?", 550L, 640L)
        )

        val lines = buildCaptionLines(words, wordsPerLine = 3)

        assertEquals(listOf("Halo,", "semua."), lines.take(2).map { it.text })
        assertEquals("Apa kabar hari", lines[2].text)
        assertEquals("ini?", lines[3].text)
    }

    @Test
    fun highlightModeKeepsAllWordsVisibleAndHighlightsOnlyActiveWord() {
        val line = CaptionLine(
            words = listOf(
                CaptionWord("Satu", 0L, 100L),
                CaptionWord("dua", 100L, 200L),
                CaptionWord("tiga", 200L, 300L)
            ),
            startMs = 0L,
            endMs = 300L
        )

        assertEquals(
            listOf(false, true, false),
            captionWordEmphasis(line, 150L, CaptionAnimationMode.WORD_HIGHLIGHT)
        )
    }

    @Test
    fun accumulateModeEmphasizesWordsUpToCurrentWord() {
        val line = CaptionLine(
            words = listOf(
                CaptionWord("Satu", 0L, 100L),
                CaptionWord("dua", 100L, 200L),
                CaptionWord("tiga", 200L, 300L)
            ),
            startMs = 0L,
            endMs = 300L
        )

        assertEquals(
            listOf(true, true, false),
            captionWordEmphasis(line, 150L, CaptionAnimationMode.WORD_ACCUMULATE)
        )
    }
    @Test
    fun whisperSubwordTokensBecomeWordsWithMillisecondTimestamps() {
        val tokens = listOf(
            TimedTranscriptToken(" Hel", 10L, 18L),
            TimedTranscriptToken("lo", 18L, 24L),
            TimedTranscriptToken(" dunia", 25L, 39L),
            TimedTranscriptToken("!", 39L, 41L)
        )

        assertEquals(
            listOf(
                CaptionWord("Hello", 100L, 240L),
                CaptionWord("dunia!", 250L, 410L)
            ),
            assembleCaptionWords(tokens)
        )
    }

    @Test
    fun invalidWhisperTokensAreIgnored() {
        val tokens = listOf(
            TimedTranscriptToken(" ", 0L, 10L),
            TimedTranscriptToken(" halo", -1L, 10L),
            TimedTranscriptToken(" dunia", 20L, 20L),
            TimedTranscriptToken(" aman", 30L, 45L)
        )

        assertEquals(listOf(CaptionWord("aman", 300L, 450L)), assembleCaptionWords(tokens))
    }

    @Test
    fun captionWordsAreRemappedToEachRetainedClipTimeline() {
        val source = listOf(
            CaptionWord("before", 0L, 90L),
            CaptionWord("crossing-start", 80L, 130L),
            CaptionWord("inside", 150L, 220L),
            CaptionWord("crossing-end", 280L, 340L),
            CaptionWord("after", 350L, 400L)
        )

        assertEquals(
            listOf(
                CaptionWord("crossing-start", 0L, 30L),
                CaptionWord("inside", 50L, 120L),
                CaptionWord("crossing-end", 180L, 240L)
            ),
            mapCaptionWordsToClip(source, 100L, 350L)
        )
    }

    @Test
    fun captionWordsDoNotLeakAcrossAdjacentClips() {
        val source = listOf(
            CaptionWord("first", 100L, 200L),
            CaptionWord("second", 200L, 300L)
        )

        assertEquals(listOf(CaptionWord("first", 0L, 100L)), mapCaptionWordsToClip(source, 100L, 200L))
        assertEquals(listOf(CaptionWord("second", 0L, 100L)), mapCaptionWordsToClip(source, 200L, 300L))
    }

    @Test
    fun manualCaptionEditPreservesExistingWordTimingWhenWordCountIsUnchanged() {
        val source = listOf(
            CaptionWord("helo", 100L, 180L),
            CaptionWord("dunia", 190L, 280L)
        )

        assertEquals(
            listOf(
                CaptionWord("Halo", 100L, 180L),
                CaptionWord("semua!", 190L, 280L)
            ),
            replaceCaptionLineText(source, 0, "Halo semua!")
        )
    }

    @Test
    fun manualCaptionEditRedistributesTimingWhenWordCountChanges() {
        val source = listOf(
            CaptionWord("Halo", 100L, 200L),
            CaptionWord("dunia!", 200L, 400L)
        )

        assertEquals(
            listOf(
                CaptionWord("Hai", 100L, 200L),
                CaptionWord("semuanya", 200L, 300L),
                CaptionWord("!", 300L, 400L)
            ),
            replaceCaptionLineText(source, 0, "Hai semuanya !")
        )
    }

    @Test
    fun manualCaptionEditUsesConfiguredWordsPerLineGrouping() {
        val source = listOf(
            CaptionWord("satu", 0L, 100L),
            CaptionWord("dua", 100L, 200L),
            CaptionWord("tiga", 200L, 300L),
            CaptionWord("empat", 300L, 400L),
            CaptionWord("lima", 400L, 500L),
            CaptionWord("enam", 500L, 600L),
            CaptionWord("tujuh", 600L, 700L)
        )

        assertEquals(
            listOf(
                CaptionWord("satu", 0L, 100L),
                CaptionWord("dua", 100L, 200L),
                CaptionWord("tiga", 200L, 300L),
                CaptionWord("EMPAT", 300L, 400L),
                CaptionWord("LIMA", 400L, 500L),
                CaptionWord("ENAM", 500L, 600L),
                CaptionWord("tujuh", 600L, 700L)
            ),
            replaceCaptionLineText(source, 1, "EMPAT LIMA ENAM", wordsPerLine = 3)
        )
    }

    @Test
    fun manualCaptionEditKeepsOtherWordTimingWhenWordCountChangesAndAllowsRegrouping() {
        val source = listOf(
            CaptionWord("satu", 0L, 100L),
            CaptionWord("dua", 100L, 200L),
            CaptionWord("tiga", 300L, 400L),
            CaptionWord("empat", 400L, 500L)
        )

        val updated = replaceCaptionLineText(source, 0, "baru satu tambahan", wordsPerLine = 2)

        assertEquals(
            listOf(
                CaptionWord("baru", 0L, 66L),
                CaptionWord("satu", 66L, 133L),
                CaptionWord("tambahan", 133L, 200L),
                CaptionWord("tiga", 300L, 400L),
                CaptionWord("empat", 400L, 500L)
            ),
            updated
        )
        assertEquals(
            listOf("baru satu", "tambahan tiga", "empat"),
            buildCaptionLines(updated, wordsPerLine = 2).map { it.text }
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyManualCaptionEditIsRejectedToPreserveBlockIdentity() {
        val source = listOf(
            CaptionWord("hapus", 100L, 200L, "block-a"),
            CaptionWord("ini.", 210L, 300L, "block-a"),
            CaptionWord("tetap", 400L, 500L, "block-b")
        )

        replaceCaptionLineText(source, 0, "")
    }


    @org.junit.Test
    fun interleavedPermanentIdsRemainSingleNavigationBlocks() {
        val words = listOf(
            CaptionWord("A1", 0L, 120L, "block-a"),
            CaptionWord("B1", 40L, 90L, "block-b"),
            CaptionWord("A2", 130L, 220L, "block-a"),
            CaptionWord("C1", 260L, 320L, "block-c")
        )

        val blocks = buildCaptionBlocksById(words)

        org.junit.Assert.assertEquals(listOf("block-a", "block-b", "block-c"), blocks.map { it.id })
        org.junit.Assert.assertEquals(listOf("A1", "A2"), blocks[0].words.map { it.text })
        org.junit.Assert.assertEquals("block-b", adjacentCaptionBlockId(blocks, "block-a", 1))
        org.junit.Assert.assertEquals("block-c", adjacentCaptionBlockId(blocks, "block-b", 1))
    }

    @org.junit.Test
    fun editingInterleavedBlockChangesOnlyThatPermanentId() {
        val source = listOf(
            CaptionWord("A1", 0L, 100L, "block-a"),
            CaptionWord("B1", 40L, 90L, "block-b"),
            CaptionWord("A2", 100L, 200L, "block-a"),
            CaptionWord("C1", 250L, 300L, "block-c")
        )

        val updated = replaceCaptionBlockText(source, "block-a", "A baru tambahan")
        val blocks = buildCaptionBlocksById(updated)

        org.junit.Assert.assertEquals("A baru tambahan", blocks.first { it.id == "block-a" }.text)
        org.junit.Assert.assertEquals("B1", blocks.first { it.id == "block-b" }.text)
        org.junit.Assert.assertEquals("C1", blocks.first { it.id == "block-c" }.text)
        org.junit.Assert.assertEquals(40L, blocks.first { it.id == "block-b" }.startMs)
        org.junit.Assert.assertEquals(90L, blocks.first { it.id == "block-b" }.endMs)
        org.junit.Assert.assertEquals(250L, blocks.first { it.id == "block-c" }.startMs)
        org.junit.Assert.assertEquals(300L, blocks.first { it.id == "block-c" }.endMs)
        org.junit.Assert.assertTrue(updated.filter { it.blockId == "block-a" }.all { it.blockId == "block-a" })
    }

    @org.junit.Test
    fun repeatedNavigationAfterSaveUsesWholeBlockIds() {
        val source = listOf(
            CaptionWord("A1", 0L, 100L, "block-a"),
            CaptionWord("B1", 40L, 90L, "block-b"),
            CaptionWord("A2", 100L, 200L, "block-a"),
            CaptionWord("C1", 250L, 300L, "block-c")
        )
        val edited = replaceCaptionBlockText(source, "block-a", "A baru")
        val afterSave = buildCaptionBlocksById(edited)

        org.junit.Assert.assertEquals("block-b", adjacentCaptionBlockId(afterSave, "block-a", 1))
        org.junit.Assert.assertEquals("block-a", adjacentCaptionBlockId(afterSave, "block-b", -1))
        org.junit.Assert.assertEquals("block-c", adjacentCaptionBlockId(afterSave, "block-b", 1))
        org.junit.Assert.assertEquals("A baru", afterSave.first { it.id == "block-a" }.text)
    }

}


class CaptionBlockIdentityTest {
    @org.junit.Test
    fun editingWordCountKeepsBlockIdsAndNeighborBlocksUnchanged() {
        val source = listOf(
            CaptionWord("Satu", 0L, 100L, "block-a"),
            CaptionWord("dua.", 100L, 200L, "block-a"),
            CaptionWord("Tetap", 300L, 400L, "block-b"),
            CaptionWord("utuh.", 400L, 500L, "block-b")
        )
        val updated = replaceCaptionLineText(source, 0, "Satu kata tambahan.", 3)
        val lines = buildCaptionLines(updated, 3)

        org.junit.Assert.assertEquals(listOf("block-a", "block-b"), lines.map { it.id })
        org.junit.Assert.assertEquals("Satu kata tambahan.", lines[0].text)
        org.junit.Assert.assertEquals("Tetap utuh.", lines[1].text)
        org.junit.Assert.assertEquals(300L, lines[1].startMs)
        org.junit.Assert.assertEquals(500L, lines[1].endMs)
    }

    @org.junit.Test
    fun repeatedCaptionNavigationUsesPermanentIdsAndCurrentOrder() {
        val source = listOf(
            CaptionWord("Satu", 0L, 100L, "block-a"),
            CaptionWord("dua.", 100L, 200L, "block-a"),
            CaptionWord("Tiga", 300L, 400L, "block-b"),
            CaptionWord("empat.", 400L, 500L, "block-b"),
            CaptionWord("Lima", 600L, 700L, "block-c")
        )
        var words = source
        var currentId = "block-a"
        var lines = buildCaptionLines(words, 3)

        org.junit.Assert.assertEquals(0, captionBlockIndex(lines, currentId))
        org.junit.Assert.assertNull(adjacentCaptionBlockId(lines, currentId, -1))
        org.junit.Assert.assertEquals("block-b", adjacentCaptionBlockId(lines, currentId, 1))

        currentId = adjacentCaptionBlockId(lines, currentId, 1)!!
        words = replaceCaptionLineText(words, captionBlockIndex(lines, currentId), "Tiga kata baru tambahan.", 3)
        lines = buildCaptionLines(words, 3)
        org.junit.Assert.assertEquals("Tiga kata baru tambahan.", lines[1].text)
        org.junit.Assert.assertEquals("block-b", lines[1].id)
        org.junit.Assert.assertEquals("block-a", adjacentCaptionBlockId(lines, currentId, -1))
        org.junit.Assert.assertEquals("block-c", adjacentCaptionBlockId(lines, currentId, 1))

        currentId = adjacentCaptionBlockId(lines, currentId, 1)!!
        org.junit.Assert.assertEquals("block-c", currentId)
        org.junit.Assert.assertNull(adjacentCaptionBlockId(lines, currentId, 1))

        currentId = adjacentCaptionBlockId(lines, currentId, -1)!!
        org.junit.Assert.assertEquals("block-b", currentId)
        currentId = adjacentCaptionBlockId(lines, currentId, -1)!!
        org.junit.Assert.assertEquals("block-a", currentId)
        org.junit.Assert.assertNull(adjacentCaptionBlockId(lines, currentId, -1))
    }

    @org.junit.Test
    fun legacyCaptionWordsReceiveStableIdsOnce() {
        val legacy = listOf(
            CaptionWord("Satu", 0L, 100L),
            CaptionWord("dua.", 100L, 200L),
            CaptionWord("Tiga", 300L, 400L)
        )
        val migrated = ensureCaptionBlockIds(legacy, 2)
        val migratedAgain = ensureCaptionBlockIds(migrated, 2)

        org.junit.Assert.assertTrue(migrated.all { it.blockId.isNotBlank() })
        org.junit.Assert.assertEquals(migrated.map { it.blockId }, migratedAgain.map { it.blockId })
    }
    @Test
    fun captionsFollowTheirOwnerWhenEarlierClipIsDeleted() {
        val a = FootageClip("a", "uri-a", 10_000L)
        val b = FootageClip("b", "uri-b", 8_000L)
        val c = FootageClip("c", "uri-c", 6_000L)
        val words = listOf(
            CaptionWord("A", 1_000L, 1_500L, ownerClipId = "a"),
            CaptionWord("B", 12_000L, 12_500L, ownerClipId = "b"),
            CaptionWord("C", 20_000L, 20_500L, ownerClipId = "c")
        )

        val updated = rebaseCaptionWordsForTimeline(words, listOf(a, b, c), listOf(b, c))

        assertEquals(listOf("B", "C"), updated.map { it.text })
        assertEquals(listOf(2_000L, 10_000L), updated.map { it.startMs })
        assertEquals(listOf("b", "c"), updated.map { it.ownerClipId })
    }

    @Test
    fun captionsFollowTheirOwnerWhenClipsAreReordered() {
        val a = FootageClip("a", "uri-a", 10_000L)
        val b = FootageClip("b", "uri-b", 8_000L)
        val words = listOf(
            CaptionWord("A", 1_000L, 1_500L, ownerClipId = "a"),
            CaptionWord("B", 12_000L, 12_500L, ownerClipId = "b")
        )

        val updated = rebaseCaptionWordsForTimeline(words, listOf(a, b), listOf(b, a))

        assertEquals(listOf("B", "A"), updated.map { it.text })
        assertEquals(listOf(2_000L, 9_000L), updated.map { it.startMs })
    }

    @Test
    fun legacyCaptionsAreAssignedToClipAndRebasedByTheirOldTimelineInterval() {
        val a = FootageClip("a", "uri-a", 10_000L)
        val b = FootageClip("b", "uri-b", 8_000L)
        val words = listOf(CaptionWord("B", 12_000L, 12_500L))

        val updated = rebaseCaptionWordsForTimeline(words, listOf(a, b), listOf(b, a))

        assertEquals(2_000L, updated.single().startMs)
        assertEquals("b", updated.single().ownerClipId)
    }

    @Test
    fun captionsFollowSourceTimeWhenClipTrimStartChanges() {
        val oldClip = FootageClip("clip", "uri", 10_000L, trimStartMs = 0L, trimEndMs = 8_000L)
        val trimmedClip = oldClip.copy(trimStartMs = 2_000L, trimEndMs = 8_000L)
        val words = listOf(
            CaptionWord("before", 1_000L, 1_500L, ownerClipId = "clip"),
            CaptionWord("kept", 3_000L, 3_500L, ownerClipId = "clip")
        )

        val updated = rebaseCaptionWordsForTimeline(words, listOf(oldClip), listOf(trimmedClip))

        assertEquals(listOf("kept"), updated.map { it.text })
        assertEquals(1_000L, updated.single().startMs)
        assertEquals("clip", updated.single().ownerClipId)
    }

    @Test
    fun manualCaptionTextEditPreservesSourceClipOwnership() {
        val source = listOf(
            CaptionWord("hello", 100L, 180L, "block-a", "clip-a"),
            CaptionWord("world", 190L, 280L, "block-a", "clip-a")
        )

        val updated = replaceCaptionLineText(source, 0, "Halo dunia!")

        assertEquals(listOf("clip-a", "clip-a"), updated.map { it.ownerClipId })
    }

}
