package com.music.spotui.video

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.music.spotui.data.DataSaver
import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.extensions.NoAudioException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.schabi.newpipe.extractor.stream.AudioStream
import java.io.IOException

/** Reopens the selected video by id on the Media3 loading thread, including after a seek. */
@UnstableApi
internal class YouTubeAudioDataSource : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var active: DataSource? = null
    private var mediaUri: Uri? = null
    private var selected: AudioStream? = null
    private var selectedUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        active?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        DataSaver.check()
        val route = PlaybackRoute.from(dataSpec.uri.toString()) as? PlaybackRoute.YouTube
            ?: throw NoAudioException("Invalid YouTube video")
        if (selectedUri != dataSpec.uri) {
            selected = null
            selectedUri = dataSpec.uri
        }
        mediaUri = dataSpec.uri
        return try {
            openStream(dataSpec, resolve(route, fresh = false))
        } catch (e: IOException) {
            val expired = e is HttpDataSource.InvalidResponseCodeException && e.responseCode in setOf(401, 403, 404, 410)
            if (!expired && e !is ExpiredStream) throw e
            active?.close()
            active = null
            openStream(dataSpec, resolve(route, fresh = true))
        }
    }

    private class ExpiredStream : IOException("YouTube audio URL expired")

    private fun resolve(route: PlaybackRoute.YouTube, fresh: Boolean): AudioStream {
        return try {
            YouTubeSource.audioStream(YouTubeSource.info(route.watchUrl, fresh), selected)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw java.io.InterruptedIOException("YouTube resolution interrupted").apply { initCause(e) }
        } catch (e: Exception) {
            throw NoAudioException("YouTube audio unavailable", e)
        } ?: throw NoAudioException("YouTube audio unavailable")
    }

    private fun openStream(spec: DataSpec, stream: AudioStream): Long {
        val url = stream.content.toHttpUrlOrNull() ?: throw NoAudioException("Invalid YouTube audio URL")
        if (url.queryParameter("expire")?.toLongOrNull()?.let { it <= System.currentTimeMillis() / 1_000 } == true)
            throw ExpiredStream()
        val total = url.queryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
        if (total != null && spec.position > total) throw IOException("Position past the end of the audio")
        if (total != null && spec.position == total) return 0L

        // Googlevideo supports explicit byte ranges in the URL. The HTTP source must not
        // skip those bytes again if the server responds to that URL with HTTP 200.
        val request = if (total != null && (spec.position > 0L || spec.length != C.LENGTH_UNSET.toLong())) {
            val length = if (spec.length == C.LENGTH_UNSET.toLong()) total - spec.position
                else spec.length.coerceAtMost(total - spec.position)
            val end = spec.position + length - 1
            val rangedUrl = url.newBuilder().setQueryParameter("range", "${spec.position}-$end").build()
            spec.buildUpon().setUri(rangedUrl.toString()).setPosition(0).setLength(C.LENGTH_UNSET.toLong()).build()
        } else spec.buildUpon().setUri(stream.content).build()
        val headers = MusicVideoController.streamHeaders(stream.content)
        val http = DefaultHttpDataSource.Factory()
            .apply { headers["User-Agent"]?.let { setUserAgent(it) } }
            .setDefaultRequestProperties(headers - "User-Agent")
            .createDataSource()
        listeners.forEach(http::addTransferListener)
        active = http
        return http.open(request).also { selected = stream }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = mediaUri
    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders.orEmpty()
    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
            mediaUri = null
        }
    }
}
