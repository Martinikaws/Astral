package com.music.spotui.data.cache

import com.music.spotui.data.entity.SongsModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackCacheManagerTest {
    @get:Rule val files = TemporaryFolder()

    private fun song(id: String, url: String = "") =
        SongsModel(id = 0, title = id, album = "", singer = "", coverUri = "", url = url, spotifyTrackId = id)

    private fun saved(current: SongsModel?, vararg upcoming: SongsModel) =
        PlaybackCacheManager.songsToSave(current, upcoming.toList(), 2).map { it.spotifyTrackId }

    @Test fun theCurrentSongIsNotOneOfTheTwoAhead() {
        assertEquals(listOf("now", "a", "b"), saved(song("now"), song("a"), song("b"), song("c")))
        assertEquals(listOf("a", "b"), saved(null, song("a"), song("b"), song("c")))
    }

    @Test fun songsThatCannotBeSavedDoNotTakeAPlace() {
        assertEquals(
            listOf("now", "a", "b"),
            saved(song("now"), song("v", url = "youtube:v"), song("now"), song(""), song("a"), song("a"), song("b")),
        )
    }

    @Test fun cancellingAnActiveDownloadRemovesEvenALargePartialFile() = runBlocking {
        val out = files.newFile()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            PlaybackCacheManager.downloadToCache(out) {
                out.writeBytes(ByteArray(12_000))
                awaitCancellation()
            }
        }
        assertEquals(12_000L, out.length())
        job.cancelAndJoin()
        assertFalse(out.exists())
    }

    @Test fun sourceCancellationPropagatesInsteadOfTryingAnotherSource() = runBlocking {
        val out = files.newFile()
        val cancelled = CancellationException("cancelled")
        val result = runCatching { PlaybackCacheManager.downloadToCache(out) { throw cancelled } }
        assertSame(cancelled, result.exceptionOrNull())
        assertFalse(out.exists())
    }
}
