package com.music.spotui.data.youtubelibrary

import com.music.spotui.data.entity.PlaybackRoute

internal class YouTubeLibraryRepository(private val api: YouTubeLibraryApi, private val maxPages: Int = 100) {
    suspend fun owned(bearer: YouTubeLibraryBearer): OwnedYouTubeLibrary {
        val rows = pages { api.playlists(bearer, it) }.mapNotNull { item ->
            val id = OwnedYouTubePlaylistId.parse(item.id) ?: return@mapNotNull null
            OwnedYouTubePlaylist(id, item.snippet?.title?.takeIf(String::isNotBlank),
                item.contentDetails?.itemCount?.takeIf { it >= 0 })
        }.distinctBy { it.id }
        return OwnedYouTubeLibrary(rows)
    }

    suspend fun items(bearer: YouTubeLibraryBearer, playlist: OwnedYouTubePlaylistId): List<OwnedYouTubePlaylistItem> =
        pages { api.items(bearer, playlist, it) }.mapNotNull { item ->
            // Provider occurrence IDs are opaque and never interpolated into requests.
            val id = item.id?.takeIf { it.isNotBlank() && it.length <= 256 && it.none(Char::isISOControl) }
                ?: return@mapNotNull null
            val snippet = item.snippet ?: return@mapNotNull null
            if (snippet.playlistId != playlist.value) return@mapNotNull null
            val position = snippet.position?.takeIf { it >= 0 } ?: return@mapNotNull null
            val route = item.contentDetails?.videoId?.let { PlaybackRoute.from("youtube:$it") as? PlaybackRoute.YouTube }
            OwnedYouTubePlaylistItem(id, position, snippet.title?.takeIf(String::isNotBlank), route)
        }.distinctBy { it.occurrenceId }.sortedBy { it.position }

    private suspend fun <T> pages(read: suspend (String?) -> YouTubeLibraryPage<T>): List<T> {
        val collected = mutableListOf<T>()
        val seen = mutableSetOf<String>()
        var cursor: String? = null
        repeat(maxPages) {
            val page = read(cursor)
            collected += page.items
            val next = page.nextPageToken?.takeIf(String::isNotBlank) ?: return collected
            if (next.length > 1024 || !seen.add(next)) throw YouTubeLibraryException(YouTubeLibraryFailure.INVALID_RESPONSE)
            cursor = next
        }
        throw YouTubeLibraryException(YouTubeLibraryFailure.TOO_MANY_PAGES)
    }

}
