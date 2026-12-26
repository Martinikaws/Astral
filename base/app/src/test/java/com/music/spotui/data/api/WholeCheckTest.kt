/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

import app.myspoti.api.Page
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WholeCheckTest {
    private fun page(offset: Int, size: Int, total: Int) = Page(
        (offset until minOf(total, offset + size)).toList(), offset, total, (offset + size).takeIf { it < total },
    )

    private fun read(total: Int, answer: (Int) -> Page<Int>): Pair<List<Int>, Boolean> = runBlocking {
        val check = WholeCheck(total)
        PagedFetch.inOrder(check.seen(answer(0)), 50, fetch = { o -> check.seen(answer(o)) }) to check.whole
    }

    @Test fun everyPageReadIsWhole() {
        val (all, whole) = read(230) { page(it, 50, 230) }
        assertEquals(230, all.size)
        assertTrue(whole)
    }

    @Test fun anUnreadableRowDoesNotCutTheList() {
        val (all, whole) = read(230) { o -> page(o, 50, 230).let { p -> p.copy(items = p.items - 60) } }
        assertEquals(229, all.size)
        assertTrue(whole)
    }

    @Test fun aPageWithoutItsDataCutsTheList() {
        // What the Spotify readers give for an answer without its content: no rows, no total, no next page.
        val (all, whole) = read(230) { o -> if (o == 100) Page(emptyList(), o, 0, null) else page(o, 50, 230) }
        assertEquals(100, all.size)
        assertFalse(whole)
    }

    @Test fun aPageWithoutRowsBeforeTheEndCutsTheList() {
        val (_, whole) = read(230) { o -> if (o == 100) Page(emptyList(), o, 230, null) else page(o, 50, 230) }
        assertFalse(whole)
    }

    @Test fun aFirstPageShorterThanTheKnownCountCutsTheList() = assertFalse(read(230) { page(it, 50, 30) }.second)

    @Test fun anEmptyListIsWhole() = assertTrue(read(0) { page(it, 50, 0) }.second)
}
