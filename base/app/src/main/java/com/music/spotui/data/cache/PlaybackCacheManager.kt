package com.music.spotui.data.cache

import android.content.Context
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.offline.InterruptibleHttp
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.preferences.isHiRes
import com.music.spotui.data.preferences.isLosslessEnabled
import com.music.spotui.di.Graph
import com.music.spotui.di.LocalPlayer
import com.music.spotui.di.NativeAudio
import com.music.spotui.lossless.DashFlacRemux
import com.music.spotui.lossless.LosslessSource
import com.music.spotui.video.RangeAudioDownload
import com.music.spotui.video.YouTubeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.Request
import org.schabi.newpipe.extractor.MediaFormat
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Handles proactive preloading of upcoming queue tracks into local cache (preferring
 * lossless FLAC via [LosslessSource] when enabled, falling back to YouTube audio),
 * and manages cache storage thresholds and post-play purging.
 */
object PlaybackCacheManager {
    private const val TAG = "PlaybackCache"
    private const val PREF = "cache_settings_prefs"
    private const val KEY_PRELOADING_ENABLED = "preloading_enabled"
    private const val KEY_PRELOAD_COUNT = "preload_count"
    private const val KEY_CACHE_CAP_MB = "cache_cap_mb"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var preloadJob: kotlinx.coroutines.Job? = null
    private var preloadKey: Pair<String?, List<String>>? = null

