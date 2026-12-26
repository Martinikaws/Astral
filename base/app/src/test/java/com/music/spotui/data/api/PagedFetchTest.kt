/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

import app.myspoti.api.Page
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PagedFetchTest {
    private fun page(offset: Int, size: Int, total: Int) = Page(
        (offset until minOf(total, offset + size)).toList(), offset, total, (offset + size).takeIf { it < total },
    )

    @Test fun pagesComeInOrderFourAtATime() = runTest {
        val total = 523
        val running = AtomicInteger(); var most = 0
        val batches = mutableListOf<Int>()
        val all = PagedFetch.inOrder(page(0, 50, total), 50, fetch = { o ->
            most = maxOf(most, running.incrementAndGet())
            delay((50 - o % 50 + (o / 50) * 7 % 13).toLong()) // answers out of order
            running.decrementAndGet()
            page(o, 50, total)
        }, onBatch = { items ->
            assertEquals((0 until items.size).toList(), items)
            batches += items.size
        })
        assertEquals((0 until total).toList(), all)
        assertTrue("at most 4 at a time, saw $most", most in 2..4)
        assertEquals(listOf(50, 250, 450, 523), batches)
    }

    @Test fun aSlowPageDoesNotBlockTheNextRequest() = runTest {
        val fifth = CompletableDeferred<Unit>()
        val all = withTimeout(1_000) {
            PagedFetch.inOrder(page(0, 50, 300), 50, fetch = { o ->
                if (o == 50) fifth.await()
                if (o == 250) fifth.complete(Unit)
                page(o, 50, 300)
            })
        }
        assertEquals((0 until 300).toList(), all)
    }

    @Test fun aShortFirstPageIsTheWholeList() = runBlocking {
        var asked = 0
        val all = PagedFetch.inOrder(page(0, 50, 30).copy(total = 400), 50, fetch = { asked++; error("unexpected page") })
        assertEquals(30, all.size); assertEquals(0, asked)
    }

    @Test fun aListShorterThanItsTotalStops() = runBlocking {
        val all = PagedFetch.inOrder(page(0, 50, 120).copy(total = 1000), 50, fetch = { o -> page(o, 50, 120) })
        assertEquals((0 until 120).toList(), all)
    }

    @Test fun aSkippedRowInTheMiddleKeepsEveryLaterSong() = runBlocking {
        val all = PagedFetch.inOrder(page(0, 50, 250), 50, fetch = { o ->
            val raw = page(o, 50, 250)
            raw.copy(items = raw.items.filterNot { it == 60 })
        })
        assertEquals((0 until 250).filterNot { it == 60 }, all)
    }

    @Test fun aChangedOffsetCancelsSpeculationAndFollowsTheProvider() = runTest {
        val cancelled = mutableSetOf<Int>()
        val resumed = mutableListOf<Int>()
        val batches = mutableListOf<Int>()
        val all = withTimeout(1_000) {
            PagedFetch.inOrder(page(0, 50, 300), 50, fetch = { o ->
                when (o) {
                    50 -> { delay(30); page(o, 50, 300) }
                    100 -> { delay(10); page(o, 30, 300) }
                    150 -> page(o, 50, 300)
                    200, 250 -> try { awaitCancellation() } finally { cancelled += o }
                    else -> { resumed += o; page(o, 50, 300) }
                }
            }, onBatch = { batches += it.size })
        }
        assertEquals((0 until 300).toList(), all)
        assertEquals(setOf(200, 250), cancelled)
        assertEquals(listOf(130, 180, 230, 280), resumed)
        assertEquals(listOf(50, 230, 300), batches)
    }

    @Test fun aShortPageDiscardsLaterAnswersAndCancelsLaterRequests() = runTest {
        val cancelled = mutableSetOf<Int>()
        val batches = mutableListOf<Int>()
        val all = withTimeout(1_000) {
            PagedFetch.inOrder(page(0, 50, 120).copy(total = 50_000), 50, fetch = { o ->
                when (o) {
                    50 -> { delay(30); page(o, 50, 120) }
                    100 -> { delay(10); page(o, 50, 120) }
                    150 -> page(o, 50, 50_000)
                    else -> try { awaitCancellation() } finally { cancelled += o }
                }
            }, onBatch = { batches += it.size })
        }
        assertEquals((0 until 120).toList(), all)
        assertEquals(listOf(50, 120), batches)
        assertEquals(setOf(200, 250), cancelled)
    }

    @Test fun aFailedPageFailsTheCallEvenWhenAnEarlierPageIsPending() = runTest {
        val failure = runCatching {
            withTimeout(1_000) {
                PagedFetch.inOrder(page(0, 1, 20), 1, fetch = { o ->
                    if (o == 2) error("page failed")
                    awaitCancellation()
                })
            }
        }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals("page failed", failure?.message)
    }

    @Test fun cancellingTheCallerStopsAllFourRequests() = runTest {
        val started = CompletableDeferred<Unit>()
        val cancelled = mutableSetOf<Int>()
        var asked = 0
        val job = launch {
            PagedFetch.inOrder(page(0, 1, 1000), 1, parallel = 8, fetch = { o ->
                if (++asked == 4) started.complete(Unit)
                try { awaitCancellation() } finally { cancelled += o }
            })
        }
        withTimeout(1_000) { started.await() }
        job.cancelAndJoin()
        assertEquals(setOf(1, 2, 3, 4), cancelled)
    }

    @Test fun catalogOffsetsCountSkippedRowsAndRespectTheLimit() = runBlocking {
        val all = PagedFetch.inOrder(Page(listOf(0), 0, 20, 2), 2, limit = 6, fetch = { o ->
            Page(listOf(o), o, 20, o + 2)
        })
        assertEquals(listOf(0, 2, 4), all)
    }

    @Test fun aMissingTotalFollowsTheProvidersOffsets() = runBlocking {
        val batches = mutableListOf<Int>()
        val all = PagedFetch.inOrder(Page(listOf(0), 0, 1, 1), 1, parallel = 2, fetch = { o ->
            Page(listOf(o), o, 1, if (o < 3) o + 1 else null)
        }, onBatch = { batches += it.size })
        assertEquals(listOf(0, 1, 2, 3), all)
        assertEquals(listOf(1, 3, 4), batches)
    }
}
