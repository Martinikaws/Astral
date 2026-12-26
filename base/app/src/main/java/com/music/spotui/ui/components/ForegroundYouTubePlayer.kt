package com.music.spotui.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.myspoti.engine.R
import com.music.spotui.data.entity.PlaybackRoute
import com.music.spotui.data.entity.YouTubePlayerLinks

/** Only mounted after explicit consent, and only while its unobscured player dialog is visible. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ForegroundYouTubePlayer(route: PlaybackRoute.YouTube, onClose: () -> Unit, onLoadFailed: () -> Unit) {
    val links = YouTubePlayerLinks.from(route) ?: return
    val latestClose = rememberUpdatedState(onClose)
    val latestLoadFailed = rememberUpdatedState(onLoadFailed)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current = remember(route) { arrayOfNulls<WebView>(1) }
    DisposableEffect(lifecycle, current) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                current[0]?.apply { onPause(); stopLoading(); loadUrl("about:blank") }
                latestClose.value()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Google requires a player viewport of at least 200 x 200, with controls uncovered.
        if (maxWidth < 200.dp || maxHeight < 200.dp) {
            Text(stringResource(R.string.source_youtube_viewport_unavailable))
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height((maxWidth * (9f / 16f)).coerceIn(200.dp, maxHeight)),
                factory = { context ->
                    WebView(context).also { view ->
                        current[0] = view
                        view.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            javaScriptCanOpenWindowsAutomatically = false
                            setSupportMultipleWindows(false)
                        }
                        val embed = Uri.parse(links.embed)
                        view.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                request.isForMainFrame && request.url != embed &&
                                    !isUserNavigationOnYouTube(request)

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame && current[0] === view) latestLoadFailed.value()
                            }

                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                if (request.isForMainFrame && current[0] === view) latestLoadFailed.value()
                            }

                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                current[0] = null
                                android.os.Handler(android.os.Looper.getMainLooper()).post { latestLoadFailed.value() }
                                return true
                            }
                        }
                        // Android WebView embeds identify themselves with their installed app ID.
                        view.loadUrl(embed.toString(), mapOf("Referer" to "https://${context.packageName}/"))
                    }
                },
                onRelease = { view ->
                    if (current[0] === view) {
                        current[0] = null
                        view.onPause()
                        view.stopLoading()
                        view.loadUrl("about:blank")
                    }
                    view.destroy()
                },
                update = {},
            )
        }
    }
}

private fun isUserNavigationOnYouTube(request: WebResourceRequest): Boolean =
    YouTubePlayerLinks.allowsNavigation(request.url.scheme, request.url.host, request.hasGesture())
