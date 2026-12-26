package com.music.spotui.data.entity

internal enum class PlaybackSource(val key: String) {
    FOLLOW_TRACK("follow_track"), SPOTIFY("spotify"), YOUTUBE_MUSIC("youtube_music");

    /** Local files are independent of streaming-source preferences. */
    fun decision(route: PlaybackRoute?): SourceDecision = when (route) {
        null -> SourceDecision.EXISTING_PLAYBACK
        is PlaybackRoute.Spotify ->
            if (this == YOUTUBE_MUSIC) SourceDecision.UNAVAILABLE else SourceDecision.EXISTING_PLAYBACK
        is PlaybackRoute.YouTube ->
            if (this == SPOTIFY) SourceDecision.UNAVAILABLE else SourceDecision.EXPLICIT_YOUTUBE_HANDOFF
    }

    /** Context-only Spotify requests still count as Spotify even when no track key is available. */
    fun decisionForRequest(key: String, contextUri: String? = null, route: PlaybackRoute? = PlaybackRoute.from(key)) =
        if (route == null && this == YOUTUBE_MUSIC &&
            (key.startsWith("spotify:") || contextUri.orEmpty().startsWith("spotify:"))) SourceDecision.UNAVAILABLE
        else decision(route)

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: FOLLOW_TRACK
    }
}

internal enum class SourceDecision {
    EXISTING_PLAYBACK,
    EXPLICIT_YOUTUBE_HANDOFF,
    UNAVAILABLE,
}

internal enum class PlaylistProvider(val key: String) {
    SPOTIFY("spotify"), YOUTUBE_MUSIC("youtube_music"), LOCAL("local"),
}

internal enum class HandoffReadiness { WAIT, READY }

/** Optimistic UI playback alone is not evidence that the old source is silent. */
internal fun handoffReadiness(pendingStart: Boolean, audibleOrBuffering: Boolean) =
    if (pendingStart || audibleOrBuffering) HandoffReadiness.WAIT else HandoffReadiness.READY

/** Provider and ID together are the key; identical raw IDs are not merged. */
internal data class LibraryPlaylistKey(val provider: PlaylistProvider, val id: String) {
    val storageKey get() = "${provider.key}:$id"
}

internal enum class LibrarySource(val key: String) {
    SPOTIFY("spotify"), YOUTUBE_MUSIC("youtube_music"), BOTH("both");

    fun includes(provider: PlaylistProvider) = when (provider) {
        PlaylistProvider.SPOTIFY -> this != YOUTUBE_MUSIC
        PlaylistProvider.YOUTUBE_MUSIC -> this != SPOTIFY
        PlaylistProvider.LOCAL -> true
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: BOTH
    }
}

internal data class LibraryVisibility(
    val source: LibrarySource = LibrarySource.BOTH,
    val hidden: Set<String> = emptySet(),
) {
    fun shows(key: LibraryPlaylistKey) = source.includes(key.provider) && key.storageKey !in hidden

    fun withHidden(key: LibraryPlaylistKey, hide: Boolean) = copy(
        hidden = if (hide) hidden + key.storageKey else hidden - key.storageKey,
    )
}
