package app.myspoti.engine.android

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider

/**
 * How much decoded sound every music player of the app keeps ahead in its AudioTrack: half a second
 * at least, a second at most (Media3 keeps a quarter by default). The player's thread feeds the
 * track; with the screen off it runs on slow cores and is woken late, and when the screen comes on
 * the lock screen takes the CPU all at once. A quarter of a second can run dry in either, heard as
 * crackles. One value for all: the engine's player was left on the default when the local one was
 * given more. The cost is latency, which music does not need low.
 */
@OptIn(UnstableApi::class)
object PcmBuffer {
    val provider: DefaultAudioTrackBufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
        .setMinPcmBufferDurationUs(500_000)
        .setMaxPcmBufferDurationUs(1_000_000)
        .build()
}