    private fun preloadingEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_PRELOADING_ENABLED, true)

    /** How many upcoming songs are saved; the current song is not counted. */
    private fun preloadCount(context: Context): Int =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(KEY_PRELOAD_COUNT, 2).coerceIn(1, 10)

    private fun cacheCapMb(context: Context): Int =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(KEY_CACHE_CAP_MB, 1000)

    // An extension can leave a song loaded and paused on the engine even without a listen mirror.
    private fun nativeStreaming() = NativeAudio.on && NativeAudio.holdsPlayback && !NativeAudio.mirrors && !LocalPlayer.active.value

    /**
     * The songs to save, in order: [current] when it is a Spotify song, then the next [ahead] Spotify songs.
     * A song that is already on the device still counts as one of them.
     */
    internal fun songsToSave(current: SongsModel?, upcoming: List<SongsModel>, ahead: Int): List<SongsModel> {
        fun savable(song: SongsModel) = !song.isYouTube && song.spotifyTrackId.isNotBlank()
        val next = upcoming.asSequence()
            .filter { savable(it) && it.spotifyTrackId != current?.spotifyTrackId }
            .distinctBy { it.spotifyTrackId }
            .take(ahead)
        return listOfNotNull(current?.takeIf(::savable)) + next
    }

    /** Saves the songs after [current], and [current] itself unless the native player already streams it. */
    @Synchronized
    fun preloadTracks(upcoming: List<SongsModel>, current: SongsModel? = null, context: Context = Graph.app) {
        if (!preloadingEnabled(context)) return
        if (com.music.spotui.data.DataSaver.active || !OfflineStore.isOnline(context)) return

        val capMb = cacheCapMb(context)
        val maxCapBytes = if (capMb > 0) capMb * 1024L * 1024L else 0L

        val mixed = current?.isYouTube == true || upcoming.any { it.isYouTube }
        val saveCurrent = mixed || !nativeStreaming()
        // The native player streams the current song itself: a second copy would only cost data.
        val streamedId = current?.spotifyTrackId?.takeIf { !mixed && it.isNotBlank() }
        val toPreload = songsToSave(current, upcoming, preloadCount(context)).filter { song ->
            val id = song.spotifyTrackId
            (saveCurrent || id != streamedId) && !OfflineStore.isDownloaded(id) && !PlaybackCacheStore.isCached(id)
        }
        if (toPreload.isEmpty()) return

        // The same songs again: a restart would throw away what is already downloaded.
        val key = streamedId to toPreload.map { it.spotifyTrackId }
        if (preloadJob?.isActive == true && key == preloadKey) return
        preloadKey = key

        preloadJob?.cancel()
        preloadJob = scope.launch {
            kotlinx.coroutines.delay(3_000)
            if (maxCapBytes > 0) {
                PlaybackCacheStore.enforceCap(maxCapBytes)
            }
            for (song in toPreload) {
                ensureActive()
                val id = song.spotifyTrackId
                if (OfflineStore.isDownloaded(id) || PlaybackCacheStore.isCached(id)) continue
                if (!inFlight.add(id)) continue
                try {
                    if (id == streamedId) untilNativeStreams { save(context, song, maxCapBytes) }
                    else save(context, song, maxCapBytes)
                } catch (t: Throwable) {
                    // A shared lookup cancelled by its owner must not end this preload.
                    ensureActive()
                    android.util.Log.w(TAG, "Failed to preload $id (${song.title}): ${t.message}")
                } finally {
                    inFlight.remove(id)
                }
            }
        }
    }

    /** Runs [work] until the native player takes over, which can happen without another queue update. */
    private suspend fun untilNativeStreams(work: suspend () -> Unit) = coroutineScope {
        val job = launch { work() }
        val watch = launch {
            NativeAudio.now.first { nativeStreaming() }
            job.cancel()
        }
        job.join()
        watch.cancel()
    }

    private suspend fun save(context: Context, song: SongsModel, maxCapBytes: Long) {
        val audioFile = fetchToCache(context, song) ?: return
        PlaybackCacheStore.addTrack(
            CachedTrack(
                trackId = song.spotifyTrackId,
                title = song.title,
                artist = song.singer,
                album = song.album,
                coverUrl = song.coverUri,
                durationMs = song.durationMs.toLong(),
                fileName = audioFile.name,
                bytes = audioFile.length(),
                cachedAt = System.currentTimeMillis(),
            )
        )
        if (maxCapBytes > 0) PlaybackCacheStore.enforceCap(maxCapBytes)
    }

    private suspend fun fetchToCache(context: Context, song: SongsModel): File? {
        val id = song.spotifyTrackId
        if (isLosslessEnabled(context)) {
            val info = LosslessSource.TrackInfo(
                title = song.title,
                artist = song.singer,
                durationSec = (song.durationMs / 1000).coerceAtLeast(0),
            )
            val res = attempt {
                LosslessSource.resolve(context, id, info, preferHiRes = isHiRes(context), silent = true)
            }
            if (res is LosslessSource.Success) {
                val ext = if (res.track.aac) "m4a" else "flac"
                val out = PlaybackCacheStore.createCacheFile(id, ext)
                downloadToCache(out) {
                    if (res.track.dashBase64.isNotBlank()) {
                        runInterruptible { DashFlacRemux.download("data:application/dash+xml;base64,${res.track.dashBase64}", out) }
                    } else {
                        res.track.url.isNotBlank() && downloadHttpFile(res.track.url, out)
                    }
                }?.let { return it }
            }
        }

        val hit = runInterruptible {
            YouTubeSource.findSong(song.title, song.singer, song.durationMs.toLong())
                ?: YouTubeSource.findAudio(song.title, song.singer, song.durationMs.toLong())
        } ?: return null
        val info = attempt { runInterruptible { YouTubeSource.info(hit.url) } } ?: return null
        val stream = info.audioStreams
            .filter { it.format == MediaFormat.M4A || it.format == MediaFormat.WEBMA_OPUS }
            .sortedWith(compareBy({ if (it.format == MediaFormat.M4A) 0 else 1 }, { if (it.averageBitrate > 0) it.averageBitrate else Int.MAX_VALUE }))
            .firstOrNull() ?: return null
        val out = PlaybackCacheStore.createCacheFile(id, if (stream.format == MediaFormat.M4A) "m4a" else "webm")
        return downloadToCache(out) {
            RangeAudioDownload.fetch(YouTubeSource.http, stream.content, out, emptyMap())
            true
        }
    }

    private inline fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }

    internal suspend fun downloadToCache(out: File, download: suspend () -> Boolean): File? {
        currentCoroutineContext().ensureActive()
        var complete = false
        try {
            val ok = attempt { download() }
            currentCoroutineContext().ensureActive()
            complete = ok == true && out.isFile && out.length() > 10_000L
            return if (complete) out else null
        } finally {
            if (!complete) out.delete()
        }
    }

    private suspend fun downloadHttpFile(url: String, out: File): Boolean = runInterruptible {
        val request = Request.Builder().url(url).header("User-Agent", "SpotiFLAC").build()
        // A late HTTP callback must not recreate a file removed on cancellation.
        out.outputStream().use { output ->
            InterruptibleHttp.read(YouTubeSource.http.newCall(request)) { response ->
                if (!response.isSuccessful) return@read false
                val body = response.body ?: return@read false
                body.byteStream().copyTo(output)
                true
            }
        }
    }

    fun onTrackPlayed(trackId: String) {
        if (trackId.isBlank()) return
        PlaybackCacheStore.scheduleTrackPurge(trackId)
    }

    fun onTrackReplayed(trackId: String) {
        if (trackId.isBlank()) return
        PlaybackCacheStore.cancelPendingPurge(trackId)
    }
}
