package com.music.spotui.di

import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.data.entity.SongsModel

internal fun mixedStartIndex(songs: List<SongsModel>, route: PlaybackRoute?, preferredIndex: Int?): Int {
    if (route == null) return -1
    if (preferredIndex != null && songs.getOrNull(preferredIndex)?.let { PlaybackRoute.forSong(it) } == route) {
        return preferredIndex
    }
    return songs.indexOfFirst { PlaybackRoute.forSong(it) == route }
}

/** One timeline for playback engines that each only receive the item they can play. */
internal class MixedPlaybackQueue(
    songs: List<SongsModel>,
    startIndex: Int,
    queuedIndices: Set<Int> = emptySet(),
) {
    data class Row(val uid: Int, val song: SongsModel, val route: PlaybackRoute, val queued: Boolean)

    private var nextUid = songs.size
    private val rows = songs.mapIndexedNotNull { i, song ->
        PlaybackRoute.forSong(song)?.let { Row(i, song, it, i in queuedIndices) }
    }.toMutableList()
    private var index = rows.indexOfFirst { it.uid == startIndex }.coerceAtLeast(0)
    val current get() = rows[this.index]
    val previous get() = rows.getOrNull(this.index - 1)
    val upcoming get() = rows.drop(this.index + 1)
    val first get() = rows.first()
    var shuffled = false
        private set

    fun restoreShuffle() { shuffled = true }

    fun select(uid: Int): Boolean {
        val at = rows.indexOfFirst { it.uid == uid }
        if (at < 0) return false
        index = at
        for (i in 0..index) if (rows[i].queued) rows[i] = rows[i].copy(queued = false)
        return true
    }

    fun enqueue(songs: List<SongsModel>, next: Boolean): Int {
        val added = songs.mapNotNull { song ->
            PlaybackRoute.forSong(song)?.let { Row(nextUid++, song, it, queued = true) }
        }
        val start = index + 1
        val at = if (next) start else start + upcoming.takeWhile(Row::queued).size
        rows.addAll(at, added)
        return added.size
    }

    fun clearQueued() {
        rows.subList(index + 1, rows.size).removeAll(Row::queued)
    }

    fun remove(uid: Int) {
        rows.subList(index + 1, rows.size).removeAll { it.uid == uid }
    }

    fun place(uid: Int, target: Int?, after: Boolean, intoQueue: Boolean) {
        val from = rows.indexOfFirst { it.uid == uid }
        val to = if (target == null) index + 1 else rows.indexOfFirst { it.uid == target }
        if (from <= index || to <= index || uid == target) return
        val row = rows.removeAt(from)
        val at = to - (if (from < to) 1 else 0) + (if (after && target != null) 1 else 0)
        val wasQueued = target?.let { id -> rows.firstOrNull { it.uid == id }?.queued } ?: row.queued
        rows.add(at, row.copy(queued = intoQueue || wasQueued))
    }

    fun shuffle(on: Boolean) {
        if (on == shuffled) return
        shuffled = on
        val rest = rows.subList(index + 1, rows.size)
        val queued = rest.filter(Row::queued)
        val next = rest.filterNot(Row::queued)
        rest.clear()
        rest.addAll(queued + if (on) next.shuffled() else next.sortedBy(Row::uid))
    }

    /** Keep the current row in the saved window even after a long listening session. */
    fun snapshot(limit: Int): Pair<List<Row>, Int> {
        val from = (index - minOf(20, limit - 1)).coerceAtLeast(0)
        return rows.drop(from).take(limit) to index - from
    }
}
