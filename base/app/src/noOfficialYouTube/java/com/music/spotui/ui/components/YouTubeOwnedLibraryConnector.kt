package com.music.spotui.ui.components

import androidx.compose.runtime.Composable
import com.music.spotui.data.entity.LibraryVisibility

@Composable
internal fun YouTubeOwnedLibraryConnector(visibility: LibraryVisibility) =
    UnconfiguredYouTubeOwnedLibraryConnector(visibility)
