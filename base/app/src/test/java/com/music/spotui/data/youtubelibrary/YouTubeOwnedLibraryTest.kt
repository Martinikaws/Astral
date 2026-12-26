package com.music.spotui.data.youtubelibrary

import com.music.spotui.data.entity.LibrarySource
import com.music.spotui.data.entity.LibraryVisibility
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YouTubeOwnedLibraryTest {
    private val authorized = YouTubeLibraryBearer { "test.oauth-token_A" }
    private fun repository(get: YouTubeLibraryGet) = YouTubeLibraryRepository(YouTubeLibraryApi(get))
    private fun playlist(id: String = "PLone", title: String = "First") =
        """{"id":"$id","snippet":{"title":"$title"},"contentDetails":{"itemCount":3}}"""
    private fun item(id: String, position: Int, videoId: String, playlist: String = "PLone") =
        """{"id":"$id","snippet":{"playlistId":"$playlist","position":$position,"title":"Track $position"},"contentDetails":{"videoId":"$videoId"}}"""
    private fun success(vararg rows: String, next: String? = null): YouTubeLibraryResponse {
        val nextField = next?.let { ",\"nextPageToken\":\"$it\"" }.orEmpty()
        return YouTubeLibraryResponse(200, "{\"items\":[${rows.joinToString()}]$nextField}")
    }

    @Test fun ownedPagesUseOnlyOfficialFixedHostAndReadOnlyOwnedQuery() = runTest {
        val requests = mutableListOf<YouTubeLibraryRequest>()
        val repo = repository { req ->
            requests += req
            if (requests.size == 1) success(playlist(), next = "more/&=")
            else success(playlist("PLtwo", "Second"))
        }
        val library = repo.owned(authorized)
        assertEquals(listOf("PLone", "PLtwo"), library.playlists.map { it.id.value })
        assertEquals(2, requests.size)
        requests.forEach {
            assertEquals("youtube.googleapis.com", it.uri.host)
            assertEquals("https", it.uri.scheme)
            assertEquals("/youtube/v3/playlists", it.uri.path)
            assertTrue(it.uri.rawQuery.contains("mine=true"))
            assertTrue(it.uri.rawQuery.contains("maxResults=50"))
            assertEquals("Bearer test.oauth-token_A", it.authorization)
            assertFalse(it.uri.toString().contains("test.oauth-token"))
            assertFalse(it.toString().contains("test.oauth-token"))
        }
        assertTrue(requests.last().uri.rawQuery.contains("pageToken=more%2F%26%3D"))
    }

    @Test fun playlistItemsPreserveOrderedOccurrencesAndSkipCrossPlaylistRows() = runTest {
        var index = 0
        val repo = repository { req ->
            assertEquals("/youtube/v3/playlistItems", req.uri.path)
            assertTrue(req.uri.rawQuery.contains("playlistId=PLone"))
            if (index++ == 0) success(item("occ3", 2, "123456789ab"), next = "p2")
            else success(
                item("occ1", 0, "123456789ab"),
                item("occ2", 1, "not-valid"),
                item("wrong", 3, "123456789ab", playlist = "PLtwo"),
            )
        }
        val items = repo.items(authorized, requireNotNull(OwnedYouTubePlaylistId.parse("PLone")))
        assertEquals(listOf("occ1", "occ2", "occ3"), items.map { it.occurrenceId })
        assertEquals(listOf(0, 1, 2), items.map { it.position })
        assertEquals(items.first().route, items.last().route)
        assertNull(items[1].route)
        assertNull(OwnedYouTubePlaylistId.parse("PLone&mine=true"))
    }

    @Test fun missingOrUnsafeBearerNeverCallsTransportAndQuotaIsTyped() = runTest {
        val offline = repository { error("No request allowed") }
        expect(YouTubeLibraryFailure.AUTH_REQUIRED) { offline.owned { null } }
        expect(YouTubeLibraryFailure.AUTH_REQUIRED) { offline.owned { "token\nHeader: value" } }
        val quota = repository { YouTubeLibraryResponse(403,
            """{"error":{"errors":[{"reason":"quotaExceeded"}]}}""") }
        expect(YouTubeLibraryFailure.QUOTA) { quota.owned(authorized) }
        val loop = repository { success(playlist(), next = "repeat") }
        expect(YouTubeLibraryFailure.INVALID_RESPONSE) { loop.owned(authorized) }
    }

    @Test fun setupShelfIsOnlyRoutedForYouTubeAndDoesNotFilterLocalFiles() {
        assertNull(unconfiguredOwnedYouTubeShelfState(LibrarySource.SPOTIFY))
        assertNull(unconfiguredOwnedYouTubeShelfState(LibrarySource.BOTH))
        assertEquals(YouTubeLibraryState.SetupRequired, unconfiguredOwnedYouTubeShelfState(LibrarySource.YOUTUBE_MUSIC))
        val local = com.music.spotui.data.entity.LibraryPlaylistKey(com.music.spotui.data.entity.PlaylistProvider.LOCAL, "local-list")
        LibrarySource.entries.forEach { assertTrue(LibraryVisibility(source = it).shows(local)) }
    }

    @Test fun noConfiguredProviderIsInertAndRealSourceIsNotMerged() = runTest {
        val controller = YouTubeLibraryController(null, backgroundScope)
        controller.connect { error("No auth called without configured provider") }
        assertEquals(YouTubeLibraryState.SetupRequired, controller.library.value)
        val library = repository { success(playlist()) }.owned(authorized)
        val row = library.playlists.single()
        assertTrue(library.visibleOwnedPlaylists(LibraryVisibility(source = LibrarySource.BOTH)).isEmpty())
        assertTrue(library.visibleOwnedPlaylists(LibraryVisibility(source = LibrarySource.SPOTIFY)).isEmpty())
        val youtubeOnly = LibraryVisibility(source = LibrarySource.YOUTUBE_MUSIC)
        assertEquals(listOf(row), library.visibleOwnedPlaylists(youtubeOnly))
        assertTrue(library.visibleOwnedPlaylists(youtubeOnly.withHidden(row.key, true)).isEmpty())
    }

    @Test fun aLateResponseFromThePreviousAccountCannotReplaceCurrentData() = runTest {
        val delayed = CompletableDeferred<YouTubeLibraryResponse>()
        val repo = repository { req ->
            if (req.authorization.endsWith("old")) withContext(NonCancellable) { delayed.await() }
            else success(playlist("PLnew", "New"))
        }
        val controller = YouTubeLibraryController(repo, backgroundScope)
        controller.connect { "old" }
        runCurrent()
        controller.connect { "new" }
        runCurrent()
        delayed.complete(success(playlist("PLold", "Old")))
        runCurrent()
        val live = controller.library.value as YouTubeLibraryState.Ready
        assertEquals("PLnew", live.library.playlists.single().id.value)
        controller.disconnect()
        assertEquals(YouTubeLibraryState.Disconnected, controller.library.value)
        assertEquals(YouTubePlaylistState.Closed, controller.detail.value)
    }

    @Test fun authFailureInDetailClearsOwnedDataAndDisallowsUnknownPlaylistOpen() = runTest {
        var itemRequests = 0
        val repo = repository { req ->
            if (req.uri.path.endsWith("/playlistItems")) {
                itemRequests++
                YouTubeLibraryResponse(401, "")
            } else success(playlist())
        }
        val controller = YouTubeLibraryController(repo, backgroundScope)
        controller.connect(authorized)
        runCurrent()
        controller.openPlaylist(requireNotNull(OwnedYouTubePlaylistId.parse("PLforeign")))
        runCurrent()
        assertEquals(0, itemRequests)
        controller.openPlaylist(requireNotNull(OwnedYouTubePlaylistId.parse("PLone")))
        runCurrent()
        assertEquals(1, itemRequests)
        assertEquals(YouTubeLibraryState.Failed(YouTubeLibraryFailure.AUTH_REQUIRED), controller.library.value)
        assertEquals(YouTubePlaylistState.Closed, controller.detail.value)
    }

    private suspend fun expect(failure: YouTubeLibraryFailure, action: suspend () -> Unit) {
        try {
            action()
            fail("Expected $failure")
        } catch (e: YouTubeLibraryException) {
            assertEquals(failure, e.failure)
        }
    }
}
