package com.music.spotui.ui.viewmodel

import com.music.spotui.di.Graph
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.SearchResults
import com.music.spotui.data.entity.SourceDecision
import com.music.spotui.data.preferences.SourceSettings
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.preferences.YouTubeSearchPref
import com.music.spotui.di.CurrentSongState
import com.music.spotui.di.SongPlayer
import com.music.spotui.ui.repository.AppRepository
import com.music.spotui.video.MixedSearch
import com.music.spotui.video.YouTubeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A rejected result is routed only for its notice; no radio or optimistic UI is started. */
internal fun dispatchSearchResult(
    decision: SourceDecision,
    request: () -> Unit,
    startRadio: () -> Unit,
    updateNowPlaying: () -> Unit,
) {
    if (decision != SourceDecision.EXISTING_PLAYBACK) {
        request()
        return
    }
    startRadio()
    request()
    updateNowPlaying()
}

class SearchViewModel constructor(private val repository: AppRepository = Graph.repository, private val currentSongState: CurrentSongState = Graph.currentSongState) : ViewModel() {

    private val _songs : MutableStateFlow<Response<List<SongsModel>>> = MutableStateFlow(Response.Loading())
    val songs : StateFlow<Response<List<SongsModel>>> = _songs

    private val _results : MutableStateFlow<Response<SearchResults>> = MutableStateFlow(Response.Success(SearchResults()))
    val results : StateFlow<Response<SearchResults>> = _results

    val likeState = currentSongState.likeState

    val currentSongId: State<Int> get() = currentSongState.songId


    fun updateLikeState(likeState : Boolean){
        currentSongState.updateLikeState(likeState)
    }

    private var searchJob: Job? = null

    /** What is typed and the chip picked: kept here so they are still there back from a result. */
    var query by androidx.compose.runtime.mutableStateOf("")
    var filter by androidx.compose.runtime.mutableStateOf(com.music.spotui.ui.screens.SearchFilter.Top)

    /** Runs the last search again (after an error). */
    fun retry() = search(query)

    init {
        // Start empty — results come from live searches, not the rate-limited
        // personalized top-tracks feed (which returned 429 and blanked the screen).
        _songs.value = Response.Success(emptyList())
        viewModelScope.launch {
            androidx.compose.runtime.snapshotFlow { YouTubeSearchPref.on }.drop(1).collect {
                if (query.isNotBlank()) search(query)
            }
        }
    }

    fun updateQueue(songs: List<SongsModel>) = currentSongState.updateQueue(songs)

    /**
     * Start playback of a single search result as a *radio*, the way Spotify does:
     * the queue becomes just this track, then Spotify-recommended tracks (seeded from
     * it) are appended as they load — instead of queuing the rest of the search list
     * (which made playback "just go down the search results"). The append is skipped
     * if the user has since started something else.
     */
    fun startRadioFromSong(song: SongsModel) {
        currentSongState.updateQueue(listOf(song))
        val seed = song.spotifyTrackId
        if (song.isYouTube || seed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val recs = repository.provideRecommendations(listOf(seed))
            val current = currentSongState.queue.value
            // Only extend if this radio is still the active queue (user didn't tap away).
            if (current.size == 1 && current.first().id == song.id) {
                val fresh = recs.filter { it.id != song.id }
                if (fresh.isNotEmpty()) currentSongState.updateQueue(current + fresh)
            }
        }
    }

    fun playResult(song: SongsModel, context: android.content.Context) {
        if (song.isYouTube) {
            val songs = (_results.value as? Response.Success)?.data?.songs.orEmpty()
            SongPlayer.playSong(song.url, context, songs = songs.takeIf { song in it } ?: listOf(song), alone = true)
            return
        }
        dispatchSearchResult(
            decision = SourceSettings.playback.decisionForRequest(song.url),
            request = { SongPlayer.playSong(song.url, context, songs = listOf(song), alone = true) },
            startRadio = { startRadioFromSong(song) },
            updateNowPlaying = { updateSongState(song.coverUri, song.title, song.singer, true, song.id, 0, song.album) },
        )
    }

    fun updateSongState(coverUri: String, title: String, singer: String, playingState: Boolean, songId : Int, songIndex : Int = 0, album : String = "") {
        currentSongState.updateSongState(coverUri, title, singer, playingState, songId, songIndex, album)
    }

    fun search(query: String) {
        this.query = query
        searchJob?.cancel()
        if (query.isBlank()) {
            publish(Response.Success(SearchResults()))
            return
        }
        val cached = RecentSearches.get(query)
        cached?.let { publish(Response.Success(it)) }
        // Keep previous Spotify results during the debounce, but never show another query's YouTube results.
        if (cached == null) (_results.value as? Response.Success)?.data?.let { before ->
            if (before.songs.any { it.isYouTube }) publish(Response.Success(before.copy(songs = before.songs.filterNot { it.isYouTube })))
        }
        val searchYouTube = YouTubeSearchPref.on
        searchJob = viewModelScope.launch {
            delay(300)
            var spotify: Response<SearchResults> = cached?.let { Response.Success(it) } ?: Response.Loading()
            var youtube = emptyList<SongsModel>()
            fun merge() {
                val base = (spotify as? Response.Success)?.data
                val extra = MixedSearch.exclusiveSongs(base?.songs.orEmpty(), youtube)
                // Wait for Spotify's track response before showing YouTube, so duplicates never flash.
                when {
                    base != null -> publish(Response.Success(base.copy(songs = base.songs + extra)))
                    spotify is Response.Error && extra.isNotEmpty() -> publish(Response.Success(SearchResults(songs = extra)))
                    spotify !is Response.Loading || (_results.value as? Response.Success)?.data.let { it == null || it == SearchResults() } ->
                        publish(spotify)
                }
            }
            if (searchYouTube && !com.music.spotui.data.DataSaver.active) launch {
                youtube = withTimeoutOrNull(12_000) { YouTubeSource.searchTracks(query) }.orEmpty()
                merge()
            }
            if (cached == null) {
                repository.searchEverything(query).flowOn(Dispatchers.IO).collect { result ->
                    spotify = result
                    merge()
                }
                (spotify as? Response.Success)?.data?.let { RecentSearches.put(query, it) }
            }
        }
    }

    private fun publish(result: Response<SearchResults>) {
        _results.value = result
        _songs.value = when (result) {
            is Response.Success -> Response.Success(result.data.songs)
            is Response.Error -> Response.Error(result.error)
            is Response.Loading -> Response.Loading()
        }
    }

    /** The last searches by their text, for a few minutes; shared by every instance. */
    private object RecentSearches {
        private const val KEEP = 20
        private const val FRESH_MS = 3 * 60_000L
        private val map = object : LinkedHashMap<String, Pair<Long, SearchResults>>(24, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, SearchResults>>) = size > KEEP
        }

        @Synchronized fun get(query: String): SearchResults? =
            map[key(query)]?.takeIf { System.currentTimeMillis() - it.first < FRESH_MS }?.second

        @Synchronized fun put(query: String, results: SearchResults) {
            if (results != SearchResults()) map[key(query)] = System.currentTimeMillis() to results
        }

        private fun key(query: String) = query.trim().lowercase()
    }
}
