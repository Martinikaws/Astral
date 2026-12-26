package com.music.spotui.data.youtubelibrary

import com.music.spotui.data.entity.LibrarySource
import com.music.spotui.data.entity.LibraryVisibility
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface YouTubeLibraryState {
    data object SetupRequired : YouTubeLibraryState
    data object Disconnected : YouTubeLibraryState
    data object Loading : YouTubeLibraryState
    data class Ready(val library: OwnedYouTubeLibrary) : YouTubeLibraryState
    data class Failed(val failure: YouTubeLibraryFailure) : YouTubeLibraryState
}

internal sealed interface YouTubePlaylistState {
    data object Closed : YouTubePlaylistState
    data class Loading(val playlist: OwnedYouTubePlaylist) : YouTubePlaylistState
    data class Ready(val playlist: OwnedYouTubePlaylist, val items: List<OwnedYouTubePlaylistItem>) : YouTubePlaylistState
    data class Failed(val playlist: OwnedYouTubePlaylist, val failure: YouTubeLibraryFailure) : YouTubePlaylistState
}

/** Caller confines changes to one UI dispatcher. Account data is in memory only. */
internal class YouTubeLibraryController(
    private val repository: YouTubeLibraryRepository?,
    private val scope: CoroutineScope,
) {
    private val idle = if (repository == null) YouTubeLibraryState.SetupRequired else YouTubeLibraryState.Disconnected
    private val _library = MutableStateFlow<YouTubeLibraryState>(idle)
    val library = _library.asStateFlow()
    private val _detail = MutableStateFlow<YouTubePlaylistState>(YouTubePlaylistState.Closed)
    val detail = _detail.asStateFlow()

    private var bearer: YouTubeLibraryBearer? = null
    private var libraryJob: Job? = null
    private var itemsJob: Job? = null
    private var libraryGeneration = 0L
    private var detailGeneration = 0L

    fun connect(session: YouTubeLibraryBearer) {
        if (repository == null) return
        disconnect()
        bearer = session
        refresh()
    }

    /** Clears local data immediately; actual provider consent revocation belongs to the future OAuth adapter. */
    fun disconnect() {
        libraryGeneration++
        libraryJob?.cancel()
        bearer = null
        closePlaylist()
        _library.value = idle
    }

    fun refresh() {
        val provider = repository ?: return
        val session = bearer ?: return
        val generation = ++libraryGeneration
        libraryJob?.cancel()
        closePlaylist()
        _library.value = YouTubeLibraryState.Loading
        libraryJob = scope.launch {
            val result = try {
                YouTubeLibraryState.Ready(provider.owned(session))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: YouTubeLibraryException) {
                YouTubeLibraryState.Failed(e.failure)
            }
            if (generation == libraryGeneration && bearer === session) {
                if (result is YouTubeLibraryState.Failed && result.failure == YouTubeLibraryFailure.AUTH_REQUIRED) {
                    bearer = null
                }
                _library.value = result
            }
        }
    }

    fun openPlaylist(id: OwnedYouTubePlaylistId) {
        val provider = repository ?: return
        val session = bearer ?: return
        // Do not open an arbitrary ID supplied by another host, an old account, or an external link.
        val playlist = (_library.value as? YouTubeLibraryState.Ready)
            ?.library?.playlists?.firstOrNull { it.id == id } ?: return
        val connection = libraryGeneration
        val generation = ++detailGeneration
        itemsJob?.cancel()
        _detail.value = YouTubePlaylistState.Loading(playlist)
        itemsJob = scope.launch {
            val result = try {
                YouTubePlaylistState.Ready(playlist, provider.items(session, id))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: YouTubeLibraryException) {
                YouTubePlaylistState.Failed(playlist, e.failure)
            }
            if (generation != detailGeneration || connection != libraryGeneration || bearer !== session) return@launch
            if (result is YouTubePlaylistState.Failed && result.failure == YouTubeLibraryFailure.AUTH_REQUIRED) {
                bearer = null
                _library.value = YouTubeLibraryState.Failed(YouTubeLibraryFailure.AUTH_REQUIRED)
                _detail.value = YouTubePlaylistState.Closed
            } else {
                _detail.value = result
            }
        }
    }

    fun closePlaylist() {
        detailGeneration++
        itemsJob?.cancel()
        _detail.value = YouTubePlaylistState.Closed
    }
}

/** The integrated app has no configured official provider. Never expose a pretend connection. */
internal fun unconfiguredOwnedYouTubeShelfState(source: LibrarySource): YouTubeLibraryState? =
    if (source == LibrarySource.YOUTUBE_MUSIC) YouTubeLibraryState.SetupRequired else null

/** Real provider metadata appears only in its independent source surface. */
internal fun OwnedYouTubeLibrary.visibleOwnedPlaylists(visibility: LibraryVisibility): List<OwnedYouTubePlaylist> =
    if (visibility.source == LibrarySource.YOUTUBE_MUSIC) playlists.filter { visibility.shows(it.key) }
    else emptyList()
