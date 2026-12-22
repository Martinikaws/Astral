package com.music.spotui.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myspoti.engine.R
import com.music.spotui.data.entity.LibrarySource
import com.music.spotui.data.entity.LibraryVisibility
import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.data.youtubelibrary.OwnedYouTubePlaylistId
import com.music.spotui.data.youtubelibrary.YouTubeLibraryFailure
import com.music.spotui.data.youtubelibrary.YouTubeLibraryState
import com.music.spotui.data.youtubelibrary.YouTubePlaylistState
import com.music.spotui.data.youtubelibrary.visibleOwnedPlaylists

@Composable
internal fun UnconfiguredYouTubeOwnedLibraryConnector(visibility: LibraryVisibility) {
    val setup = com.music.spotui.data.youtubelibrary.unconfiguredOwnedYouTubeShelfState(visibility.source) ?: return
    YouTubeOwnedPlaylistShelf(
        state = setup,
        detail = YouTubePlaylistState.Closed,
        visibility = visibility,
        onOpenPlaylist = {},
        onClosePlaylist = {},
        onOpenVideo = {},
    )
}

/**
 * Standalone read-only surface. The host supplies scrolling and approved YouTube branding;
 * no actual content is displayed otherwise. Spotify/Both are intentionally untouched.
 */
@Composable
internal fun YouTubeOwnedPlaylistShelf(
    state: YouTubeLibraryState,
    detail: YouTubePlaylistState,
    visibility: LibraryVisibility,
    onOpenPlaylist: (OwnedYouTubePlaylistId) -> Unit,
    onClosePlaylist: () -> Unit,
    onOpenVideo: (PlaybackRoute.YouTube) -> Unit,
    onAuthorize: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    youtubeAttribution: (@Composable () -> Unit)? = null,
) {
    if (visibility.source != LibrarySource.YOUTUBE_MUSIC) return
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.official_youtube_owned_playlists), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.official_youtube_players_scope))
        if (youtubeAttribution == null || state == YouTubeLibraryState.SetupRequired) {
            Text(stringResource(R.string.official_youtube_library_setup))
            return@Column
        }
        youtubeAttribution()
        when (state) {
            YouTubeLibraryState.SetupRequired -> Unit
            YouTubeLibraryState.Disconnected -> {
                Text(stringResource(R.string.official_youtube_library_disconnected))
                onAuthorize?.let { authorize ->
                    TextButton(onClick = authorize) { Text(stringResource(R.string.official_youtube_library_connect)) }
                }
            }
            YouTubeLibraryState.Loading -> Text(stringResource(R.string.official_youtube_library_loading))
            is YouTubeLibraryState.Failed -> {
                Text(stringResource(when (state.failure) {
                    YouTubeLibraryFailure.AUTH_REQUIRED -> R.string.official_youtube_library_disconnected
                    YouTubeLibraryFailure.QUOTA -> R.string.official_youtube_library_quota
                    else -> R.string.official_youtube_library_unavailable
                }))
                val action = if (state.failure == YouTubeLibraryFailure.AUTH_REQUIRED) onAuthorize else onRetry
                action?.let {
                    TextButton(onClick = it) { Text(stringResource(
                        if (state.failure == YouTubeLibraryFailure.AUTH_REQUIRED) R.string.official_youtube_library_connect
                        else R.string.official_youtube_library_retry,
                    )) }
                }
            }
            is YouTubeLibraryState.Ready -> when (detail) {
                YouTubePlaylistState.Closed -> {
                    val visible = state.library.visibleOwnedPlaylists(visibility)
                    if (visible.isEmpty()) Text(stringResource(R.string.official_youtube_library_empty))
                    if (visible.isNotEmpty()) LazyColumn(Modifier.heightIn(max = 220.dp)) {
                        items(visible, key = { it.key.storageKey }) { playlist ->
                            TextButton(onClick = { onOpenPlaylist(playlist.id) }) {
                                Text(playlist.title ?: stringResource(R.string.official_youtube_playlist_untitled))
                            }
                        }
                    }
                }
                is YouTubePlaylistState.Loading -> {
                    TextButton(onClick = onClosePlaylist) { Text(stringResource(R.string.official_youtube_playlist_close)) }
                    Text(stringResource(R.string.official_youtube_library_loading))
                }
                is YouTubePlaylistState.Failed -> {
                    TextButton(onClick = onClosePlaylist) { Text(stringResource(R.string.official_youtube_playlist_close)) }
                    Text(stringResource(R.string.official_youtube_library_unavailable))
                }
                is YouTubePlaylistState.Ready -> {
                    TextButton(onClick = onClosePlaylist) { Text(stringResource(R.string.official_youtube_playlist_close)) }
                    Text(detail.playlist.title ?: stringResource(R.string.official_youtube_playlist_untitled))
                    if (detail.items.isEmpty()) Text(stringResource(R.string.official_youtube_playlist_empty))
                    if (detail.items.isNotEmpty()) LazyColumn(Modifier.heightIn(max = 220.dp)) {
                        items(detail.items, key = { it.occurrenceId }) { item ->
                            val title = item.title ?: stringResource(R.string.official_youtube_item_unavailable)
                            val route = item.route
                            TextButton(enabled = route != null, onClick = { route?.let(onOpenVideo) }) { Text(title) }
                        }
                    }
                }
            }
        }
    }
}
