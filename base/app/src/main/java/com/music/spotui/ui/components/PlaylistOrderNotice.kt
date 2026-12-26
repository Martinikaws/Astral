package com.music.spotui.ui.components

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.myspoti.MainActivity
import app.myspoti.engine.R
import com.music.spotui.di.OrderMismatchDetail
import com.music.spotui.di.OrderResponse
import com.music.spotui.di.SongPlayer
import com.music.spotui.di.spotifyTrackLink

internal fun orderMismatchText(context: Context, detail: OrderMismatchDetail): String =
    when {
        detail.extraTail -> context.getString(R.string.spotify_queue_extra_item, detail.position)
        detail.sameTitle -> context.getString(R.string.spotify_queue_same_title, detail.position, detail.expectedTitle)
        detail.expectedTitle != null && detail.returnedTitle != null -> context.getString(
            R.string.spotify_queue_expected_returned, detail.position, detail.expectedTitle, detail.returnedTitle,
        )
        else -> context.getString(R.string.spotify_queue_different_item, detail.position)
    }

@Composable
internal fun PlaylistOrderNotice() {
    val notice = SongPlayer.orderNotice ?: return
    val context = LocalContext.current
    val link = spotifyTrackLink(notice.song.spotifyTrackId)
    val queue = SongPlayer.engineQueue.value
    val preview = listOfNotNull(queue.current) + (queue.queued + queue.nextUp).take(3).map { it.song }
    val message = if (notice.response == OrderResponse.DIFFERENT) R.string.spotify_order_changed else R.string.spotify_order_unknown
    AlertDialog(
        onDismissRequest = SongPlayer::dismissOrderNotice,
        title = { Text(stringResource(message)) },
        text = {
            Text(notice.detail?.let { orderMismatchText(context, it) } ?: if (preview.isEmpty()) stringResource(R.string.spotify_queue_unknown)
                else stringResource(R.string.spotify_queue_preview, preview.joinToString(" → ") { it.title }))
        },
        confirmButton = {
            if (link != null) TextButton(onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
                try {
                    context.startActivity(Intent(intent).setPackage("com.spotify.music"))
                } catch (_: ActivityNotFoundException) {
                    // Astral also handles open.spotify.com. Keep the link outside this player.
                    context.startActivity(Intent.createChooser(intent, null).putExtra(
                        Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java))))
                }
                SongPlayer.dismissOrderNotice()
            }) { Text(stringResource(R.string.spotify_open_track, notice.song.title)) }
        },
        dismissButton = {
            TextButton(onClick = SongPlayer::dismissOrderNotice) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
