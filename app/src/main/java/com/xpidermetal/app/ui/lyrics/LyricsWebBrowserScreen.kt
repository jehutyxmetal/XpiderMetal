package com.xpidermetal.app.ui.lyrics

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.data.lyrics.HeadlessWebScraperProvider
import java.net.URLEncoder

/**
 * Integrated WebView browser for fetching lyrics from any web page without official APIs
 * (Genius, Encyclopaedia Metallum, DarkLyrics, AZLyrics, custom sites, Google/DuckDuckGo):
 * - Mode 1: Automatic DOM lyrics detection button
 * - Mode 2: Tap-to-Select Block interactive DOM highlighter
 * - Mode 3: Import native Android text selection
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
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val nothingFoundMsg = stringResource(R.string.browser_nothing_found)
    val tapHintMsg = stringResource(R.string.browser_tap_hint)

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
                    feedbackMsg = nothingFoundMsg
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.browser_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.browser_back))
                    }
                    IconButton(onClick = { webViewRef?.goForward() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.browser_forward))
                    }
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
                    state.statusMessage?.let { msg ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.needsSafFolderPath != null) {
                                TextButton(onClick = onRequestAddSafFolder) {
                                    Text("SAF")
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Mode 1: Auto-detect DOM
                        Button(
                            onClick = {
                                feedbackMsg = null
                                webViewRef?.evaluateJavascript(JS_AUTO_DETECT_LYRICS, null)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto", maxLines = 1)
                        }
                        // Mode 2: Tap element to select block
                        FilterChip(
                            selected = tapPickerActive,
                            onClick = {
                                tapPickerActive = !tapPickerActive
                                feedbackMsg = if (tapPickerActive) {
                                    tapHintMsg
                                } else {
                                    null
                                }
                                webViewRef?.evaluateJavascript(
                                    if (tapPickerActive) JS_ENABLE_TAP_PICKER else JS_DISABLE_TAP_PICKER,
                                    null
                                )
                            },
                            label = { Text(stringResource(R.string.browser_tap_block), maxLines = 1) },
                            leadingIcon = {
                                Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        // Mode 3: Import native text selection
                        AssistChip(
                            onClick = {
                                feedbackMsg = null
                                webViewRef?.evaluateJavascript(JS_IMPORT_SELECTION, null)
                            },
                            label = { Text(stringResource(R.string.browser_selection), maxLines = 1) },
                            leadingIcon = {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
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
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.browser_url_hint)) },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = urlInput.trim()
                        val target = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                            trimmed
                        } else {
                            "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
                        }
                        webViewRef?.loadUrl(target)
                    }
                ) {
                    Text(stringResource(R.string.browser_go))
                }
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
                        viewModel.requestSaveContent(editable)
                    },
                    enabled = editable.isNotBlank()
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { capturedText = null }) { Text(stringResource(R.string.discard)) }
            }
        )
    }

    if (state.pendingSaveContent != null) {
        SaveTargetDialog(
            formatLabel = state.track?.format?.displayLabel ?: "Audio",
            onDismiss = viewModel::cancelPendingSave,
            onSelectTarget = viewModel::confirmSave
        )
    }
}

private const val JS_AUTO_DETECT_LYRICS = """
(function() {
  try {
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

private const val JS_DISABLE_TAP_PICKER = """
(function() {
  if (window.__xpiderPickerHandler) {
    document.removeEventListener('click', window.__xpiderPickerHandler, true);
    window.__xpiderPickerHandler = null;
  }
})();
"""

private const val JS_IMPORT_SELECTION = """
(function() {
  var sel = window.getSelection ? window.getSelection().toString() : '';
  XpiderBridge.onLyricsExtracted(sel || '');
})();
"""
