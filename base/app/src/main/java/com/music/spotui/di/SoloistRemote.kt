package com.music.spotui.di

/** Soloist runs inside this app: when it is the active Connect device, its own report of playing beats the account's cluster state, which lags it. */
internal object SoloistRemote {
    fun plays(activeId: String?, ownId: String, connected: Boolean, active: Boolean, paused: Boolean): Boolean =
        activeId != null && ownId.isNotBlank() && activeId == ownId && connected && active && !paused

    fun waiting(providerPaused: Boolean, providerBuffering: Boolean, soundStalled: Boolean,
                playing: Boolean, soloistAdvancing: Boolean): Boolean =
        soundStalled || (!soloistAdvancing && (providerBuffering || (playing && providerPaused)))

    data class Sample(val device: String, val track: String, val ready: Boolean, val bytesPlayed: Long)

    /** Main-thread evidence. A new track, reset head, disconnect or cork requires new progress. */
    class Progress(private val lifetimeMs: Long = 1_000) {
        private var previous: Sample? = null
        private var lastAdvanceAt: Long? = null

        fun observe(sample: Sample, nowMs: Long) {
            val before = previous
            if (!sample.ready || sample.device.isBlank() || sample.track.isBlank() ||
                before == null || !before.ready || before.device != sample.device || before.track != sample.track ||
                sample.bytesPlayed < before.bytesPlayed) {
                lastAdvanceAt = null
            } else if (sample.bytesPlayed > before.bytesPlayed) {
                lastAdvanceAt = nowMs
            }
            previous = sample
        }

        fun remainingMs(nowMs: Long): Long =
            lastAdvanceAt?.let { (lifetimeMs - (nowMs - it)).coerceAtLeast(0) } ?: 0

        fun confirms(selectedDevice: String?, providerTrack: String?, nowMs: Long): Boolean =
            previous?.let { it.ready && it.device == selectedDevice && it.track == providerTrack } == true &&
                remainingMs(nowMs) > 0
    }

}
