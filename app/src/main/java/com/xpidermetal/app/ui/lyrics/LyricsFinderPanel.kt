package com.xpidermetal.app.ui.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsCandidate
import com.xpidermetal.app.core.util.LrcParser

/** Lyrics found for a song of Jellyfin that has none, before they are sent there. */
data class LyricsFinderState(
    val isSearching: Boolean = true,
    val candidates: List<LyricsCandidate> = emptyList(),
    val index: Int = 0,
    val isUploading: Boolean = false,
    val error: String? = null
) {
    val shown: LyricsCandidate? get() = candidates.getOrNull(index)
}

class LyricsFinderActions(
    val onFind: () -> Unit,
    val onShow: (index: Int) -> Unit,
    val onUpload: () -> Unit,
    val onClose: () -> Unit
)

/** The user reads them first: on the server everyone sees them. */
@Composable
internal fun LyricsFinderPanel(state: LyricsFinderState, songTitle: String, actions: LyricsFinderActions, onOpenSearch: () -> Unit) {
    val candidate = state.shown
    if (candidate == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = stringResource(if (state.isSearching) R.string.lyrics_finder_searching else R.string.search_no_results),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!state.isSearching) {
                OutlinedButton(onClick = onOpenSearch) { Text(stringResource(R.string.lyrics_finder_manual)) }
            }
            OutlinedButton(onClick = actions.onClose) { Text(stringResource(R.string.cancel)) }
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${state.index + 1}/${state.candidates.size} · ${candidate.sourceLabel} · " +
                        stringResource(if (candidate.isSynced) R.string.filter_synced else R.string.filter_plain),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${candidate.title} · ${candidate.artist}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = actions.onClose, enabled = !state.isUploading) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
            }
        }
        // Each one from its beginning
        key(state.index) {
            Text(
                text = remember(candidate) { LrcParser.parse(candidate.bestContent, candidate.source).lines.joinToString("\n") { it.text } },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
            )
        }
        Text(
            text = state.error ?: stringResource(R.string.lyrics_upload_confirm, songTitle),
            style = MaterialTheme.typography.bodySmall,
            color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { actions.onShow(state.index - 1) }, enabled = state.index > 0 && !state.isUploading) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.previous))
            }
            IconButton(
                onClick = { actions.onShow(state.index + 1) },
                enabled = state.index < state.candidates.lastIndex && !state.isUploading
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.next))
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = actions.onUpload, enabled = !state.isUploading) {
                Text(stringResource(if (state.isUploading) R.string.lyrics_upload_uploading else R.string.lyrics_upload_send))
            }
        }
    }
}
