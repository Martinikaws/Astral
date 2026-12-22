package com.music.spotui.data.entity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcePreferencesTest {
    @Test fun providerRestrictionsNeverSubstituteTracks() {
        val spotify = PlaybackRoute.Spotify("0123456789ABCDEFGHIJKL")
        val youtube = PlaybackRoute.YouTube("123456789ab")
        assertEquals(SourceDecision.EXISTING_PLAYBACK, PlaybackSource.FOLLOW_TRACK.decision(spotify))
        assertEquals(SourceDecision.EXPLICIT_YOUTUBE_HANDOFF, PlaybackSource.FOLLOW_TRACK.decision(youtube))
        assertEquals(SourceDecision.EXPLICIT_YOUTUBE_HANDOFF, PlaybackSource.YOUTUBE_MUSIC.decision(youtube))
        assertEquals(SourceDecision.UNAVAILABLE, PlaybackSource.YOUTUBE_MUSIC.decision(spotify))
        assertEquals(SourceDecision.UNAVAILABLE, PlaybackSource.SPOTIFY.decision(youtube))
        PlaybackSource.entries.forEach { assertEquals(SourceDecision.EXISTING_PLAYBACK, it.decision(null)) }
    }

    @Test fun libraryFiltersAreIndependentAndHiddenEntriesAreRestorable() {
        val spotify = LibraryPlaylistKey(PlaylistProvider.SPOTIFY, "same")
        val youtube = LibraryPlaylistKey(PlaylistProvider.YOUTUBE_MUSIC, "same")
        val local = LibraryPlaylistKey(PlaylistProvider.LOCAL, "same")
        val both = LibraryVisibility().withHidden(spotify, true)
        assertFalse(both.shows(spotify))
        assertTrue(both.shows(youtube))
        assertTrue(both.shows(local))
        assertFalse(both.copy(source = LibrarySource.SPOTIFY).shows(youtube))
        assertTrue(both.copy(source = LibrarySource.YOUTUBE_MUSIC).shows(youtube))
        assertTrue(both.withHidden(spotify, false).shows(spotify))
        assertFalse(both.copy(source = LibrarySource.YOUTUBE_MUSIC).withHidden(spotify, false).shows(spotify))
    }

    @Test fun officialUrlsCarryTheSameValidatedVideoAndDisableAutoplay() {
        val links = YouTubePlayerLinks.from(PlaybackRoute.YouTube("123456789ab"))!!
        assertEquals("https://www.youtube.com/embed/123456789ab?autoplay=0&playsinline=1", links.embed)
        assertEquals("https://music.youtube.com/watch?v=123456789ab", links.music)
        assertEquals(null, YouTubePlayerLinks.from(PlaybackRoute.YouTube("../untrusted")))
    }

    @Test fun embeddedNavigationRequiresUserGestureAndAnExactHttpsHost() {
        assertTrue(YouTubePlayerLinks.allowsNavigation("https", "www.youtube.com", true))
        assertFalse(YouTubePlayerLinks.allowsNavigation("https", "www.youtube.com", false))
        assertFalse(YouTubePlayerLinks.allowsNavigation("http", "www.youtube.com", true))
        assertFalse(YouTubePlayerLinks.allowsNavigation("https", "www.youtube.com.example.org", true))
        assertFalse(YouTubePlayerLinks.allowsNavigation("https", null, true))
    }

    @Test fun delayedSpotifyStartPreventsAnotherPlayerFromOpening() {
        assertEquals(HandoffReadiness.WAIT, handoffReadiness(pendingStart = true, audibleOrBuffering = false))
        assertEquals(HandoffReadiness.WAIT, handoffReadiness(pendingStart = true, audibleOrBuffering = true))
        assertEquals(HandoffReadiness.WAIT, handoffReadiness(pendingStart = false, audibleOrBuffering = true))
        assertEquals(HandoffReadiness.READY, handoffReadiness(pendingStart = false, audibleOrBuffering = false))
    }

    @Test fun youtubeOnlyCanShowLocalLibraryWhileSpotifyIsLoadingOrUnavailable() {
        val scope = LibraryVisibility(source = LibrarySource.YOUTUBE_MUSIC)
        val loading = com.music.spotui.data.api.Response.Loading<List<LibraryEntry>>()
        val error = com.music.spotui.data.api.Response.Error<List<LibraryEntry>>("Offline")
        for (response in listOf(loading, error)) {
            val visible = com.music.spotui.ui.components.visibleProviderLibrary(response, scope)
            assertTrue(visible is com.music.spotui.data.api.Response.Success && visible.data.isEmpty())
            assertEquals(response, com.music.spotui.ui.components.visibleProviderLibrary(response, LibraryVisibility()))
        }
    }

    @Test fun unrecognizedStoredValuesHaveStableDefaults() {
        assertEquals(PlaybackSource.FOLLOW_TRACK, PlaybackSource.fromKey(null))
        assertEquals(PlaybackSource.FOLLOW_TRACK, PlaybackSource.fromKey("old"))
        assertEquals(LibrarySource.BOTH, LibrarySource.fromKey(null))
        assertEquals(LibrarySource.BOTH, LibrarySource.fromKey("old"))
    }
    @Test fun onlyExplicitSingleVideoHttpsLinksBecomePlaybackKeys() {
        val id = "abcdefghijk"
        val valid = listOf(
            "https://youtube.com/watch?v=$id",
            "https://www.youtube.com/watch?feature=share&v=$id",
            "https://m.youtube.com/watch?v=$id&t=30",
            "https://music.youtube.com:443/watch?v=$id",
            "https://youtu.be/$id?si=example",
        )
        valid.forEach { link -> org.junit.Assert.assertEquals(link, PlaybackRoute.YouTube(id), YouTubePlayerLinks.parseVideoLink(link)) }

        val invalid = listOf(
            "http://youtube.com/watch?v=$id", "https://youtube.com.evil.example/watch?v=$id",
            "https://youtube.com@evil.example/watch?v=$id", "https://name@youtube.com/watch?v=$id",
            "https://youtube.com:444/watch?v=$id", "https://youtube.com:/watch?v=$id",
            "https://youtu.be/$id/more", "https://youtu.be/$id?v=$id", "https://youtu.be/",
            "https://youtube.com/watch?v=$id&v=$id", "https://youtube.com/watch?v=$id&%76=$id",
            "https://youtube.com/playlist?list=PLabc", "https://youtube.com/watch?list=PLabc",
            "https://youtube.com/watch?v=another", "https://youtube.com/watch?v=bad space!",
            "youtube:$id", id,
        )
        invalid.forEach { link -> org.junit.Assert.assertNull(link, YouTubePlayerLinks.parseVideoLink(link)) }
    }

    @Test fun ambiguousSpotifyContextRequestsCannotRunInYouTubeOnlyMode() {
        org.junit.Assert.assertEquals(SourceDecision.UNAVAILABLE,
            PlaybackSource.YOUTUBE_MUSIC.decisionForRequest("unknown", "spotify:playlist:fixture"))
        org.junit.Assert.assertEquals(SourceDecision.EXISTING_PLAYBACK,
            PlaybackSource.YOUTUBE_MUSIC.decisionForRequest("file:///local"))
    }

}
