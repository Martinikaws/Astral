/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagePrefetchTest {
    private fun page(vararg rows: String) = ContextPageModel(
        uri = "spotify:playlist:p", type = "playlist", name = "p", coverUri = "",
        tracks = rows.map { SongsModel().copy(rowUid = it) },
    )

    @Test fun aCompleteFlagCannotVouchForMissingOrReplacedRows() {
        val saved = page("a", "b", "c")
        assertFalse(PagePrefetch.matchesBeforeEdit(null, saved))
        assertFalse(PagePrefetch.matchesBeforeEdit(saved, page("a", "b")))
        assertFalse(PagePrefetch.matchesBeforeEdit(saved, page("a", "b", "d")))
        assertFalse(PagePrefetch.matchesBeforeEdit(saved, page("a", "b", "b")))
        assertFalse(PagePrefetch.matchesBeforeEdit(saved, saved.copy(complete = false)))
    }

    @Test fun theSameRowsCanBeEditedAgainAfterAMove() {
        val saved = page("a", "b", "c")
        assertTrue(PagePrefetch.matchesBeforeEdit(saved, page("a", "b", "c")))
        assertTrue(PagePrefetch.matchesBeforeEdit(saved, page("c", "a", "b")))
    }
}
