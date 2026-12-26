package com.music.spotui.data.youtubelibrary

import android.app.Activity
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Builds and parses Google consent only; the user-facing host owns the explicit launch. */
internal class AndroidYouTubeAuthorization(activity: Activity) {
    private val client = Identity.getAuthorizationClient(activity)
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(YOUTUBE_READONLY_SCOPE))).build()

    suspend fun authorize(): AuthorizationResult = client.authorize(request).await()

    fun fromResult(data: Intent): AuthorizationResult = client.getAuthorizationResultFromIntent(data)

    suspend fun clearCachedToken(token: String) {
        client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }
}

/** Dedicated no-cookie, no-cache, no-redirect and no-logging GET transport. */
internal class AndroidYouTubeLibraryGet : YouTubeLibraryGet {
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    override suspend fun get(request: YouTubeLibraryRequest): YouTubeLibraryResponse =
        suspendCancellableCoroutine { continuation ->
            val uri = request.uri
            if (uri.scheme != "https" || uri.host != "youtube.googleapis.com" ||
                uri.rawUserInfo != null || uri.port != -1 || uri.rawFragment != null ||
                uri.path !in setOf("/youtube/v3/playlists", "/youtube/v3/playlistItems")) {
                continuation.resumeWithException(IOException("Unsupported YouTube library endpoint"))
                return@suspendCancellableCoroutine
            }
            val call = client.newCall(Request.Builder().url(uri.toASCIIString())
                .header("Authorization", request.authorization).get().build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(IOException("YouTube library request failed"))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { r ->
                            val source = r.body?.source()
                            // Request at most the allowed response plus one byte from the source.
                            if (source?.request(MAX_BODY_BYTES + 1) == true) {
                                throw IOException("YouTube library response too large")
                            }
                            YouTubeLibraryResponse(r.code, source?.readUtf8().orEmpty())
                        }
                    } catch (_: IOException) {
                        continuation.resumeWithException(IOException("YouTube library response unreadable"))
                        return
                    }
                    continuation.resume(result)
                }
            })
        }

    private companion object {
        const val MAX_BODY_BYTES = 2L * 1024 * 1024
    }
}
