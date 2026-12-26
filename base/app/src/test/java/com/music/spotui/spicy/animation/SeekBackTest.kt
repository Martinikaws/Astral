// Adapted from Spicy Lyrics Mobile (https://github.com/spicylyrics/mobile, app/src/test/java/com/tx24/spicyplayer/lyrics/spicy/animation/SeekBackTest.kt) by TheX24 and contributors, AGPL-3.0. Modified for Astral.
package com.music.spotui.spicy.animation

import androidx.compose.runtime.MonotonicFrameClock
import com.music.spotui.spicy.models.Line
import com.music.spotui.spicy.models.Word
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekBackTest {
    private fun line(start: Long) = Line(listOf(Word("a", start, start + 500), Word("b", start + 500, start + 1000)), start)

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun backwardSeekRestoresUnsungState() = runTest {
        val lines = List(4) { line(it * 1000L) }
        val animationJob = Job(backgroundScope.coroutineContext[Job])
        val frameClock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                delay(16)
                return onFrame(testScheduler.currentTime * 1_000_000L)
            }
        }
        try {
            val animator = LyricsAnimator(CoroutineScope(backgroundScope.coroutineContext + animationJob + frameClock))
            var t = 0L
            while (t <= 4500) {
                animator.animate(lines, t, 0.016f)
                t += 16
                advanceTimeBy(16)
            }
            // Seek back to the first line and let a second pass.
            var last = emptyList<LineAnimState>()
            t = 100
            repeat(60) {
                last = animator.animate(lines, t, 0.016f)
                t += 16
                advanceTimeBy(16)
            }
            last.drop(2).forEachIndexed { i, state ->
                assertEquals("line " + (i + 2) + " word states", ElementState.NotSung, state.wordStates.first().state)
                assertEquals("line " + (i + 2) + " gradient", -20f, state.wordStates.first().gradientPosition, 0.01f)
            }
        } finally {
            animationJob.cancelAndJoin()
            assertTrue("animation coroutines must not leak into another test", animationJob.children.none())
        }
    }
}