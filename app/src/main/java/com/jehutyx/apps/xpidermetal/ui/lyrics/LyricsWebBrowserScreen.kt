package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.compose.material.icons.automirrored.filled.Undo
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HeadlessWebScraperProvider
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import java.net.URLEncoder

/**
 * Integrated WebView browser for fetching lyrics from any web page without official APIs
 * (Genius, Encyclopaedia Metallum, DarkLyrics, AZLyrics, custom sites, Google/DuckDuckGo):
 * one button takes what the user selected or, without a selection, what looks like the lyrics.
 * If nothing does, the user points at them with a tap.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsWebBrowserScreen(
    trackId: Long,
    viewModel: LyricsSearchViewModel,
    onBack: () -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val state by viewModel.searchState.collectAsStateWithLifecycle()
    val sites by viewModel.scraperSites.collectAsStateWithLifecycle()

    LaunchedEffect(trackId) {
        if (state.track?.id != trackId) {
            viewModel.loadTrackById(trackId)
        }
    }

    val normalized = remember(state.artistQuery, state.titleQuery) {
        MetalQueryNormalizer.normalize(
            title = state.titleQuery.ifBlank { state.track?.title.orEmpty() },
            artist = state.artistQuery.ifBlank { state.track?.artist.orEmpty() }
        )
    }

    val initialUrl = remember(normalized) {
        val q = URLEncoder.encode("${normalized.cleanArtist} ${normalized.cleanTitle} lyrics", "UTF-8")
        "https://duckduckgo.com/?q=$q"
    }

    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var tapPickerActive by remember { mutableStateOf(false) }
    var capturedText by remember { mutableStateOf<String?>(null) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }
    var hasPreviousPage by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val focus = LocalFocusManager.current

    val tapHintMsg = stringResource(R.string.browser_tap_hint)

    LaunchedEffect(tapPickerActive) {
        if (tapPickerActive) webViewRef?.evaluateJavascript(JS_ENABLE_TAP_PICKER, null)
    }

    // The search view model is shared: until the track is loaded, the query is empty or another song's
    val isTrackReady = state.track?.id == trackId
    var initialPageLoaded by remember(trackId) { mutableStateOf(false) }
    LaunchedEffect(webViewRef, isTrackReady) {
        val webView = webViewRef ?: return@LaunchedEffect
        if (isTrackReady && !initialPageLoaded) {
            initialPageLoaded = true
            webView.loadUrl(initialUrl)
        }
    }

    val jsBridge = remember {
        object {
            @JavascriptInterface
            fun onLyricsExtracted(raw: String?) {
                val cleaned = raw?.replace("\r\n", "\n")
                    ?.replace(Regex("""\n{3,}"""), "\n\n")
                    ?.trim()
                if (!cleaned.isNullOrBlank()) {
                    capturedText = cleaned
                    tapPickerActive = false
                } else {
                    feedbackMsg = tapHintMsg
                    tapPickerActive = true
                }
            }
        }
    }

    Scaffold(
        containerColor = LocalXpiderTokens.current.screen,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.browser_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.browser_reload))
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 6.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    feedbackMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    state.error?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Button(
                        onClick = {
                            feedbackMsg = null
                            webViewRef?.evaluateJavascript(JS_TAKE_LYRICS, null)
                        },
                        enabled = !tapPickerActive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.browser_take).uppercase()) }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // URL / search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // The one of the screen closes it, however many pages were seen
                IconButton(onClick = { webViewRef?.goBack() }, enabled = hasPreviousPage) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.browser_page_back))
                }
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.browser_url_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            focus.clearFocus()
                            val trimmed = urlInput.trim()
                            val isUrl = trimmed.startsWith("http://") || trimmed.startsWith("https://")
                            webViewRef?.loadUrl(if (isUrl) trimmed else "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}")
                        }
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // Quick shortcuts: DuckDuckGo, Google, Genius, Metal-Archives, DarkLyrics, AZLyrics + Custom sites
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val encQuery = URLEncoder.encode("${normalized.cleanArtist} ${normalized.cleanTitle} lyrics", "UTF-8")
                AssistChip(
                    onClick = { webViewRef?.loadUrl("https://duckduckgo.com/?q=$encQuery") },
                    label = { Text("DuckDuckGo") }
                )
                AssistChip(
                    onClick = { webViewRef?.loadUrl("https://www.google.com/search?q=$encQuery") },
                    label = { Text("Google") }
                )
                sites.forEach { site ->
                    AssistChip(
                        onClick = {
                            val siteUrl = HeadlessWebScraperProvider.buildSiteUrl(site.searchUrlTemplate, normalized)
                            webViewRef?.loadUrl(siteUrl)
                        },
                        label = { Text(site.name) }
                    )
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        addJavascriptInterface(jsBridge, "XpiderBridge")
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) urlInput = url
                                tapPickerActive = false
                                feedbackMsg = null
                            }

                            // Also for the pages that change their address without loading again
                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                hasPreviousPage = view?.canGoBack() == true
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        webViewRef = this
                    }
                },
                onRelease = { webView ->
                    webViewRef = null
                    webView.destroy()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }

    // Editable preview of extracted lyrics before choosing save target
    capturedText?.let { raw ->
        var editable by remember(raw) { mutableStateOf(raw) }
        AlertDialog(
            onDismissRequest = { capturedText = null },
            title = { Text(stringResource(R.string.browser_extracted)) },
            text = {
                Column(
                    modifier = Modifier
                        .height(340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = editable,
                        onValueChange = { editable = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 10
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        capturedText = null
                        viewModel.use(editable)
                    },
                    enabled = editable.isNotBlank()
                ) {
                    Text(stringResource(R.string.lyrics_use).uppercase())
                }
            },
            dismissButton = {
                TextButton(onClick = { capturedText = null }) { Text(stringResource(R.string.discard).uppercase()) }
            }
        )
    }

    LyricsUseDialogs(state, viewModel, onRequestAddSafFolder)
}

private const val JS_TAKE_LYRICS = """
(function() {
  try {
    var selected = window.getSelection ? window.getSelection().toString().trim() : '';
    if (selected.length >= 20) {
      XpiderBridge.onLyricsExtracted(selected);
      return;
    }
    var selectors = [
      '[data-lyrics-container="true"]',
      '.lyrics',
      '#lyrics',
      '[class*="Lyrics__Container"]',
      '[class*="lyric"]',
      '[id*="lyric"]',
      'div.ringtone ~ div:not([class]):not([id])',
      'pre'
    ];
    for (var i = 0; i < selectors.length; i++) {
      var nodes = document.querySelectorAll(selectors[i]);
      if (nodes && nodes.length > 0) {
        var combined = [];
        for (var j = 0; j < nodes.length; j++) {
          var t = (nodes[j].innerText || '').trim();
          if (t.length > 30) combined.push(t);
        }
        var out = combined.join('\n\n').trim();
        if (out.length >= 50) {
          XpiderBridge.onLyricsExtracted(out);
          return;
        }
      }
    }
    var best = null;
    var bestScore = 0;
    var blocks = document.querySelectorAll('div, article, section, p');
    for (var k = 0; k < blocks.length; k++) {
      var el = blocks[k];
      if (el.querySelectorAll('div').length > 3) continue;
      var brs = el.querySelectorAll('br').length;
      var txt = (el.innerText || '').trim();
      if (brs >= 5 && txt.length >= 80 && txt.length <= 15000) {
        var score = brs * 12 + txt.length / 40;
        if (score > bestScore) { bestScore = score; best = txt; }
      }
    }
    XpiderBridge.onLyricsExtracted(best || '');
  } catch (e) {
    XpiderBridge.onLyricsExtracted('');
  }
})();
"""

private const val JS_ENABLE_TAP_PICKER = """
(function() {
  if (window.__xpiderPickerHandler) return;
  window.__xpiderPickerHandler = function(e) {
    e.preventDefault();
    e.stopPropagation();
    var target = e.target;
    while (target && target !== document.body && ((target.innerText || '').trim().length < 40)) {
      target = target.parentElement;
    }
    if (target) {
      target.style.outline = '3px solid #DC2626';
      var text = (target.innerText || '').trim();
      document.removeEventListener('click', window.__xpiderPickerHandler, true);
      window.__xpiderPickerHandler = null;
      XpiderBridge.onLyricsExtracted(text);
    }
  };
  document.addEventListener('click', window.__xpiderPickerHandler, true);
})();
"""
