package com.music.spotui.data.youtubelibrary

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class YouTubeConsentGateTest {
    @Test fun allConfigurationChecksAreNecessary() {
        val app = "app.astral.beta.dev"
        assertFalse(canOfferOfficialYouTube(null, app, true, true))
        assertFalse(canOfferOfficialYouTube("", app, true, true))
        assertFalse(canOfferOfficialYouTube("app.astral", app, true, true))
        assertFalse(canOfferOfficialYouTube(app, app, false, true))
        assertFalse(canOfferOfficialYouTube(app, app, true, false))
        assertTrue(canOfferOfficialYouTube(app, app, true, true))
    }

    @Test fun denialPartialScopeAndEmptyTokenCannotCreateBearer() {
        val gate = YouTubeConsentGate()
        val cancelled = gate.begin()
        gate.deny(cancelled)
        assertNull(gate.accept(cancelled, listOf(YOUTUBE_READONLY_SCOPE), "late"))
        val partial = gate.begin()
        assertNull(gate.accept(partial, listOf("email"), "partial"))
        assertNull(gate.accept(partial, listOf(YOUTUBE_READONLY_SCOPE), "same-generation"))
        assertNull(gate.accept(gate.begin(), listOf(YOUTUBE_READONLY_SCOPE), " "))
    }

    @Test fun onlyCurrentConsentCanFeedInMemoryTokenAndDisconnectInvalidatesIt() = runTest {
        val gate = YouTubeConsentGate()
        val stale = gate.begin()
        val current = gate.begin()
        assertNull(gate.accept(stale, listOf(YOUTUBE_READONLY_SCOPE), "old"))
        val bearer = requireNotNull(gate.accept(current, listOf(YOUTUBE_READONLY_SCOPE), "new"))
        assertEquals("new", bearer.accessToken())
        assertNull(gate.accept(current, listOf(YOUTUBE_READONLY_SCOPE), "double-result"))
        assertEquals("new", gate.invalidateAndTakeToken())
        assertNull(bearer.accessToken())
        assertNull(gate.invalidateAndTakeToken())
    }
}
