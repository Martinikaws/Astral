package com.music.spotui.di

import androidx.compose.runtime.snapshotFlow
import com.music.spotui.data.cache.PlaybackCacheManager
import com.music.spotui.data.cache.PlaybackCacheStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Monitors active playback queue and triggers proactive caching for the upcoming tracks, and for the
 * current one unless the native player already streams it.
 */
object QueuePreloader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastTrackId: String? = null
    @Volatile private var started = false

    fun init() {
        if (started) return
        started = true
        PlaybackCacheStore.init(Graph.app)

        scope.launch {
            snapshotFlow { SongPlayer.nowPlaying.value }.collectLatest { np ->
                val uri = np.uri
                val currentTrackId = if (uri.startsWith("spotify:track:")) uri.substringAfterLast(":") else ""
                if (currentTrackId.isNotBlank()) {
                    PlaybackCacheManager.onTrackReplayed(currentTrackId)
                    val prev = lastTrackId
                    if (prev != null && prev != currentTrackId) {
                        PlaybackCacheManager.onTrackPlayed(prev)
                    }
                    lastTrackId = currentTrackId
                }
            }
        }

        scope.launch {
            snapshotFlow { SongPlayer.engineQueue.value }.collectLatest { eq ->
                val upcoming = eq.queued.map { it.song } + eq.nextUp.map { it.song }
                if (eq.current != null || upcoming.isNotEmpty()) {
                    PlaybackCacheManager.preloadTracks(upcoming, eq.current)
                }
            }
        }
    }
}
