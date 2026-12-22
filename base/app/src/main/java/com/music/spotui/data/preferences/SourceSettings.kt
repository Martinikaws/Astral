package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.spotui.data.entity.LibraryPlaylistKey
import com.music.spotui.data.entity.LibrarySource
import com.music.spotui.data.entity.LibraryVisibility
import com.music.spotui.data.entity.PlaybackSource
import com.music.spotui.di.Graph

internal object SourceSettings {
    private val prefs by lazy { Graph.app.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE) }

    var playback by mutableStateOf(PlaybackSource.fromKey(prefs.getString("playback_source_v1", null)))
        private set

    var library by mutableStateOf(LibraryVisibility(
        LibrarySource.fromKey(prefs.getString("library_source_v1", null)),
        prefs.getStringSet("hidden_library_playlists_v1", emptySet()).orEmpty().toSet(),
    ))
        private set

    fun choosePlayback(value: PlaybackSource) {
        playback = value
        prefs.edit().putString("playback_source_v1", value.key).apply()
    }

    fun setLibrary(value: LibrarySource) {
        library = library.copy(source = value)
        prefs.edit().putString("library_source_v1", value.key).apply()
    }

    fun hide(key: LibraryPlaylistKey, hidden: Boolean) {
        library = library.withHidden(key, hidden)
        prefs.edit().putStringSet("hidden_library_playlists_v1", library.hidden).apply()
    }
}
