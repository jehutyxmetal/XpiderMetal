package com.jehutyx.apps.xpidermetal.ui.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar

/** What Google only tells on its website. */
enum class GeminiPage(@StringRes val title: Int, val url: String) {
    USAGE(R.string.gemini_usage_open, "https://aistudio.google.com/usage"),
    BILLING(R.string.gemini_credits_open, "https://aistudio.google.com/billing")
}

private enum class Problem(@StringRes val text: Int) {
    SIGN_IN_REJECTED(R.string.web_sign_in_rejected),
    NOT_LOADED(R.string.web_not_loaded)
}

/** The page inside the app. Google may not let sign in here, and then it can be opened in the browser. */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeminiWebScreen(page: GeminiPage, onBack: () -> Unit) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var host by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Problem?>(null) }

    BackHandler {
        val shown = webView
        if (shown != null && shown.canGoBack()) shown.goBack() else onBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(stringResource(page.title), style = MaterialTheme.typography.titleMedium)
                    // Whose page it is, before writing a password in it
                    Text(
                        text = host,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
            },
            actions = {
                IconButton(onClick = { webView?.reload() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.browser_reload))
                }
                IconButton(onClick = { openInBrowser(context, page.url) }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.web_open_browser))
                }
            }
        )
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        problem?.let { current ->
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(current.text), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { openInBrowser(context, page.url) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.web_open_browser))
                }
            }
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webViewClient = object : WebViewClient() {
                        /** Other apps are never opened from here. */
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme != "https"

                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            problem = null
                            host = Uri.parse(url).host.orEmpty()
                        }

                        /** Also when the page changes its address without loading another one. */
                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                            host = Uri.parse(url).host.orEmpty()
                            if (isRejectedSignIn(url)) problem = Problem.SIGN_IN_REJECTED
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) problem = Problem.NOT_LOADED
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(page.url)
                    webView = this
                }
            },
            onRelease = {
                webView = null
                it.destroy()
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .imePadding()
                .navigationBarsPadding()
        )
    }
}

/** Google refuses some accounts inside other apps, to protect their passwords. */
private fun isRejectedSignIn(url: String): Boolean {
    val uri = Uri.parse(url)
    return uri.host == "accounts.google.com" &&
        (uri.path.orEmpty().contains("/signin/rejected") || url.contains("disallowed_useragent"))
}

/** As a tab over the app if the browser can, with the session that the user already has there. */
private fun openInBrowser(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
    runCatching { context.startActivity(intent) }
}
