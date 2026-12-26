package com.music.spotui.di

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.rememberNavController
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.local.LocalTrack
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.offline.OfflineTrack
import com.music.spotui.ui.immersive.lyrics.ImmersiveQueuePanel
import com.music.spotui.ui.screens.ContextScreen
import com.music.spotui.ui.screens.ContextViewModel
import com.music.spotui.ui.theme.SpotuiTheme
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Debug builds only: the player's queue panel over a made-up queue of [ROWS] songs of an extension
 * (the local player's rows), as tall as in the player, to drag rows on an emulator:
 * adb shell am start -n <package>/com.music.spotui.di.QueueProbeActivity [--ei queued <n>]
 */
class QueueProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("playlist", false)) {
            // Fixture data belongs only in an isolated offline emulator.
            if (android.os.Build.HARDWARE !in setOf("ranchu", "goldfish")) return finish()
            lifecycleScope.launch { showPlaylist() }
            return
        }
        val queuedCount = intent.getIntExtra("queued", 0)
        val items = (1..ROWS).map { i ->
            val song = SongsModel(i, "Song %02d".format(i), "Album", "Artist $i", "", "", spotifyTrackId = "")
            SongPlayer.QueueItem(song, "local:-$i", (i - 1).toString(), SongPlayer.LOCAL)
        }
        SongPlayer.showProbeQueue(SongPlayer.EngineQueue(
            current = SongsModel(0, "Now playing", "Album", "Artist", "", "", spotifyTrackId = ""),
            queued = items.take(queuedCount),
            nextUp = items.drop(queuedCount),
        ))
        setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF3B2A2E)).statusBarsPadding()) {
                // The player's header (cover, title) above the panel, its controls under it.
                Box(Modifier.fillMaxWidth().height(110.dp).background(Color(0xFF2A1E21)))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    ImmersiveQueuePanel(Modifier.fillMaxSize(), PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 12.dp))
                }
                Box(Modifier.fillMaxWidth().height(330.dp).background(Color(0xFF2A1E21)))
            }
        }
    }

    /** --ez playlist true --es run play1. Use a new run for each fresh-context action. */
    private suspend fun showPlaylist() {
        val run = intent.getStringExtra("run").orEmpty().filter { it.isLetterOrDigit() }.take(12)
        val id = "QueueProbe" + run.padStart(12, '0')
        val key = "playlist:$id"
        val one = intent.getBooleanExtra("onlyFirst", false)
        val sequence = if (one) "ABCDEF" else "ABACDE"
        val recordings = withContext(Dispatchers.IO) {
            sequence.toSet().associateWith { tone(it, one) }
        }
        // The files are real but do not write an offline index or use a provider.
        recordings.forEach { (name, track) ->
            if (!one || name == 'A') OfflineStore.tracks[track.trackId] = track
        }
        val songs = sequence.mapIndexed { i, name ->
            OfflineStore.toSong(recordings.getValue(name)).copy(rowUid = "row${i + 1}")
        }
        val page = ContextPageModel(
            uri = "spotify:$key", type = "playlist", name = "Queue probe", coverUri = "",
            metaLine = "6 tracks", tracks = songs, complete = true,
        )
        // Seed the same keyed VM that ContextScreen obtains. The matching key makes load()
        // return without a network fetch. All controls and routing below are production code.
        val vm = ViewModelProvider(this)[key, ContextViewModel::class.java]
        ContextViewModel::class.java.getDeclaredField("key").apply { isAccessible = true }.set(vm, key)
        (vm.page as MutableStateFlow<Response<ContextPageModel>>).value = Response.Success(page)
        setContent { SpotuiTheme { ContextScreen(rememberNavController(), "playlist", id) } }
        Log.i(TAG, "rows=$sequence complete=true downloadedRows=${if (one) 1 else songs.size}")
        repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                observeQueue(page)
                delay(750)
            }
        }
    }

    // Identity, not track equality, lets the two A occurrences be followed after shuffle.
    @Suppress("UNCHECKED_CAST")
    private fun observeQueue(page: ContextPageModel) {
        val state = "shuffleUi=${Graph.currentSongState.shuffle.value} repeat=${SongPlayer.repeatMode.value}"
        if (!LocalPlayer.active.value || LocalPlayer.contextUri != page.uri) {
            Log.i(TAG, "waitingForLocal=true $state")
            return
        }
        fun rows(name: String) = LocalPlayer::class.java.getDeclaredField(name).apply {
            isAccessible = true
        }.get(LocalPlayer) as List<LocalTrack>?
        val playing = rows("tracks").orEmpty()
        val original = rows("unshuffled") ?: playing
        val labels = java.util.IdentityHashMap<LocalTrack, String>()
        val eligible = page.tracks.filter { OfflineStore.isDownloaded(it.spotifyTrackId) }
        original.forEachIndexed { i, item ->
            val row = eligible.getOrNull(i)
            labels[item] = if (row != null && row.title == item.title) row.rowUid else "?"
        }
        val current = LocalPlayer.current()
        val queue = SongPlayer.engineQueue.value
        val published = (if (queue.current == null) 0 else 1) + queue.queued.size + queue.nextUp.size
        Log.i(TAG, "order=${playing.map { labels[it] }} at=${current?.let { labels[it] }} " +
            "size=${playing.size} engineRows=$published playing=${LocalPlayer.isPlaying()} " +
            "position=${LocalPlayer.position()} shuffleLocal=${LocalPlayer.shuffled} $state")
    }

    private fun tone(name: Char, one: Boolean): OfflineTrack {
        val rate = 16000
        val seconds = 10
        val size = rate * seconds * 2
        val id = "probe${if (one) "One" else "All"}$name".padEnd(22, '0')
        val song = OfflineTrack(id, "Tone $name", "Queue probe", "Offline", "",
            seconds * 1000L, "", "$id.wav", "", "fixture", true, size + 44L, 0)
        val file = OfflineStore.audioFile(song)
        if (file.length() != song.bytes) {
            val wav = ByteBuffer.allocate(size + 44).order(ByteOrder.LITTLE_ENDIAN)
            wav.put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray())
            wav.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            wav.put("data".toByteArray()).putInt(size)
            val step = (330 + (name - 'A') * 55) * 2 * Math.PI / rate
            repeat(rate * seconds) { wav.putShort((1200 * kotlin.math.sin(step * it)).toInt().toShort()) }
            file.writeBytes(wav.array())
        }
        return song
    }

    private companion object {
        const val ROWS = 30
        const val TAG = "QueueProbe"
    }
}
