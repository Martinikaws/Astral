package com.music.spotui.data.entity

/** Playback keys are provider-qualified. A YouTube id is never a Spotify track id. */
internal sealed interface PlaybackRoute {
    val uri: String

    data class YouTube(val videoId: String) : PlaybackRoute {
        override val uri get() = "youtube:$videoId"
        val watchUrl get() = "https://www.youtube.com/watch?v=$videoId"
    }

    data class Spotify(val trackId: String) : PlaybackRoute {
        override val uri get() = "spotify:track:$trackId"
    }

    companion object {
        const val YOUTUBE_SCHEME = "youtube"
        private val videoId = Regex("[A-Za-z0-9_-]{11}")
        private val spotifyId = Regex("[A-Za-z0-9]{22}")

        fun from(key: String): PlaybackRoute? = when {
            key.startsWith("youtube:", ignoreCase = true) ->
                key.substringAfter(':').takeIf(videoId::matches)?.let(::YouTube)
            key.startsWith("spotify:track:") ->
                key.removePrefix("spotify:track:").substringBefore('|')
                    .takeIf(spotifyId::matches)?.let(::Spotify)
            else -> null
        }

        fun forSong(song: SongsModel): PlaybackRoute? =
            if (song.isYouTube) from(song.url)
            else from("spotify:track:${song.spotifyTrackId}") ?: from(song.url)
    }
}
