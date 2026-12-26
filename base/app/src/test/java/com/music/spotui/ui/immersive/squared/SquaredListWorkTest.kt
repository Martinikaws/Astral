package com.music.spotui.ui.immersive.squared

import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.ui.immersive.squared.model.CatalogTrack
import com.music.spotui.ui.immersive.squared.model.SquaredDetailKind
import com.music.spotui.ui.immersive.squared.model.indexedByTrack
import com.music.spotui.ui.immersive.squared.model.toCatalogTrack
import com.music.spotui.ui.immersive.squared.model.trackKey
import com.music.spotui.ui.immersive.squared.screens.CollectionTrackCache
import com.music.spotui.ui.immersive.squared.screens.newestAddedAt
import com.music.spotui.ui.immersive.squared.screens.toCollectionState
import java.time.Instant
import kotlin.time.measureTimedValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class SquaredListWorkTest {
    private fun song(id: Int) = SongsModel(
        id = id, title = "Song $id", album = "Album", singer = "Ada, Bo", coverUri = "cover", url = "u$id",
        spotifyTrackId = "T$id", rowUid = "r$id", artistIds = listOf("A1", "A2"),
        addedAt = Instant.ofEpochSecond(1_700_000_000L + id).toString(),
    )

    private fun fullMapping(songs: List<SongsModel>) =
        songs.mapIndexed { index, song -> song.toCatalogTrack().copy(sourceIndex = index) }

    private fun oldIndex(songs: List<SongsModel>): Map<String, SongsModel> {
        val map = LinkedHashMap<String, SongsModel>(songs.size)
        for (song in songs) {
            val uri = song.toCatalogTrack().uri
            map.putIfAbsent(uri, song)
            if (song.rowUid.isNotBlank()) map[trackKey(uri, song.rowUid)] = song
        }
        return map
    }

    @Test fun trackIndexKeepsKeysOrderAndDuplicateRows() {
        val repeated = song(2)
        val songs = listOf(
            song(1).copy(rowUid = ""),
            repeated,
            repeated.copy(rowUid = "other"),
            repeated.copy(rowUid = "  "),
            repeated.copy(title = "Last for this row"),
            song(3).copy(url = "episode:E3"),
            song(4).copy(url = "youtube:V4"),
            song(5).copy(url = "file:///music/local.mp3", spotifyTrackId = ""),
        )
        assertEquals(oldIndex(songs).toList(), songs.indexedByTrack().toList())
    }

    @Test fun growingPagesAndFlagChangesReuseTracks() {
        val cache = CollectionTrackCache()
        val songs = listOf(song(1), song(2), song(3))
        val first = cache.map(songs.take(2))
        val page = ContextPageModel("spotify:playlist:P", "playlist", "Mix", "", tracks = songs)
        val tracks = page.toCollectionState(SquaredDetailKind.PLAYLIST, false, false, cache).tracks
        assertSame(first[0], tracks[0])
        assertSame(first[1], tracks[1])
        assertSame(tracks, cache.map(songs))
        assertSame(tracks, page.toCollectionState(SquaredDetailKind.PLAYLIST, true, true, cache).tracks)
        assertEquals(page.toCollectionState(SquaredDetailKind.PLAYLIST, false, false).tracks, tracks)

        val edited = listOf(songs[0].copy(), songs[1].copy(title = "Edited"), songs[2])
        val changed = cache.map(edited)
        assertSame(tracks[0], changed[0])
        assertNotSame(tracks[1], changed[1])
        assertSame(tracks[2], changed[2])
        assertEquals(fullMapping(edited), changed)
    }

    @Test fun removedAndReorderedRowsMatchFullMapping() {
        val cache = CollectionTrackCache()
        val songs = listOf(song(1), song(2), song(3))
        val original = cache.map(songs)
        val removed = listOf(songs[0], songs[2])
        for (page in listOf(removed, removed.reversed(), songs)) {
            assertEquals(fullMapping(page), cache.map(page))
        }
        assertEquals(fullMapping(songs), original)
    }

    private fun oldNewest(tracks: List<CatalogTrack>): String? =
        tracks.mapNotNull { it.addedAt }
            .filter { iso -> runCatching { Instant.parse(iso).epochSecond > 1262304000L }.getOrDefault(false) }
            .maxOrNull()

    @Test fun newestDateMatchesFullScan() {
        fun checkDates(vararg dates: String?) {
            val tracks = dates.map { CatalogTrack(uri = "u", name = "Song", artist = "Ada", addedAt = it) }
            assertEquals(oldNewest(tracks), newestAddedAt(tracks))
        }
        checkDates("2024-06-01T00:00:00Z", "2022-10-10T12:00:00Z", "2024-06-01T00:00:00.900Z")
        checkDates(null, "", "  ", "2021-01-01T00:00:00Z")
        checkDates(null, " ", "")
        checkDates("2021-01-01T00:00:00Z", "zzz", "2023-02-01T00:00:00Z", "bad")
        checkDates("bad")
        checkDates("2009-12-31T23:59:59Z", "1970-01-01T00:00:00Z")
        checkDates("2010-01-01T00:00:00Z")
        checkDates()
    }

    @Test fun timeGrowingPages() {
        val songs = List(5_000) { song(it) }
        val pages = (100..songs.size step 100).map { songs.take(it) }
        fun load(cached: Boolean): List<Pair<Int, String?>> {
            val cache = CollectionTrackCache()
            return pages.map { page ->
                if (cached) {
                    page.indexedByTrack().size to newestAddedAt(cache.map(page))
                } else {
                    oldIndex(page).size to oldNewest(page.map { it.toCatalogTrack() })
                }
            }
        }

        assertEquals(load(false), load(true))
        val old = measureTimedValue { load(false) }
        val new = measureTimedValue { load(true) }
        assertEquals(old.value, new.value)
        println("SQUARED-LISTS old=${old.duration.inWholeMilliseconds}ms new=${new.duration.inWholeMilliseconds}ms")
    }
}
