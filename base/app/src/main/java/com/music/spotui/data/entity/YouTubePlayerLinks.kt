package com.music.spotui.data.entity

internal data class YouTubePlayerLinks(val embed: String, val music: String) {
    companion object {
        const val MUSIC_LIBRARY = "https://music.youtube.com/library/playlists"
        const val GOOGLE_PRIVACY = "https://policies.google.com/privacy"

        fun from(route: PlaybackRoute.YouTube): YouTubePlayerLinks? {
            if (PlaybackRoute.from(route.uri) != route) return null
            return YouTubePlayerLinks(
                "https://www.youtube.com/embed/${route.videoId}?autoplay=0&playsinline=1",
                "https://music.youtube.com/watch?v=${route.videoId}",
            )
        }

        /** Normalize one explicitly entered HTTPS video link; never open or resolve the input URL. */
        fun parseVideoLink(text: String): PlaybackRoute.YouTube? {
            val input = text.trim()
            if (input.length > 4096) return null
            val uri = runCatching { java.net.URI(input) }.getOrNull() ?: return null
            val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.rawUserInfo != null ||
                uri.port !in setOf(-1, 443) ||
                !(uri.rawAuthority.equals(host, ignoreCase = true) ||
                    uri.rawAuthority.equals("$host:443", ignoreCase = true))) return null
            val videoValues = uri.rawQuery.orEmpty().split('&').mapNotNull { parameter ->
                val key = runCatching { java.net.URLDecoder.decode(parameter.substringBefore('='), "UTF-8") }.getOrNull()
                parameter.substringAfter('=', "").takeIf { key == "v" }
            }
            val id = when (host) {
                "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com" ->
                    if (uri.rawPath == "/watch") videoValues.singleOrNull() else null
                "youtu.be" -> if (videoValues.isEmpty()) uri.rawPath?.removePrefix("/") else null
                else -> null
            } ?: return null
            return PlaybackRoute.from("youtube:$id") as? PlaybackRoute.YouTube
        }

        /** Only user-initiated main-frame navigation within YouTube is permitted in the player. */
        fun allowsNavigation(scheme: String?, host: String?, userGesture: Boolean) =
            userGesture && scheme == "https" && host in setOf("www.youtube.com", "youtube.com", "music.youtube.com")
    }
}
