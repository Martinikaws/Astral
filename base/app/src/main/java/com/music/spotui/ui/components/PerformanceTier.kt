package com.music.spotui.ui.components

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.myspoti.power.EnergySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime visual performance tier derived from device hardware, thermal state, power saver,
 * and optional user override ([PerformanceOverride]).
 */
enum class PerformanceTier {
    HIGH,
    MEDIUM,
    LOW;

    val allowBlurEffects: Boolean get() = this != LOW
    val allowHeavyBlur: Boolean get() = this == HIGH
    val allowAnimatedBackdrop: Boolean get() = this != LOW
    val allowSweptGlowLayer: Boolean get() = this == HIGH
    val allowSweptLetterGrow: Boolean get() = this == HIGH
    val allowSweptWordRise: Boolean get() = this != LOW
    val allowOffscreenFadeEdges: Boolean get() = this != LOW

    val lyricsFpsCap: Int
        get() = when (this) {
            HIGH -> 60
            MEDIUM -> 30
            LOW -> 20
        }

    val backdropFpsCap: Int
        get() = when (this) {
            HIGH -> 30
            MEDIUM -> 20
            LOW -> 0
        }
}

/** User-selectable override for [PerformanceTier], persisted via [PerformanceSettings]. */
enum class PerformanceOverride(val prefValue: String) {
    AUTO("auto"),
    FULL("full"),
    REDUCED("reduced");

    companion object {
        fun fromPrefValue(value: String?): PerformanceOverride =
            entries.firstOrNull { it.prefValue == value } ?: AUTO
    }
}

/** Persisted preference store for [PerformanceOverride]. */
object PerformanceSettings {
    private const val PREFS_NAME = "astral_ui_perf"
    private const val KEY_OVERRIDE = "perf_override"

    private val _override = MutableStateFlow(PerformanceOverride.AUTO)
    val override: StateFlow<PerformanceOverride> = _override.asStateFlow()

    @Volatile
    private var initialized = false
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            _override.value = PerformanceOverride.fromPrefValue(sp.getString(KEY_OVERRIDE, null))
            initialized = true
        }
    }

    fun setOverride(context: Context, override: PerformanceOverride) {
        if (!initialized) init(context)
        _override.value = override
        val sp = prefs ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_OVERRIDE, override.prefValue).apply()
    }
}

/** Current [PerformanceTier] provided at the root of the UI tree (see `ProvideLook`). */
val LocalPerformanceTier = staticCompositionLocalOf { PerformanceTier.HIGH }

/**
 * Computes and observes the active [PerformanceTier] from [PerformanceSettings],
 * [EnergySettings], device RAM/CPU count, thermal status, and Android power save mode.
 */
@Composable
fun rememberPerformanceTier(): PerformanceTier {
    val context = LocalContext.current
    remember(context) { PerformanceSettings.init(context) }

    val override by PerformanceSettings.override.collectAsState()
    val energy by EnergySettings.state.collectAsState()

    val (isLowRamDevice, cores) = remember(context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = am?.isLowRamDevice == true
        val cpuCores = Runtime.getRuntime().availableProcessors()
        lowRam to cpuCores
    }

    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }

    var thermalStatus by remember(powerManager) {
        mutableIntStateOf(
            runCatching { powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE }
                .getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        )
    }
    var isPowerSaveMode by remember(powerManager) {
        mutableStateOf(
            runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
        )
    }

    DisposableEffect(context, powerManager) {
        val appContext = context.applicationContext
        val thermalListener = PowerManager.OnThermalStatusChangedListener { status ->
            thermalStatus = status
        }
        runCatching { powerManager?.addThermalStatusListener(thermalListener) }

        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                isPowerSaveMode = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        val registered = runCatching {
            ContextCompat.registerReceiver(appContext, powerSaveReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess

        onDispose {
            runCatching { powerManager?.removeThermalStatusListener(thermalListener) }
            if (registered) {
                runCatching { appContext.unregisterReceiver(powerSaveReceiver) }
            }
        }
    }

    return when (override) {
        PerformanceOverride.FULL -> PerformanceTier.HIGH
        PerformanceOverride.REDUCED -> PerformanceTier.LOW
        PerformanceOverride.AUTO -> when {
            isLowRamDevice ||
                cores <= 4 ||
                thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE ||
                isPowerSaveMode -> PerformanceTier.LOW
            cores <= 6 ||
                thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE ||
                energy.policy.saverEnabled -> PerformanceTier.MEDIUM
            else -> PerformanceTier.HIGH
        }
    }
}
