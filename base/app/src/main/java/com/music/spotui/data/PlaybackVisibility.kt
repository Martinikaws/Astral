package com.music.spotui.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Screen and thermal state for presentation work only. */
object PlaybackVisibility {
    data class State(val visible: Boolean = false, val hot: Boolean = false) {
        val showEffects: Boolean get() = visible && !hot
    }

    private val current = MutableStateFlow(State())
    val state = current.asStateFlow()

    /** Called from the visible activity. The returned cleanup belongs to its onStop. */
    fun observe(context: Context, onChange: (State) -> Unit): () -> Unit {
        val app = context.applicationContext
        val power = app.getSystemService(PowerManager::class.java)
        var observing = true
        fun publish(next: State) {
            if (!observing) return
            current.value = next
            onChange(next)
        }

        val screen = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                publish(current.value.copy(visible = intent.action == Intent.ACTION_SCREEN_ON))
            }
        }
        val thermal = PowerManager.OnThermalStatusChangedListener { status ->
            publish(current.value.copy(hot = status >= PowerManager.THERMAL_STATUS_MODERATE))
        }
        ContextCompat.registerReceiver(app, screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        power.addThermalStatusListener(app.mainExecutor, thermal)
        publish(State(power.isInteractive, power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE))
        return {
            publish(State())
            observing = false
            power.removeThermalStatusListener(thermal)
            app.unregisterReceiver(screen)
        }
    }
}
