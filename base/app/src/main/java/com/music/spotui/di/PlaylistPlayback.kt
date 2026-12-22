package com.music.spotui.di

import app.myspoti.api.ItemKind
import app.myspoti.api.NowPlaying
import app.myspoti.api.PlayerState
import app.myspoti.api.Queue
import app.myspoti.api.Repeat
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** A new sort can have the same head, or even the same rows, as the last one. */
internal data class PlaylistIdentity(
    val uri: String, val sort: String, val reversed: Boolean, val query: String,
    val occurrences: List<Pair<String, String>>,
)

/** The actual rendered rows. Reapply the view only when a later page arrives. */
internal class PlaylistView(
    page: ContextPageModel, val rows: List<SongsModel>, sort: String, reversed: Boolean, query: String,
    val rebuild: (List<SongsModel>) -> List<SongsModel>,
) {
    val identity = PlaylistIdentity(page.uri, sort, reversed, query, rows.map { (it.spotifyTrackId.ifBlank { it.url }) to it.rowUid })
    val asContext = sort == "CUSTOM" && !reversed && query.isBlank() && page.type != "liked-artist" && rows == page.tracks
    private val complete = page.complete

    fun canResume(context: String, active: PlaylistIdentity?) = context == identity.uri && active == identity

    /** A page finishing during routing can supply the rest of the pick, never a different pick. */
    fun completed(page: ContextPageModel, at: Int): PlaylistStart? {
        if (page.uri != identity.uri || !page.complete) return null
        val all = rebuild(page.tracks)
        val picked = rows[at]
        // A UID-less cached duplicate cannot be placed reliably after a reload without its reference.
        if (picked.rowUid.isBlank() && all.none { it === picked } && all.count { it.url == picked.url } > 1) return null
        val index = LocalQueueOrder.occurrence(all, picked)
        if (index < 0) return null
        return PlaylistView(page, all, identity.sort, identity.reversed, identity.query, rebuild).start(index)
    }

    fun start(at: Int): PlaylistStart {
        val song = rows[at]
        if (asContext) return PlaylistStart(identity, rows, at, song, null, at, complete)
        // Keep the index in the page actually sent. A missing file above the pick must not move it.
        val indices = rows.indices.filter { i ->
            val row = rows[i]
            (row.playable || i == at) && (row.spotifyTrackId.isNotBlank() || row.isEpisode)
        }
        val index = indices.indexOf(at)
        val order = if (index < 0) null else indices.map { i ->
            val row = rows[i]
            if (row.isEpisode) "spotify:${row.url}" else "spotify:track:${row.spotifyTrackId}"
        }
        return PlaylistStart(identity, rows, at, song, order, if (order == null) at else index, complete,
            expectedRows = if (order == null) emptyList() else indices.drop(index).map(rows::get))
    }
}

/** Previously published queue is safe to retain on refusal only if still the provider's exact current occurrence. */
internal fun sameOwnedQueue(context: String, state: PlayerState?, before: Queue?, published: Queue?): Boolean {
    val observed = state ?: return false
    if (before == null || published !== before || observed.contextUri != context || observed.isBuffering) return false
    val current = before.current ?: return false
    val head = observed.item ?: return false
    return isVisibleSpotifyQueueRow(current) && isVisibleSpotifyQueueRow(head) &&
        !head.uid.isNullOrBlank() && head.uid == current.uid && head.uri == current.uri
}

/** Provider rows that Astral displays in the queue. Do not repair or merge Spotify URIs. */
internal fun isVisibleSpotifyQueueRow(row: NowPlaying): Boolean =
    row.kind != ItemKind.AD && (row.uri.startsWith("spotify:track:") || row.uri.startsWith("spotify:episode:"))

internal enum class OrderResponse { MATCH, DIFFERENT, UNKNOWN }

internal data class OrderMismatchDetail(
    /** One is the selected track, not absolute row one in the playlist. */
    val position: Int,
    val expectedTitle: String?,
    val returnedTitle: String?,
    val extraTail: Boolean,
) {
    val isTail: Boolean get() = position > 2
    val sameTitle: Boolean get() = expectedTitle != null && returnedTitle != null &&
        expectedTitle.equals(returnedTitle, ignoreCase = true)
}

