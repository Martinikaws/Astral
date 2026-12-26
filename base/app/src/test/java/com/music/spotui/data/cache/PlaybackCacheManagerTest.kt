package com.music.spotui.data.cache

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
