package com.music.spotui.di

import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.preferences.LastSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MixedPlaybackQueueTest {
    private val videoId = "abcdefghijk"
    private val spotifyId = "3n3Ppam7vgaVa1iaRUc9Lp"
    private val otherSpotifyId = "0123456789ABCDEFGHIJKL"
    private val spotify = song("spotify:track:$spotifyId|Song Artist", spotifyId)
    private val youtube = song("youtube:$videoId")
    private val nextSpotify = song("spotify:track:$otherSpotifyId", otherSpotifyId)

    @Test fun onlyProviderQualifiedIdsRouteToTheirOwnPlayer() {
        assertEquals(PlaybackRoute.Spotify(spotifyId), PlaybackRoute.from(spotify.url))
        assertEquals(PlaybackRoute.YouTube(videoId), PlaybackRoute.from(youtube.url))
        assertEquals("https://www.youtube.com/watch?v=$videoId", PlaybackRoute.YouTube(videoId).watchUrl)
        assertEquals(PlaybackRoute.YouTube(videoId), PlaybackRoute.forSong(youtube.copy(spotifyTrackId = spotifyId)))
        assertNull(PlaybackRoute.from(videoId))
        assertNull(PlaybackRoute.from("spotify:track:$videoId"))
        assertNull(PlaybackRoute.from("spotify:track:youtube:$videoId"))
        assertNull(PlaybackRoute.from("youtube:$spotifyId"))
        assertNull(PlaybackRoute.from("youtube:$videoId?other"))
    }

    @Test fun mixedQueueSelectsAcrossProvidersInBothDirections() {
        val queue = MixedPlaybackQueue(listOf(spotify, youtube, nextSpotify), 0)
        assertEquals(PlaybackRoute.Spotify(spotifyId), queue.current.route)
        assertTrue(queue.select(queue.upcoming.first().uid))
        assertEquals(PlaybackRoute.YouTube(videoId), queue.current.route)
        assertTrue(queue.select(queue.upcoming.first().uid))
        assertEquals(PlaybackRoute.Spotify(otherSpotifyId), queue.current.route)
        assertTrue(queue.select(requireNotNull(queue.previous).uid))
        assertEquals(PlaybackRoute.YouTube(videoId), queue.current.route)
        assertTrue(queue.select(requireNotNull(queue.previous).uid))
        assertEquals(PlaybackRoute.Spotify(spotifyId), queue.current.route)
    }

    @Test fun mixedPlaylistStartPreservesASelectedDuplicateOccurrence() {
        val songs = listOf(spotify, youtube, spotify.copy(rowUid = "later"), nextSpotify)
        val route = PlaybackRoute.forSong(spotify)
        val selection = mixedStartIndex(songs, route, preferredIndex = 2)
        assertEquals(2, selection)
        assertEquals("later", MixedPlaybackQueue(songs, selection).current.song.rowUid)
        assertEquals(0, mixedStartIndex(songs, route, preferredIndex = 1))
    }

    @Test fun queueRoundTripPreservesCurrentYouTubeItemAndSpotifyNeighbours() {
        val queue = MixedPlaybackQueue(listOf(spotify, youtube), 1)
        assertEquals(1, queue.enqueue(listOf(nextSpotify), next = true))
        val (rows, index) = queue.snapshot(LastSession.MAX_QUEUE)
        val restoredSongs = LastSession.decodeQueue(LastSession.encodeQueue(rows.map { it.song }))
        val queuedIndices = rows.indices.filter { rows[it].queued }.toSet()
        val restored = MixedPlaybackQueue(restoredSongs, index, queuedIndices)

        assertEquals(PlaybackRoute.YouTube(videoId), restored.current.route)
        assertEquals(PlaybackRoute.Spotify(spotifyId), restored.previous?.route)
        assertEquals(PlaybackRoute.Spotify(otherSpotifyId), restored.upcoming.single().route)
        assertTrue(restored.upcoming.single().queued)
    }

    private fun song(url: String, trackId: String = "") =
        SongsModel(url.hashCode(), "Song", "", "Artist", "", url, spotifyTrackId = trackId, durationMs = 180_000)
}
