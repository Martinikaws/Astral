package com.music.spotui.data.api

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistAddResultTest {
    @Test fun expiredOrUnderScopedSessionCanReconnect() {
        assertTrue(playlistAddPermissionFailure(401, null))
        assertTrue(playlistAddPermissionFailure(403, "The required scopes were not granted"))
        assertTrue(playlistAddPermissionFailure(null, "addToPlaylist: insufficient_scope"))
        assertTrue(playlistAddPermissionFailure(null, "addToPlaylist: Missing scope"))
    }

    @Test fun unrelatedRefusalsAndTransportErrorsStayGeneric() {
        assertFalse(playlistAddPermissionFailure(403, "Playlist belongs to another account"))
        assertFalse(playlistAddPermissionFailure(503, "Gateway unavailable"))
        assertFalse(playlistAddPermissionFailure(null, null))
    }
}
