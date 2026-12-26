package com.music.spotui.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myspoti.engine.R
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.LibraryEntry
import com.music.spotui.data.entity.LibraryPlaylistKey
import com.music.spotui.data.entity.LibrarySource
import com.music.spotui.data.entity.LibraryVisibility
import com.music.spotui.data.entity.PlaylistProvider
import com.music.spotui.data.preferences.SourceSettings


private val providerId = Regex("[A-Za-z0-9]{22}")

private fun LibraryEntry.spotifyPlaylistKey(): LibraryPlaylistKey? =
    (uri.removePrefix("spotify:playlist:").takeIf { uri.startsWith("spotify:playlist:") && providerId.matches(it) }
        ?: spotifyId.takeIf { isPlaylist && providerId.matches(it) })
        ?.let { LibraryPlaylistKey(PlaylistProvider.SPOTIFY, it) }

internal fun visibleProviderLibrary(
    entries: Response<List<LibraryEntry>>,
    visibility: LibraryVisibility = SourceSettings.library,
): Response<List<LibraryEntry>> {
    // When Spotify is excluded it must not gate Library access on loading/sign-in/error.
    // These are only account entries. Local Files, downloads and phone playlists are added separately.
    if (!visibility.source.includes(PlaylistProvider.SPOTIFY)) return Response.Success(emptyList())
    if (entries !is Response.Success) return entries
    return Response.Success(entries.data.filter { entry ->
        entry.spotifyPlaylistKey()?.let(visibility::shows) != false
    })
}

internal val showsSpotifyLibrary: Boolean
    get() = SourceSettings.library.source.includes(PlaylistProvider.SPOTIFY)

@Composable
internal fun LibrarySourceControls(entries: Response<List<LibraryEntry>>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val visibility = SourceSettings.library
    val current = visibility.source
    val context = LocalContext.current
    val currentLabel = libraryLabel(current)
    Column(Modifier.padding(horizontal = 12.dp)) {
        TextButton(onClick = { open = true }) {
            Text(stringResource(R.string.source_library_selected, currentLabel))
        }
    }
    // All three looks share the same source control; Spotify/Both and local items are unaffected.
    YouTubeOwnedLibraryConnector(visibility)
    if (!open) return
    val items = (entries as? Response.Success)?.data.orEmpty().mapNotNull { entry ->
        entry.spotifyPlaylistKey()?.let { it to entry.name }
    }.distinctBy { it.first }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.source_library_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 410.dp)) {
                items(LibrarySource.entries, key = { it.key }) { source ->
                    TextButton(onClick = { SourceSettings.setLibrary(source) }) {
                        Text((if (source == current) "✓ " else "") + libraryLabel(source))
                    }
                }
                if (current != LibrarySource.SPOTIFY) {
                    item(key = "youtube-unavailable") {
                        Text(stringResource(R.string.source_library_youtube_unavailable))
                        TextButton(onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(com.music.spotui.data.entity.YouTubePlayerLinks.MUSIC_LIBRARY)))
                                open = false
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, R.string.source_no_youtube_handler, Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(stringResource(R.string.source_open_youtube)) }
                    }
                }
                if (items.isNotEmpty()) item(key = "visibility-label") {
                    Text(stringResource(R.string.source_library_show_playlists))
                }
                items(items, key = { it.first.storageKey }) { (key, name) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f))
                        Switch(
                            checked = key.storageKey !in visibility.hidden,
                            onCheckedChange = { SourceSettings.hide(key, !it) },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.ok)) } },
    )
}

@Composable
private fun libraryLabel(source: LibrarySource): String = stringResource(when (source) {
    LibrarySource.SPOTIFY -> R.string.source_spotify_only
    LibrarySource.YOUTUBE_MUSIC -> R.string.source_youtube_only
    LibrarySource.BOTH -> R.string.source_library_both
})
