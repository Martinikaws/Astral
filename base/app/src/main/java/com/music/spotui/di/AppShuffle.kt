package com.music.spotui.di

import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import app.myspoti.engine.R
import com.music.spotui.data.preferences.AppShufflePref
import com.music.spotui.ui.screens.SmartShuffle

/** Regular Astral shuffle owns an explicit playlist start, never the active transport. */
object AppShuffle {
    private val request = mutableStateOf(NextShuffle())
    private var confirmed: ConfirmedCustomShuffle? = null
    private var legacySmartExit = false

    private fun usable(uri: String): Boolean =
        AppShufflePref.on && !legacySmartExit && (uri.startsWith("spotify:playlist:") ||
            uri.startsWith("spotify:album:") || uri.contains(":collection")) &&
            SmartShuffle.on.value != uri && SongPlayer.activeDevice.value == null &&
            !LocalPlayer.active.value && !SongPlayer.hasMixedQueue

    fun canDefer(): Boolean = usable(SongPlayer.nowPlaying.value.contextUri)

    fun controlOn(fallback: Boolean): Boolean = if (canDefer()) request.value.desired ?: fallback else fallback

    fun forStart(uri: String, fallback: Boolean): Boolean = if (usable(uri)) request.value.desired ?: fallback else fallback

    fun toggle(on: Boolean): Boolean {
        if (!canDefer()) return false
        request.value = request.value.choose(on)
        Toast.makeText(Graph.app, if (on) R.string.normal_shuffle_next_start_on else R.string.normal_shuffle_next_start_off,
            Toast.LENGTH_SHORT).show()
        return true
    }

    /** A shuffle-and-play button is itself an explicit start, not a mid-track toggle. */
    fun chooseForStart(uri: String): Boolean {
        if (!usable(uri)) return false
        request.value = request.value.choose(true)
        return true
    }

    internal fun captureStart(uri: String): NextShuffle? = request.value.takeIf { usable(uri) && it.desired != null }

    internal fun prepare(pick: PlaylistStart, intent: NextShuffle?): PlaylistStart {
        if (intent == null || !usable(pick.identity.uri) || intent.confirmationEpoch != request.value.confirmationEpoch) return pick
        val prepared = intent.prepare(pick)
        if (prepared === pick && intent.desired == true) Toast.makeText(Graph.app, R.string.normal_shuffle_next_start_unavailable, Toast.LENGTH_SHORT).show()
        return prepared
    }

    internal fun completed(pick: PlaylistStart, matched: Boolean): Boolean {
        val mode = pick.customShuffle ?: run {
            if (matched) confirmed = null
            return false
        }
        if (!request.value.accepts(mode)) return false
        // New intent is kept for the next start even when an already-dispatched pick lands.
        confirmed = if (matched && mode.enabled && pick.order != null)
            ConfirmedCustomShuffle(pick.identity.uri, pick.order, mode.plainOrder) else null
        return matched && mode.enabled
    }

    internal fun smartEntered() {
        request.value = request.value.invalidateConfirmation()
        confirmed = null
    }

    internal fun withoutDeferral(block: () -> Unit) {
        val before = legacySmartExit
        legacySmartExit = true
        try { block() } finally { legacySmartExit = before }
    }

    internal fun onPage(contextUri: String, shuffle: Boolean): Boolean {
        val settled = confirmed ?: return false
        if (!AppShufflePref.on || settled.uri != contextUri || SmartShuffle.on.value == contextUri || shuffle) {
            confirmed = null
            return false
        }
        return true
    }

    internal fun unshuffled(uri: String, sent: List<String>?): List<String>? {
        val known = confirmed ?: return sent
        return known.plainOrderFor(uri, sent)
    }

    internal fun hasConfirmed(uri: String): Boolean = confirmed?.uri == uri

    internal fun acceptedOtherStart(uri: String?, sent: List<String>?, explicitPlaylist: Boolean) {
        if (explicitPlaylist || confirmed?.deals(uri, sent) == false) confirmed = null
    }

    fun forget() {
        request.value = request.value.invalidateConfirmation().copy(desired = null)
        confirmed = null
    }
}

internal data class ConfirmedCustomShuffle(val uri: String, val dealt: List<String>, val plain: List<String>?) {
    fun deals(context: String?, sent: List<String>?) = context == uri && sent == dealt
    fun plainOrderFor(context: String?, sent: List<String>?): List<String>? = if (deals(context, sent)) plain else sent
}

internal data class CustomShuffleStart(val enabled: Boolean, val plainOrder: List<String>?, val confirmationEpoch: Long)

/** No callbacks or transport hooks: flag changes can only affect the next explicit start. */
internal data class NextShuffle(val desired: Boolean? = null, val confirmationEpoch: Long = 0L) {
    fun choose(on: Boolean) = copy(desired = on)
    fun invalidateConfirmation() = copy(confirmationEpoch = confirmationEpoch + 1)
    fun accepts(start: CustomShuffleStart) = start.confirmationEpoch == confirmationEpoch

    fun prepare(pick: PlaylistStart, shuffle: (List<Int>) -> List<Int> = { it.shuffled() }): PlaylistStart {
        val enabled = desired ?: return pick
        if (!pick.complete) return pick
        return pick.withCustomShuffle(enabled, confirmationEpoch, shuffle)
    }
}
