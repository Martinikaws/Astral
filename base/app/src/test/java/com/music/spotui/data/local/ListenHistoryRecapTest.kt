package com.music.spotui.data.local

import com.music.spotui.data.local.ListenHistory.Source
import org.junit.Assert.assertEquals
import org.junit.Test

class ListenHistoryRecapTest {
    @Test fun countsDownloadPlaysSeparatelyFromStreamedAndLocalPlays() {
        fun listen(atMs: Long, source: Source) = ListenHistory.Listen(atMs, "key", "track", "artist", "album", "", 60_000, source)

        val recap = ListenHistory.summarize(
            listOf(listen(10, Source.DOWNLOAD), listen(20, Source.DOWNLOAD), listen(30, Source.SPOTIFY), listen(40, Source.DOWNLOAD), listen(50, Source.LOCAL)),
            sinceMs = 20,
        )
        assertEquals(4, recap.listens)
        assertEquals(4L, recap.minutes)
        assertEquals(mapOf(Source.DOWNLOAD to 2, Source.SPOTIFY to 1, Source.LOCAL to 1), recap.playsBySource)
    }
}
