package com.jehutyx.apps.xpidermetal.ui.youtube

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.view.View
import com.jehutyx.apps.xpidermetal.ui.web.LocalWebPages
import com.jehutyx.apps.xpidermetal.ui.web.openInItsApp
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.ui.settings.findActivity

/** The player that YouTube offers for other apps, with its own controls. It stops when the app is left. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubePlayer(videoId: String, onError: () -> Unit, modifier: Modifier = Modifier) {
    val activity = LocalContext.current.findActivity()
    val currentOnError by rememberUpdatedState(onError)
    val currentOpenPage by rememberUpdatedState(LocalWebPages.current)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var fullScreen by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    BackHandler(enabled = fullScreen != null) { fullScreen?.onCustomViewHidden() }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, webView) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) webView?.onPause()
            if (event == Lifecycle.Event.ON_RESUME) webView?.onResume()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    AndroidView(
        factory = { context ->
            WebView(context).apply {
                // With the usual ones the page doesn't know its height, and the player would have none
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // It was already tapped to get here
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = object : WebViewClient() {
                    /** The page only has the player: its links open outside. */
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        when (request.url.scheme) {
                            ERROR_SCHEME -> currentOnError()
                            "https" -> request.url.toString().let { if (!openInItsApp(context, it)) currentOpenPage(it) }
                        }
                        return true
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        // Without the script of the player there is nothing to see
                        if (request.url.toString() == PLAYER_SCRIPT) currentOnError()
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    private var shown: View? = null

                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        if (activity == null || shown != null) return callback.onCustomViewHidden()
                        shown = view
                        fullScreen = callback
                        view.setBackgroundColor(Color.BLACK)
                        activity.showFullScreen(view)
                    }

                    override fun onHideCustomView() {
                        shown?.let { activity?.hideFullScreen(it) }
                        shown = null
                        fullScreen = null
                    }
                }
                webView = this
            }
        },
        update = { view ->
            if (view.tag != videoId) {
                view.tag = videoId
                view.loadDataWithBaseURL(ORIGIN, playerPage(videoId), "text/html", "utf-8", null)
            }
        },
        onRelease = {
            // Also gives back the bars and the orientation
            it.webChromeClient?.onHideCustomView()
            webView = null
            it.destroy()
        },
        modifier = modifier
    )
}

private fun Activity.showFullScreen(view: View) {
    (window.decorView as ViewGroup).addView(
        view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )
    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    with(WindowCompat.getInsetsController(window, view)) {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
}

private fun Activity.hideFullScreen(view: View) {
    (window.decorView as ViewGroup).removeView(view)
    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
}

/** YouTube asks each app to say which one it is, and doesn't play without it. */
private const val ORIGIN = "https://${BuildConfig.APPLICATION_ID}"
private const val ERROR_SCHEME = "player-error"
private const val PLAYER_SCRIPT = "https://www.youtube.com/iframe_api"

/** @param videoId only letters, digits, - and _ */
private fun playerPage(videoId: String) = """
    <!DOCTYPE html>
    <html>
    <head>
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="referrer" content="strict-origin-when-cross-origin">
    <style>html, body, #player { margin: 0; width: 100%; height: 100%; background: #000; border: 0; overflow: hidden }</style>
    </head>
    <body>
    <div id="player"></div>
    <script>
    function onYouTubeIframeAPIReady() {
        new YT.Player('player', {
            width: '100%', height: '100%', videoId: '$videoId',
            playerVars: { autoplay: 1, playsinline: 1, rel: 0, origin: '$ORIGIN' },
            events: { onError: function (e) { location.href = '$ERROR_SCHEME://' + e.data } }
        });
    }
    </script>
    <script src="$PLAYER_SCRIPT"></script>
    </body>
    </html>
""".trimIndent()
