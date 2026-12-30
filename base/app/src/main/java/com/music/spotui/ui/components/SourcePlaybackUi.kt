package com.music.spotui.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myspoti.engine.R
import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.data.entity.PlaybackSource
import com.music.spotui.data.entity.SourceDecision
import com.music.spotui.data.entity.YouTubePlayerLinks
import com.music.spotui.data.preferences.SourceSettings

internal object SourceHandoff {
    var pending by mutableStateOf<PlaybackRoute.YouTube?>(null)
}

@Composable
internal fun SourcePlaybackDialog() {
    val route = SourceHandoff.pending ?: return
    val links = YouTubePlayerLinks.from(route) ?: return
    val context = LocalContext.current
    var embedded by remember(route) { mutableStateOf(false) }
    var loadFailed by remember(route) { mutableStateOf(false) }
    fun ready(): Boolean {
        if (com.music.spotui.di.SongPlayer.readyForSourceHandoff()) return true
        Toast.makeText(context, R.string.source_youtube_wait_for_other, Toast.LENGTH_SHORT).show()
        return false
    }
    fun close() { SourceHandoff.pending = null }
    if (embedded) {
        key(route) {
            AlertDialog(
                onDismissRequest = ::close,
                title = { Text(stringResource(R.string.source_youtube_player_title)) },
                text = {
                    if (loadFailed) Text(stringResource(R.string.source_youtube_load_failed))
                    else ForegroundYouTubePlayer(route, onClose = ::close, onLoadFailed = { loadFailed = true })
                },
                confirmButton = { TextButton(onClick = { embedded = false }) { Text(stringResource(R.string.source_youtube_options)) } },
                dismissButton = { TextButton(onClick = ::close) { Text(stringResource(android.R.string.cancel)) } },
                properties = DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        return
    }
    AlertDialog(
        onDismissRequest = { SourceHandoff.pending = null },
        title = { Text(stringResource(R.string.source_youtube_player_title)) },
        text = {
            Column {
                Text(stringResource(R.string.source_youtube_handoff_detail))
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(YouTubePlayerLinks.GOOGLE_PRIVACY)))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, R.string.source_no_youtube_handler, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.source_youtube_privacy)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (SourceSettings.playback == PlaybackSource.SPOTIFY || !ready()) return@TextButton
                val url = Uri.parse(links.music)
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url))
                    SourceHandoff.pending = null
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.source_no_youtube_handler, Toast.LENGTH_SHORT).show()
                }
            }) { Text(stringResource(R.string.source_open_youtube)) }
        },
        dismissButton = {
            Column {
                TextButton(onClick = {
                    if (SourceSettings.playback == PlaybackSource.SPOTIFY || !ready()) return@TextButton
                    loadFailed = false
                    embedded = true
                }) { Text(stringResource(R.string.source_play_visible_video)) }
                TextButton(onClick = ::close) { Text(stringResource(android.R.string.cancel)) }
            }
        },
    )
}

@Composable
internal fun PlaybackSourceSettings() {
    val context = LocalContext.current
    var enteringLink by remember { mutableStateOf(false) }
    if (enteringLink) {
        var input by remember { mutableStateOf("") }
        val route = remember(input) { YouTubePlayerLinks.parseVideoLink(input) }
        AlertDialog(
            onDismissRequest = { enteringLink = false },
            title = { Text(stringResource(R.string.source_youtube_link_title)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.source_youtube_link_label)) },
                    supportingText = {
                        if (input.isNotBlank() && route == null) Text(stringResource(R.string.source_youtube_link_invalid))
                    },
                    isError = input.isNotBlank() && route == null,
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(enabled = route != null, onClick = {
                    route?.let {
                        enteringLink = false
                        // A pasted link carries no title or cover, so it keeps the visible video player.
                        if (SourceSettings.playback.decision(it) == SourceDecision.UNAVAILABLE) {
                            Toast.makeText(context, R.string.source_track_unavailable, Toast.LENGTH_SHORT).show()
                        } else SourceHandoff.pending = it
                    }
                }) { Text(stringResource(R.string.source_youtube_link_continue)) }
            },
            dismissButton = { TextButton(onClick = { enteringLink = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.source_playback_title))
        Text(stringResource(R.string.source_playback_detail))
        TextButton(onClick = { enteringLink = true }) { Text(stringResource(R.string.source_youtube_link_title)) }
        val current = SourceSettings.playback
        PlaybackSource.entries.forEach { source ->
            val label = when (source) {
                PlaybackSource.FOLLOW_TRACK -> R.string.source_follow_track
                PlaybackSource.SPOTIFY -> R.string.source_spotify_only
                PlaybackSource.YOUTUBE_MUSIC -> R.string.source_youtube_only
            }
            TextButton(onClick = { SourceSettings.choosePlayback(source) }) {
                Text((if (source == current) "✓ " else "") + stringResource(label))
            }
        }
    }
}
