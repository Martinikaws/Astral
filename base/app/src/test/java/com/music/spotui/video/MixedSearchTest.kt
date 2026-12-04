package com.music.spotui.video

import com.music.spotui.data.entity.SongsModel
import org.junit.Assert.assertEquals
import org.junit.Test

class MixedSearchTest {
    @Test fun matchingRecordingKeepsSpotifyAndPrefersMusicSongAmongYouTubeResults() {
        val spotify = track("spotify:track:3n3Ppam7vgaVa1iaRUc9Lp", "Déjà Vu (feat. Jay-Z)", "Beyoncé, Jay-Z", 211_250)
        val duplicate = track("youtube:abcdefghijk", "Deja Vu (Official Audio)", "Beyonce - Topic", 212_000)
        val musicSong = track("youtube:0123456789A", "Sweet Dreams", "Beyoncé", 208_000)
        val video = track("youtube:0123456789B", "Sweet Dreams [Official Music Video]", "BeyonceVEVO", 209_000)

        assertEquals(listOf(musicSong), MixedSearch.exclusiveSongs(listOf(spotify), listOf(duplicate, musicSong, video, musicSong)))
    }

    @Test fun distinctVersionsArtistsAndLengthsRemain() {
        val original = track("spotify:track:3n3Ppam7vgaVa1iaRUc9Lp", "Song", "Artist", 180_000)
        val candidates = listOf(
            track("youtube:0123456789A", "Song (Remix)", "Artist", 180_000),
            track("youtube:0123456789B", "Song - Live", "Artist", 180_000),
            track("youtube:0123456789C", "Song (Radio Edit)", "Artist", 180_000),
            track("youtube:0123456789D", "Song", "Other Artist", 180_000),
            track("youtube:0123456789E", "Song", "Artist", 188_000),
        )

        assertEquals(candidates, MixedSearch.exclusiveSongs(listOf(original), candidates))
        assertEquals(candidates, MixedSearch.exclusiveSongs(emptyList(), candidates))
    }

    @Test fun unknownDurationDoesNotSuppressAnUnverifiedMatch() {
        val spotify = track("spotify:track:3n3Ppam7vgaVa1iaRUc9Lp", "Song", "Artist", 0)
        val youtube = track("youtube:0123456789A", "Song", "Artist", 180_000)
        assertEquals(listOf(youtube), MixedSearch.exclusiveSongs(listOf(spotify), listOf(youtube)))
    }

    private fun track(url: String, title: String, artist: String, duration: Int) =
        SongsModel(url.hashCode(), title, "", artist, "", url, durationMs = duration)
}
