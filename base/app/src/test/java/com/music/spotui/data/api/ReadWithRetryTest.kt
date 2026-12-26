/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ReadWithRetryTest {
    @Test fun successDoesNotWaitForThePage() = runBlocking {
        var calls = 0
        val result = readWithRetry(false, { error("unexpected wait") }) { ++calls }
        assertEquals(1, result)
    }

    @Test fun anEarlyFailureWaitsBeforeRetryingOnce() = runBlocking {
        val events = mutableListOf<String>()
        val result = readWithRetry(false, { events += "wait"; true }) {
            events += "read"
            if (events.size == 1) error("refused")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf("read", "wait", "read"), events)
    }

    @Test fun theSecondFailureEscapes() = runBlocking {
        var calls = 0
        val failure = IllegalStateException("second")
        val result = runCatching {
            readWithRetry(false, { true }) {
                if (++calls == 1) error("first")
                throw failure
            }
        }
        assertSame(failure, result.exceptionOrNull())
        assertEquals(2, calls)
    }

    @Test fun aReadyPageDoesNotRetry() = runBlocking {
        var calls = 0
        val failure = IllegalStateException("refused")
        val result = runCatching {
            readWithRetry(true, { error("unexpected wait") }) { calls++; throw failure }
        }
        assertSame(failure, result.exceptionOrNull())
        assertEquals(1, calls)
    }

    @Test fun cancellationNeverWaitsOrRetries() = runBlocking {
        var calls = 0
        val cancellation = CancellationException("stopped")
        val result = runCatching {
            readWithRetry(false, { error("unexpected wait") }) { calls++; throw cancellation }
        }
        assertSame(cancellation, result.exceptionOrNull())
        assertEquals(1, calls)
    }
}
