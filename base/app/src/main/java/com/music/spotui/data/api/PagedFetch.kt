/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

import app.myspoti.api.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select

// A refused saved token can only be replaced once the Web Player is ready.
internal suspend fun <T> readWithRetry(pageReady: Boolean, waitForReady: suspend () -> Boolean, request: suspend () -> T): T =
    try {
        request()
    } catch (e: Exception) {
        if (e is CancellationException || pageReady) throw e
        waitForReady()
        request()
    }

/** Whether the pages of a list, each passed through [seen], can be the whole of its [total] songs. */
internal class WholeCheck(private val total: Int) {
    @Volatile var whole = true
        private set

    // Partial data reads like a last page: its total is missing (another number), or it has no song before the end.
    fun <T> seen(page: Page<T>): Page<T> {
        if (page.total != total || (page.items.isEmpty() && page.offset < total)) whole = false
        return page
    }
}

internal object PagedFetch {
    // Mappers can skip rows, so a short mapped list with a next offset still has more pages.
    suspend fun <T> inOrder(
        first: Page<T>,
        pageSize: Int,
        parallel: Int = 4,
        limit: Int = Int.MAX_VALUE,
        fetch: suspend (offset: Int) -> Page<T>,
        onBatch: suspend (List<T>) -> Unit = {},
    ): List<T> = coroutineScope {
        var end = minOf(first.total, limit)
        val out = ArrayList<T>(maxOf(end, first.items.size)).apply { addAll(first.items) }
        onBatch(out.toList())
        val start = first.nextOffset ?: return@coroutineScope out
        val window = parallel.coerceIn(1, 4)
        var batched = 0
        suspend fun append(items: List<T>, last: Boolean) {
            out += if (items.size > limit - out.size) items.take(limit - out.size) else items
            // Redrawing the whole list for every page is costly on long lists.
            if (++batched == window || last) {
                onBatch(out.toList())
                batched = 0
            }
        }
        // Without a usable total or a fixed stride only the provider knows the next offset.
        suspend fun sequential(from: Int) {
            var offset = from
            while (offset < limit) {
                val page = fetch(offset)
                val next = page.nextOffset?.takeIf { it > offset && it < limit }
                append(page.items, next == null)
                offset = next ?: break
            }
        }
        if (start >= first.total || start != pageSize) {
            sequential(start)
            return@coroutineScope out
        }
        val running = mutableMapOf<Int, Deferred<Page<T>>>()
        val pending = mutableMapOf<Int, List<T>>()
        var next = start
        var expected = start
        var resume: Int? = null
        fun startNext() {
            if (next >= end) return
            val offset = next
            next += pageSize
            running[offset] = async { fetch(offset) }
        }
        repeat(window) { startNext() }
        while (running.isNotEmpty()) {
            val (offset, page) = select<Pair<Int, Page<T>>> {
                for ((o, job) in running) job.onAwait { o to it }
            }
            running.remove(offset)
            if (page.nextOffset != offset + pageSize) {
                // Earlier requests can still move the end of the ordered prefix back.
                end = minOf(end, offset + pageSize)
                resume = page.nextOffset?.takeIf { it > offset && it < limit }
                running.keys.filter { it > offset }.forEach { running.remove(it)?.cancel() }
            } else startNext()
            pending[offset] = page.items
            while (expected < end) {
                val items = pending.remove(expected) ?: break
                expected += pageSize
                append(items, expected >= end && resume == null)
            }
        }
        resume?.let { sequential(it) }
        out
    }
}
