package app.myspoti.engine.android

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioSink
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sound kept ahead in the AudioTrack: half a second to a second, whatever the phone's own minimum. */
@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PcmBufferTest {
    private val rate = 44_100
    private val frame = 4 // 16-bit stereo

    /** The buffer in ms for a phone whose minimum is [minMs]. */
    private fun bufferMs(minMs: Int): Int {
        val bytes = PcmBuffer.provider.getBufferSizeInBytes(
            rate * frame / 1000 * minMs, C.ENCODING_PCM_16BIT, DefaultAudioSink.OUTPUT_MODE_PCM, frame, rate, Format.NO_VALUE, 1.0)
        return Math.round(bytes * 1000.0 / (rate * frame)).toInt()
    }

    @Test fun aSmallMinimumStillKeepsHalfASecond() = assertEquals(500, bufferMs(20))

    @Test fun aLargeMinimumIsHeldToASecond() = assertEquals(1_000, bufferMs(400))
}
