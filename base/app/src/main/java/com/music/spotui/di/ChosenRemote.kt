package com.music.spotui.di

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import kotlin.reflect.KProperty

/**
 * The Connect device picked to play on, saved for a day at most. The state is created already loaded:
 * its first read can be inside a snapshotFlow, where writing state throws, so loading it by a write
 * crashed every start of the app after a device had been picked.
 */
internal class ChosenRemote(private val prefs: () -> SharedPreferences) {
    private val state by lazy {
        mutableStateOf(
            runCatching {
                val p = prefs()
                p.getString("device", null)?.takeIf { System.currentTimeMillis() - p.getLong("at", 0L) < KEEP_MS }
            }.getOrNull(),
        )
    }

    operator fun getValue(owner: Any?, property: KProperty<*>): String? = state.value

    operator fun setValue(owner: Any?, property: KProperty<*>, value: String?) {
        state.value = value
        runCatching { prefs().edit().putString("device", value).putLong("at", System.currentTimeMillis()).apply() }
    }

    private companion object {
        const val KEEP_MS = 24 * 3600_000L
    }
}
