package com.music.spotui.di

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoloistRemoteTest {
    @Test fun playsOnlyWhenActiveDeviceIsOwnAndPlaying() {
        assertTrue(SoloistRemote.plays("a", "a", connected = true, active = true, paused = false))
        assertFalse(SoloistRemote.plays("b", "a", true, true, false))
        assertFalse(SoloistRemote.plays(null, "a", true, true, false))
        assertFalse(SoloistRemote.plays("a", "a", true, true, true))
        assertFalse(SoloistRemote.plays("a", "a", false, true, false))
        assertFalse(SoloistRemote.plays("", "", true, true, false))
    }

    @Test fun requiresRecentAdvancingHeadAndExactDeviceAndTrack() {
        val evidence = SoloistRemote.Progress()
        val a = SoloistRemote.Sample("device-a", "spotify:track:a", true, 100)
        evidence.observe(a, 0)
        assertFalse(evidence.confirms("device-a", "spotify:track:a", 0))
        evidence.observe(a.copy(bytesPlayed = 200), 25)
        assertTrue(evidence.confirms("device-a", "spotify:track:a", 25))
        assertFalse(evidence.confirms("device-b", "spotify:track:a", 25))
        assertFalse(evidence.confirms("device-a", "spotify:track:alias", 25))
        assertFalse(evidence.confirms("device-a", null, 25))
        evidence.observe(a.copy(bytesPlayed = 200), 1000)
        assertTrue(evidence.confirms("device-a", "spotify:track:a", 1024))
        assertFalse(evidence.confirms("device-a", "spotify:track:a", 1025))
    }

    @Test fun trackOrDeviceChangeCorkAndHeadResetInvalidateImmediately() {
        val evidence = SoloistRemote.Progress()
        val a = SoloistRemote.Sample("a", "spotify:track:a", true, 10)
        evidence.observe(a, 0)
        evidence.observe(a.copy(bytesPlayed = 20), 25)
        val b = a.copy(track = "spotify:track:b", bytesPlayed = 25)
        evidence.observe(b, 50)
        assertFalse(evidence.confirms("a", b.track, 50))
        evidence.observe(b.copy(bytesPlayed = 40), 75)
        assertTrue(evidence.confirms("a", b.track, 75))
        val moved = b.copy(device = "b", bytesPlayed = 45)
        evidence.observe(moved, 100)
        assertFalse(evidence.confirms("b", b.track, 100))
        evidence.observe(moved.copy(bytesPlayed = 50), 125)
        assertTrue(evidence.confirms("b", b.track, 125))
        evidence.observe(moved.copy(bytesPlayed = 0), 150)
        assertFalse(evidence.confirms("b", b.track, 150))
        evidence.observe(moved.copy(bytesPlayed = 5), 175)
        assertTrue(evidence.confirms("b", b.track, 175))
        evidence.observe(moved.copy(ready = false, bytesPlayed = 5), 200)
        assertFalse(evidence.confirms("b", b.track, 200))
        evidence.observe(moved.copy(bytesPlayed = 10), 225)
        assertFalse(evidence.confirms("b", b.track, 225))
    }

    @Test fun staleCloudPauseAndBufferAreIgnoredOnlyForConfirmedLocalOutput() {
        assertFalse(SoloistRemote.waiting(true, true, false, true, true))
        assertTrue(SoloistRemote.waiting(true, true, false, true, false))
        assertTrue(SoloistRemote.waiting(true, false, false, true, false))
        assertTrue(SoloistRemote.waiting(false, true, false, false, false))
        assertFalse(SoloistRemote.waiting(true, false, false, false, false))
        assertTrue(SoloistRemote.waiting(false, false, true, true, true))
    }

}
