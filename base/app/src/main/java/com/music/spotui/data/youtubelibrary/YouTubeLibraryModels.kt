package com.music.spotui.data.youtubelibrary

import com.music.spotui.data.entity.LibraryPlaylistKey
import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.data.entity.PlaylistProvider

@JvmInline
internal value class OwnedYouTubePlaylistId private constructor(val value: String) {
    companion object {
        private val valid = Regex("[A-Za-z0-9_-]{2,128}")
        fun parse(value: String?) = value?.takeIf(valid::matches)?.let(::OwnedYouTubePlaylistId)
    }
}

internal data class OwnedYouTubePlaylist(
    val id: OwnedYouTubePlaylistId,
    val title: String?,
    val itemCount: Int?,
) {
    val key get() = LibraryPlaylistKey(PlaylistProvider.YOUTUBE_MUSIC, id.value)
}

internal data class OwnedYouTubePlaylistItem(
    val occurrenceId: String,
    val position: Int,
    val title: String?,
    val route: PlaybackRoute.YouTube?,
)

/** Owned custom playlists from YouTube Data API, not the YouTube Music library. */
internal data class OwnedYouTubeLibrary(val playlists: List<OwnedYouTubePlaylist>)

/** Supplied only by an explicitly authorized integration. Never persist or print access tokens. */
internal fun interface YouTubeLibraryBearer {
    suspend fun accessToken(): String?
}

internal enum class YouTubeLibraryFailure {
    AUTH_REQUIRED, FORBIDDEN, NOT_FOUND, QUOTA, UNAVAILABLE, INVALID_RESPONSE, TOO_MANY_PAGES,
}

internal class YouTubeLibraryException(val failure: YouTubeLibraryFailure) : Exception(failure.name)
