package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Card
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.forSong

/** Searches by itself. The best result comes first, whole and with one button; the others wait below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearchScreen(
    trackId: Long,
    viewModel: LyricsSearchViewModel,
    onBack: () -> Unit,
    onOpenWebBrowser: (Long) -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val state by viewModel.searchState.collectAsStateWithLifecycle()
    var isEditingQuery by rememberSaveable { mutableStateOf(false) }
    val isEmpty = state.hasSearched && !state.isSearching && state.candidates.isEmpty()

    LaunchedEffect(trackId) {
        if (state.track?.id != trackId) viewModel.loadTrackById(trackId)
    }

    Scaffold(
        containerColor = LocalXpiderTokens.current.screen,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.search_lyrics_title), maxLines = 1)
                        Text(
                            text = "${state.artistQuery} · ${state.titleQuery}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { isEditingQuery = !isEditingQuery }) {
                        Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.lyrics_change_words))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)
        ) {
            state.error?.let { message ->
                item {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
            if (isEmpty) {
                item {
                    Column(modifier = Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.lyrics_not_found), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = stringResource(R.string.lyrics_not_found_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (isEditingQuery || isEmpty) {
                item {
                    QueryFields(state, viewModel) { isEditingQuery = false }
                }
            }
            state.candidates.firstOrNull()?.let { best ->
                item {
                    Label(stringResource(if (state.isFirstSure) R.string.lyrics_best_match else R.string.lyrics_most_similar))
                    BestMatch(best, details(best, state), onRead = { viewModel.selectCandidateForPreview(best) }) { viewModel.use(best.bestContent) }
                }
            }
            if (state.candidates.size > 1) {
                item { Label(stringResource(R.string.lyrics_other_results), Modifier.padding(top = 24.dp)) }
                items(state.candidates.drop(1), key = { "${it.source}:${it.id}" }) { candidate ->
                    OtherResult(candidate, details(candidate, state)) { viewModel.selectCandidateForPreview(candidate) }
                }
            }
            if (state.hasSearched && !state.isSearching) {
                item {
                    OutlinedButton(
                        onClick = { onOpenWebBrowser(trackId) },
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.lyrics_search_web).uppercase()) }
                }
            }
        }
    }

    state.selectedForPreview?.let { candidate ->
        AlertDialog(
            onDismissRequest = { viewModel.selectCandidateForPreview(null) },
            title = {
                Column {
                    Text(candidate.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    SyncMark(candidate.isSynced, Modifier.padding(top = 8.dp))
                }
            },
            text = {
                Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(remember(candidate) { candidate.words() }, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.use(candidate.bestContent) }) { Text(stringResource(R.string.lyrics_use).uppercase()) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.selectCandidateForPreview(null) }) { Text(stringResource(R.string.close).uppercase()) }
            }
        )
    }

    LyricsUseDialogs(state, viewModel, onRequestAddSafFolder)

    if (state.isSearching) {
        SearchingLyricsDialog(
            song = "${state.artistQuery} · ${state.titleQuery}",
            onBackground = {
                viewModel.continueInBackground()
                onBack()
            }.takeIf { viewModel.canDownloadInBackground(state) },
            onCancel = viewModel::cancelSearch
        )
    }
}

/** What follows once some lyrics are chosen, here or in the browser. */
@Composable
internal fun LyricsUseDialogs(state: LyricsSearchUiState, viewModel: LyricsSearchViewModel, onRequestAddSafFolder: () -> Unit) {
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val title = state.track?.title.orEmpty()
    LyricsSavingDialogs(saving, title, onAllowFolder = onRequestAddSafFolder, onCancel = viewModel::cancelSave)
    if (state.isUploading) SavingLyricsDialog(title, isUpload = true)
    if (state.pendingUpload == null) return
    AlertDialog(
        onDismissRequest = viewModel::cancelSave,
        title = { Text(stringResource(R.string.lyrics_upload_action)) },
        text = { Text(stringResource(R.string.lyrics_upload_confirm, title)) },
        confirmButton = {
            Button(onClick = viewModel::confirmUpload) { Text(stringResource(R.string.lyrics_upload_send).uppercase()) }
        },
        dismissButton = {
            TextButton(onClick = viewModel::cancelSave) { Text(stringResource(R.string.cancel).uppercase()) }
        }
    )
}

@Composable
private fun QueryFields(state: LyricsSearchUiState, viewModel: LyricsSearchViewModel, onSearch: () -> Unit) {
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus()
        onSearch()
        viewModel.runSearch()
    }
    Column(modifier = Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.artistQuery,
            onValueChange = viewModel::updateArtistQuery,
            label = { Text(stringResource(R.string.artist_field)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.titleQuery,
            onValueChange = viewModel::updateTitleQuery,
            label = { Text(stringResource(R.string.song_field)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = search, enabled = !state.isSearching, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.lyrics_search_again).uppercase())
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = 8.dp)
    )
}

@Composable
private fun BestMatch(candidate: LyricsCandidate, details: String, onRead: () -> Unit, onUse: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onRead)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(candidate.title, style = MaterialTheme.typography.titleLarge.forSong(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SyncMark(candidate.isSynced, Modifier.padding(top = 8.dp))
            Text(
                text = remember(candidate) { candidate.words() },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 8,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Button(onClick = onUse, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.lyrics_use).uppercase())
            }
        }
    }
}

@Composable
private fun OtherResult(candidate: LyricsCandidate, details: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(candidate.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SyncMark(candidate.isSynced, Modifier.padding(top = 8.dp))
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Filled when the lyrics follow the music, and only outlined when they are just text. */
@Composable
private fun SyncMark(isSynced: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (isSynced) colors.primary else Color.Transparent,
        contentColor = if (isSynced) colors.onPrimary else colors.onSurfaceVariant,
        border = if (isSynced) null else BorderStroke(1.dp, colors.outline),
        modifier = modifier
    ) {
        Text(
            text = stringResource(if (isSynced) R.string.lyrics_is_synced else R.string.lyrics_is_plain).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** Who sings it and where, and whether it is of another version of the song. */
@Composable
private fun details(candidate: LyricsCandidate, state: LyricsSearchUiState): String {
    val songSec = ((state.track?.durationMs ?: 0L) / 1_000L).toInt()
    val length = candidate.durationSec?.takeIf { it > 0 }
    val isOtherVersion = candidate.isSynced && songSec > 0 && length != null &&
        !MetalQueryNormalizer.isWithinDurationTolerance(songSec, length, 5)
    return listOfNotNull(
        candidate.artist.takeIf { it.isNotBlank() },
        candidate.album.takeIf { it.isNotBlank() },
        if (isOtherVersion) stringResource(R.string.lyrics_other_length, DurationFormatter.formatMs((length ?: 0) * 1_000L)) else null
    ).joinToString(" · ")
}

private fun LyricsCandidate.words(): String =
    LrcParser.parse(bestContent, source).lines.joinToString("\n") { it.text }.trim()
