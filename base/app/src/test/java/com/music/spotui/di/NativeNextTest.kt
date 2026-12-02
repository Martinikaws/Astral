/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.di

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class NativeNextTest {
    @Test fun nextWithoutRecoverySkipsDirectly() = runBlocking {
        var directSkips = 0
        dispatchNativeNext(recoveryAllowed = false, enqueue = { error("Next must not be queued") }) {
            directSkips++
        }
        assertEquals(1, directSkips)
    }

    @Test fun nextWithRecoveryQueuesOneSkip() = runBlocking {
        var queuedSkips = 0
        dispatchNativeNext(recoveryAllowed = true, enqueue = { queuedSkips++ }) {
            error("Queued Next must not also skip directly")
        }
        assertEquals(1, queuedSkips)
    }
}
