/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListSyncTest {
    private val known = setOf("a", "b", "c")

    @Test fun aWholeListDropsTheSongsThatLeftIt() {
        val step = ListSync.of(known, setOf("a", "c", "d"), cut = false)
        assertEquals(setOf("a", "c", "d"), step.kept)
        assertEquals(setOf("b"), step.gone)
        assertTrue(step.whole)
    }

    @Test fun aListCutShortKeepsEverySongAndAddsTheNewOnes() {
        val step = ListSync.of(known, setOf("a", "d"), cut = true)
        assertEquals(setOf("a", "b", "c", "d"), step.kept)
        assertEquals(emptySet<String>(), step.gone)
        assertFalse(step.whole)
    }

    @Test fun theNextWholeReadingStillDropsWhatLeft() {
        val cut = ListSync.of(known, setOf("a"), cut = true)
        assertEquals(setOf("c"), ListSync.of(cut.kept, setOf("a", "b"), cut = false).gone)
    }

    @Test fun anEmptyAnswerDeletesNothing() {
        val step = ListSync.of(known, emptySet(), cut = false)
        assertEquals(known, step.kept)
        assertEquals(emptySet<String>(), step.gone)
    }
}
