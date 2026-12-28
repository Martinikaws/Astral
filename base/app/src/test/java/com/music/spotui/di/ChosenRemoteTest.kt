package com.music.spotui.di

import android.content.Context
import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ChosenRemoteTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("chosen_remote_test", Context.MODE_PRIVATE)

    private fun save(ageMs: Long) =
        prefs.edit().putString("device", "speaker").putLong("at", System.currentTimeMillis() - ageMs).commit()

    /** As snapshotFlow does at the start of the app: this threw, and the app crashed at every start. */
    @Test fun aSavedDeviceIsFirstReadInAReadOnlySnapshot() {
        save(ageMs = 0)
        var chosen: String? by ChosenRemote { prefs }
        val snapshot = Snapshot.takeSnapshot()
        try {
            assertEquals("speaker", snapshot.enter { chosen })
        } finally {
            snapshot.dispose()
        }
        assertEquals("speaker", chosen)
        chosen = null
        assertNull(chosen)
        assertNull(prefs.getString("device", null))
    }

    @Test fun aDeviceSavedOverADayAgoIsForgotten() {
        save(ageMs = 25 * 3600_000L)
        val chosen by ChosenRemote { prefs }
        assertNull(chosen)
    }
}
