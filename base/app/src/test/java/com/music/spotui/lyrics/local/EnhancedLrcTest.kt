package com.music.spotui.lyrics.local

import com.music.spotui.data.entity.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnhancedLrcTest {
    @Test fun shiftsTimedWordsForRepeatedLinesAndOffsets() {
        val lines = EnhancedLrc.lines(
            "\uFEFF[offset:+200]\n[00:12][00:24]<00:12>So <00:12.40>close<00:13.00>\n[00:26]Next",
        )
        assertEquals(listOf(11_800L, 23_800L, 25_800L), lines.map { it.timeMs })
        assertEquals("So close", lines[0].text)
        assertEquals(listOf(LyricWord(11_800, 12_200, "So"), LyricWord(12_200, 12_800, "close")), lines[0].words)
        assertEquals(listOf(LyricWord(23_800, 24_200, "So"), LyricWord(24_200, 24_800, "close")), lines[1].words)
    }

    @Test fun readsSquareWordStampsAndEndsTheLastWordAtTheNextLine() {
        val lines = EnhancedLrc.lines("[00:01] [00:01.10]One [00:01.40]two\n[00:02]Next")
        assertEquals(listOf(LyricWord(1_100, 1_400, "One"), LyricWord(1_400, 2_000, "two")), lines[0].words)
        assertNull(lines[1].words)
    }

    @Test fun keepsPlainLrcAndCollapsesInstrumentalMarkers() {
        val lines = EnhancedLrc.lines("[ar:Artist]\n[00:01][00:05]Chorus\n[00:08]\n[00:09]\n[00:12]Verse")
        assertEquals(listOf(1_000L, 5_000L, 8_000L, 12_000L), lines.map { it.timeMs })
        assertEquals(listOf("Chorus", "Chorus", "♪", "Verse"), lines.map { it.text })
        lines.forEach { assertNull(it.words) }
    }
}
