package com.music.spotui.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.spotui.data.youtubelibrary.OwnedYouTubePlaylistId
import com.music.spotui.data.youtubelibrary.YouTubeLibraryBearer
import com.music.spotui.data.youtubelibrary.YouTubeLibraryController
import com.music.spotui.data.youtubelibrary.YouTubeLibraryRepository

/** The default constructor has no transport, authorization client, or live network path. */
internal class YouTubeOwnedLibraryViewModel(
    repository: YouTubeLibraryRepository? = null,
) : ViewModel() {
    private val controller = YouTubeLibraryController(repository, viewModelScope)
    val library = controller.library
    val detail = controller.detail

    fun connectAuthorizedSession(session: YouTubeLibraryBearer) = controller.connect(session)
    fun disconnect() = controller.disconnect()
    fun refresh() = controller.refresh()
    fun openPlaylist(id: OwnedYouTubePlaylistId) = controller.openPlaylist(id)
    fun closePlaylist() = controller.closePlaylist()
}