internal data class OrderObservation(
    val result: OrderResponse, val queue: Queue?, val detail: OrderMismatchDetail? = null,
    val leadingVerified: Boolean = false,
)

internal fun spotifyTrackLink(id: String): String? =
    if (id.matches(Regex("[A-Za-z0-9]{22}"))) "https://open.spotify.com/track/$id" else null

/** Index in the rendered list and index in the provider page are deliberately separate. */
class PlaylistStart internal constructor(
    internal val identity: PlaylistIdentity, val rows: List<SongsModel>, val at: Int, val song: SongsModel,
    val order: List<String>?, val index: Int, val complete: Boolean,
    private val expectedRows: List<SongsModel> = emptyList(),
    internal val customShuffle: CustomShuffleStart? = null,
) {
    internal val expected = order?.drop(index).orEmpty()

    internal fun withCustomShuffle(enabled: Boolean, confirmationEpoch: Long, shuffle: (List<Int>) -> List<Int>): PlaylistStart {
        // A provider playlist occurrence is positional: identical URIs must not collapse.
        if (song.spotifyTrackId.isBlank() || song.isEpisode || rows.any { it.isEpisode }) return this
        val eligible = rows.indices.filter { i -> rows[i].spotifyTrackId.isNotBlank() && (rows[i].playable || i == at) }
        if (at !in eligible) return this
        val indices = if (enabled) listOf(at) + shuffle(eligible.filterNot { it == at }) else eligible
        val offset = indices.indexOf(at)
        return PlaylistStart(identity, rows, at, song, indices.map { "spotify:track:${rows[it].spotifyTrackId}" },
            offset, complete, indices.drop(offset).map(rows::get), CustomShuffleStart(enabled, order, confirmationEpoch))
    }

    internal fun mayObserve(dispatched: Boolean, returned: Boolean): Boolean {
        return if (customShuffle != null) dispatched && returned else dispatched
    }

    /** A matching provider snapshot can settle the request early. A mismatch needs agreement
     * between a fresh pushed queue and an independent read, not a transport refusal alone. */
    internal suspend fun observe(
        states: StateFlow<PlayerState?>, queues: StateFlow<Queue?>, before: Queue?,
        settleMs: Long, timeoutMs: Long, requestDispatched: Boolean = true,
        readQueue: suspend () -> Queue?,
    ): OrderObservation {
        if (customShuffle != null && !requestDispatched) return OrderObservation(OrderResponse.UNKNOWN, null)
        kotlinx.coroutines.delay(settleMs)
        val match = withTimeoutOrNull(timeoutMs) {
            combine(states, queues) { state, queue ->
                OrderObservation(
                    if (queue === before) OrderResponse.UNKNOWN else response(state, queue),
                    queue,
                )
            }.first { it.result == OrderResponse.MATCH }
        }
        if (match != null) return match

        val pushed = queues.value.takeIf { it !== before }
        val pushedMismatch = mismatchFingerprint(states.value, pushed)
        val refreshed = readQueue()
        val latest = queues.value.takeIf { it !== before }
        val state = states.value
        if (response(state, latest) == OrderResponse.MATCH) return OrderObservation(OrderResponse.MATCH, latest)
        if (response(state, refreshed) == OrderResponse.MATCH) return OrderObservation(OrderResponse.MATCH, refreshed)

        val readMismatch = mismatchFingerprint(state, refreshed)
        val latestMismatch = mismatchFingerprint(state, latest)
        if (pushedMismatch != null && pushedMismatch == readMismatch && pushedMismatch == latestMismatch) {
            return OrderObservation(OrderResponse.DIFFERENT, refreshed, mismatchDetail(refreshed))
        }
        val currentUri = state?.item?.uri
        val associated = listOfNotNull(latest.takeIf { latest !== pushed }, refreshed, latest)
            .firstOrNull { it.current?.uri == currentUri && currentUri != null }
        return OrderObservation(
            OrderResponse.UNKNOWN,
            associated,
            leadingVerified = requestDispatched && associated !== before && leadingMatches(state, associated),
        )
    }

    /** Verify only the leading rows from the same paired provider report, not the whole order. */
    private fun leadingMatches(state: PlayerState?, queue: Queue?): Boolean {
        if (state == null || state.isPaused || state.isBuffering || queue == null) return false
        val current = state.item ?: return false
        val head = queue.current ?: return false
        if (current.uri != expected.firstOrNull() || head.uri != current.uri) return false
        if (!current.uid.isNullOrBlank() && !head.uid.isNullOrBlank() && current.uid != head.uid) return false

        val next = (queue.queued + queue.nextUp).firstOrNull(::isVisibleSpotifyQueueRow)
        val stateNext = state.next?.takeIf(::isVisibleSpotifyQueueRow)
        if (stateNext != null && stateNext.uri != next?.uri) return false
        if (expected.size > 1) return next?.uri == expected[1]
        return next == null || state.repeat != Repeat.OFF || next.provider == "autoplay"
    }

    /** Called only on an already corroborated report. Titles describe, never classify, a URI mismatch. */
    private fun mismatchDetail(queue: Queue?): OrderMismatchDetail? {
        val head = queue?.current ?: return null
        val rows = listOf(head) + (queue.queued + queue.nextUp).filter(::isVisibleSpotifyQueueRow)
        val index = rows.indices.firstOrNull { rows[it].uri != expected.getOrNull(it) } ?: return null
        return OrderMismatchDetail(
            position = index + 1,
            expectedTitle = expectedRows.getOrNull(index)?.title?.takeIf { it.isNotBlank() },
            returnedTitle = rows[index].name.takeIf { it.isNotBlank() },
            extraTail = index >= expected.size,
        )
    }

    private data class Mismatch(
        val context: String?,
        val current: Pair<String, String?>,
        val upcoming: List<Pair<String, String?>>,
    )

    private fun mismatchFingerprint(state: PlayerState?, queue: Queue?): Mismatch? {
        if (state == null || queue == null || response(state, queue) != OrderResponse.DIFFERENT) return null
        val current = state.item ?: return null
        return Mismatch(
            state.contextUri,
            current.uri to current.uid,
            (queue.queued + queue.nextUp).filter(::isVisibleSpotifyQueueRow).map { it.uri to it.uid },
        )
    }

    /** A cache hit must not turn a partial online page or a cache miss further down into a singleton. */
    internal fun cacheRows(limited: Boolean, shuffle: Boolean, available: (String) -> Boolean): List<SongsModel>? {
        if (!limited && !complete) return null
        val rest = if (shuffle) rows.filterIndexed { i, _ -> i != at } else rows.drop(at + 1)
        val candidates = listOf(song) + rest.filter { it.playable }
        val cached = candidates.filter { it.spotifyTrackId.isNotBlank() && available(it.spotifyTrackId) }
        if (cached.firstOrNull() !== song || !limited && cached.size != candidates.size) return null
        return cached
    }

    /** Compare provider evidence only. A matching current URI alone says nothing about the order. */
    internal fun response(state: PlayerState?, queue: Queue?): OrderResponse {
        val current = state?.item?.uri ?: return OrderResponse.UNKNOWN
        if (expected.isEmpty() || state.isBuffering || queue?.current?.uri != current) return OrderResponse.UNKNOWN
        val uid = state.item?.uid
        if (!uid.isNullOrBlank() && !queue.current?.uid.isNullOrBlank() && uid != queue.current?.uid) return OrderResponse.UNKNOWN

        if (state.isPaused) return OrderResponse.UNKNOWN
        val upcoming = (queue.queued + queue.nextUp).filter(::isVisibleSpotifyQueueRow)
        val next = state.next?.takeIf(::isVisibleSpotifyQueueRow)
        if (next != null && next.uri != upcoming.firstOrNull()?.uri) return OrderResponse.UNKNOWN
        if (current != expected.first()) return OrderResponse.DIFFERENT
        for ((i, row) in upcoming.withIndex()) {
            val wanted = expected.getOrNull(i + 1)
            if (wanted == null && (state.repeat != Repeat.OFF || row.provider == "autoplay")) break
            if (row.uri != wanted) return OrderResponse.DIFFERENT
        }
        // Context and shuffle metadata cannot establish a different track order on their own.
        if (state.shuffle || state.contextUri != identity.uri || upcoming.size < expected.size - 1) return OrderResponse.UNKNOWN
        return OrderResponse.MATCH
    }
}
