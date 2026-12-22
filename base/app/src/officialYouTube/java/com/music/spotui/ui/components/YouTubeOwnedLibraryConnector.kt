package com.music.spotui.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myspoti.engine.BuildConfig
import app.myspoti.engine.R
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.music.spotui.data.entity.LibrarySource
import com.music.spotui.data.entity.LibraryVisibility
import com.music.spotui.data.youtubelibrary.AndroidYouTubeAuthorization
import com.music.spotui.data.youtubelibrary.AndroidYouTubeLibraryGet
import com.music.spotui.data.youtubelibrary.YouTubeConsentGate
import com.music.spotui.data.youtubelibrary.YouTubeLibraryApi
import com.music.spotui.data.youtubelibrary.YouTubeLibraryController
import com.music.spotui.data.youtubelibrary.YouTubeLibraryRepository
import com.music.spotui.data.youtubelibrary.YouTubeLibraryState
import com.music.spotui.data.youtubelibrary.canOfferOfficialYouTube
import com.music.spotui.di.SongPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun YouTubeOwnedLibraryConnector(visibility: LibraryVisibility) {
    if (visibility.source != LibrarySource.YOUTUBE_MUSIC) return
    val context = LocalContext.current
    val activity = context.activityOrNull()
    val brand = remember(context) {
        context.resources.getIdentifier("official_youtube_connector_brand", "drawable", context.packageName)
    }
    val hasPlayServices = remember(context) {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }
    if (activity == null || !BuildConfig.DEBUG || !canOfferOfficialYouTube(
            BuildConfig.OFFICIAL_YOUTUBE_REGISTERED_PACKAGE, context.packageName, hasPlayServices, brand != 0,
        )
    ) {
        UnconfiguredYouTubeOwnedLibraryConnector(visibility)
        return
    }

    val gate = remember(activity) { YouTubeConsentGate() }
    val auth = remember(activity) { AndroidYouTubeAuthorization(activity) }
    val scope = rememberCoroutineScope()
    val controller = remember(activity, scope) {
        YouTubeLibraryController(YouTubeLibraryRepository(YouTubeLibraryApi(AndroidYouTubeLibraryGet())), scope)
    }
    val library by controller.library.collectAsState()
    val detail by controller.detail.collectAsState()
    var pending by remember(activity) { mutableStateOf<Long?>(null) }
    var consentFailed by remember(activity) { mutableStateOf(false) }

    fun fail(id: Long) {
        if (!gate.isPending(id)) return
        gate.deny(id)
        pending = null
        consentFailed = true
    }

    fun accept(id: Long, result: AuthorizationResult) {
        if (!gate.isPending(id)) return
        val bearer = gate.accept(id, result.grantedScopes.orEmpty(), result.accessToken)
        pending = null
        consentFailed = bearer == null
        if (bearer != null) controller.connect(bearer)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { reply ->
        val id = pending ?: return@rememberLauncherForActivityResult
        val data = reply.data
        if (reply.resultCode != Activity.RESULT_OK || data == null) {
            fail(id)
        } else {
            try {
                accept(id, auth.fromResult(data))
            } catch (_: Exception) {
                fail(id)
            }
        }
    }

    fun connect() {
        if (pending != null) return
        consentFailed = false
        controller.disconnect()
        val previous = gate.invalidateAndTakeToken()
        val id = gate.begin()
        pending = id
        scope.launch {
            try {
                // A stale token may be cached by Play Services. Clear it only as part of this explicit retry.
                if (previous != null) auth.clearCachedToken(previous)
                val result = auth.authorize()
                if (!gate.isPending(id)) return@launch
                if (result.hasResolution()) {
                    val intent = result.pendingIntent ?: run { fail(id); return@launch }
                    launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                } else accept(id, result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                fail(id)
            }
        }
    }

    fun disconnect() {
        pending = null
        val previous = gate.invalidateAndTakeToken()
        controller.disconnect()
        consentFailed = false
        if (previous != null) scope.launch {
            try {
                auth.clearCachedToken(previous)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Local state is already cleared. This does not claim Google consent was revoked.
            }
        }
    }

    DisposableEffect(controller) {
        onDispose {
            gate.invalidate()
            controller.disconnect()
        }
    }
    if (pending != null) Text(stringResource(R.string.official_youtube_authorizing))
    if (consentFailed) Text(stringResource(R.string.official_youtube_authorization_unavailable))
    YouTubeOwnedPlaylistShelf(
        state = library,
        detail = detail,
        visibility = visibility,
        onOpenPlaylist = controller::openPlaylist,
        onClosePlaylist = controller::closePlaylist,
        // Existing user-confirmed official playback action, never an automatic queue/handoff.
        onOpenVideo = { SongPlayer.playSong(it.uri, alone = true) },
        onAuthorize = if (pending == null) ::connect else null,
        onRetry = controller::refresh,
        youtubeAttribution = {
            Image(painterResource(brand), stringResource(R.string.official_youtube_attribution), Modifier.height(24.dp))
        },
    )
    if (library != YouTubeLibraryState.Disconnected) {
        TextButton(onClick = ::disconnect) { Text(stringResource(R.string.official_youtube_disconnect)) }
    }
    TextButton(onClick = {
        disconnect()
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/permissions")))
        } catch (_: ActivityNotFoundException) {
            consentFailed = true
        }
    }) { Text(stringResource(R.string.official_youtube_manage_permissions)) }
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.activityOrNull()
    else -> null
}
