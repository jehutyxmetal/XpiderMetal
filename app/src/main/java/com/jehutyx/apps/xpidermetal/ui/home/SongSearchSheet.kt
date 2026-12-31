package com.jehutyx.apps.xpidermetal.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.SongSearch
import com.jehutyx.apps.xpidermetal.ui.components.JellyfinIcon
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds a song and plays it. The other results come after it, as in the library. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongSearchSheet(tracks: List<Track>, onPlay: (results: List<Track>, index: Int) -> Unit, onDismiss: () -> Unit, startingQuery: String = "") {
    var query by rememberSaveable { mutableStateOf(startingQuery) }
    var search by remember { mutableStateOf<SongSearch?>(null) }
    // Null until there is an answer, so that it doesn't say that there is nothing too soon
    var results by remember { mutableStateOf<List<Track>?>(null) }
    LaunchedEffect(tracks) { search = withContext(Dispatchers.Default) { SongSearch(tracks) } }
    LaunchedEffect(search, query) {
        val ready = search ?: return@LaunchedEffect
        results = if (query.isBlank()) null else withContext(Dispatchers.Default) { ready.find(query) }
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val tokens = LocalXpiderTokens.current

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // With something already written, the results are what matters
        LaunchedEffect(Unit) { if (startingQuery.isEmpty()) focus.requestFocus() }
        Column(modifier = Modifier.fillMaxHeight().imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.home_search_clear))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spaceMd).focusRequester(focus)
            )
            val found = results.orEmpty()
            if (results != null && found.isEmpty()) {
                Text(
                    text = stringResource(R.string.home_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(tokens.spaceMd)
                )
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().padding(top = tokens.spaceSm)) {
                itemsIndexed(found, key = { _, track -> track.id }) { index, track ->
                    ResultRow(track) { onPlay(found, index) }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(track: Track, onClick: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.play), onClick = onClick)
            .padding(horizontal = tokens.spaceMd, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtwork(uri = track.albumArtUri, size = 48.dp, cornerRadius = tokens.radiusAlbumArt)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                JellyfinIcon(track)
            }
            Text(
                text = "${track.artist} · ${track.album}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
