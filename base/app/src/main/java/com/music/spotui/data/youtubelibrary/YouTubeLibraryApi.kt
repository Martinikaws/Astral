package com.music.spotui.data.youtubelibrary

import java.net.URI
import java.net.URLEncoder
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** Unwired boundary. Any future transport must use HTTPS and must not follow redirects or log headers/bodies. */
internal fun interface YouTubeLibraryGet {
    suspend fun get(request: YouTubeLibraryRequest): YouTubeLibraryResponse
}

internal class YouTubeLibraryRequest internal constructor(
    val uri: URI,
    val authorization: String,
) {
    override fun toString(): String = "YouTubeLibraryRequest(GET, youtube.googleapis.com, headers redacted)"
}

internal data class YouTubeLibraryResponse(val status: Int, val body: String) {
    override fun toString(): String = "YouTubeLibraryResponse(status=$status, body redacted)"
}

internal class YouTubeLibraryApi(private val get: YouTubeLibraryGet) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun playlists(bearer: YouTubeLibraryBearer, cursor: String?): YouTubeLibraryPage<YouTubePlaylistDto> =
        read(bearer, Endpoint.PLAYLISTS, listOf("part" to "snippet,contentDetails", "mine" to "true"), cursor)

    suspend fun items(
        bearer: YouTubeLibraryBearer, playlist: OwnedYouTubePlaylistId, cursor: String?,
    ): YouTubeLibraryPage<YouTubePlaylistItemDto> =
        read(bearer, Endpoint.ITEMS, listOf(
            "part" to "snippet,contentDetails,status", "playlistId" to playlist.value,
        ), cursor)

    private enum class Endpoint(val path: String) { PLAYLISTS("playlists"), ITEMS("playlistItems") }

    private suspend inline fun <reified T> read(
        bearer: YouTubeLibraryBearer, endpoint: Endpoint, params: List<Pair<String, String>>, cursor: String?,
    ): YouTubeLibraryPage<T> {
        val token = bearer.accessToken()?.takeIf { it.length in 1..8192 && TOKEN.matches(it) }
            ?: throw YouTubeLibraryException(YouTubeLibraryFailure.AUTH_REQUIRED)
        coroutineContext.ensureActive()
        val query = params + ("maxResults" to "50") + listOfNotNull(cursor?.let { "pageToken" to it })
        val encoded = query.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
        val request = YouTubeLibraryRequest(
            URI("https://youtube.googleapis.com/youtube/v3/${endpoint.path}?$encoded"), "Bearer $token",
        )
        val response = try {
            get.get(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw YouTubeLibraryException(YouTubeLibraryFailure.UNAVAILABLE)
        }
        coroutineContext.ensureActive()
        when (response.status) {
            200 -> Unit
            401 -> throw YouTubeLibraryException(YouTubeLibraryFailure.AUTH_REQUIRED)
            403 -> {
                val reason = runCatching { json.decodeFromString<GoogleError>(response.body) }
                    .getOrNull()?.error?.errors.orEmpty().map { it.reason }
                val quota = reason.any { it in QUOTA_REASONS }
                throw YouTubeLibraryException(if (quota) YouTubeLibraryFailure.QUOTA else YouTubeLibraryFailure.FORBIDDEN)
            }
            404 -> throw YouTubeLibraryException(YouTubeLibraryFailure.NOT_FOUND)
            429 -> throw YouTubeLibraryException(YouTubeLibraryFailure.QUOTA)
            else -> throw YouTubeLibraryException(YouTubeLibraryFailure.UNAVAILABLE)
        }
        return try {
            json.decodeFromString(response.body)
        } catch (_: SerializationException) {
            // Do not retain parse exceptions: their messages may include private provider content.
            throw YouTubeLibraryException(YouTubeLibraryFailure.INVALID_RESPONSE)
        }
    }

    private companion object {
        val TOKEN = Regex("[A-Za-z0-9._~+/-]{1,8192}=*")
        val QUOTA_REASONS = setOf("quotaExceeded", "dailyLimitExceeded", "rateLimitExceeded", "userRateLimitExceeded")
    }
}

@Serializable
internal data class YouTubeLibraryPage<T>(val items: List<T>, val nextPageToken: String? = null)

@Serializable
internal data class YouTubePlaylistDto(
    val id: String? = null,
    val snippet: YouTubePlaylistSnippet? = null,
    val contentDetails: YouTubePlaylistContent? = null,
)

@Serializable
internal data class YouTubePlaylistSnippet(val title: String? = null)

@Serializable
internal data class YouTubePlaylistContent(val itemCount: Int? = null)

@Serializable
internal data class YouTubePlaylistItemDto(
    val id: String? = null,
    val snippet: YouTubePlaylistItemSnippet? = null,
    val contentDetails: YouTubePlaylistItemContent? = null,
)

@Serializable
internal data class YouTubePlaylistItemSnippet(
    val title: String? = null, val playlistId: String? = null, val position: Int? = null,
)

@Serializable
internal data class YouTubePlaylistItemContent(val videoId: String? = null)

@Serializable
private data class GoogleError(val error: GoogleErrorBody? = null)

@Serializable
private data class GoogleErrorBody(val errors: List<GoogleErrorReason> = emptyList())

@Serializable
private data class GoogleErrorReason(val reason: String? = null)
