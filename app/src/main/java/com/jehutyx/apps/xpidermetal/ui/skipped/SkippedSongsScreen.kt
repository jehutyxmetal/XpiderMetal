package com.jehutyx.apps.xpidermetal.ui.skipped

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.repository.SkippedSong
import com.jehutyx.apps.xpidermetal.ui.components.SongLabel
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** The songs that the user skips at their beginning, to decide which ones stay and which files are deleted. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkippedSongsScreen(viewModel: SkippedSongsViewModel, onBack: () -> Unit) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val limit by viewModel.limit.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showsKept by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember(showsKept) { mutableStateOf(emptySet<Long>()) }
    val tokens = LocalXpiderTokens.current
    val shown = songs.orEmpty().filter { it.isKept == showsKept }
    // Those that already left the list don't count
    val chosen = shown.filter { it.track.id in selectedIds }.map { it.track }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    if (chosen.isEmpty()) stringResource(R.string.skipped_title)
                    else pluralStringResource(R.plurals.selected_songs, chosen.size, chosen.size)
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (chosen.isNotEmpty()) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                    }
                }
                IconButton(onClick = { selectedIds = shown.mapTo(HashSet()) { it.track.id } }, enabled = shown.isNotEmpty()) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
            }
        )
        // Before they are read the list would look empty
        if (songs == null) return@Column
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Column(modifier = Modifier.padding(tokens.spaceMd), verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                    Text(
                        text = pluralStringResource(R.plurals.skipped_desc, limit, limit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                        SelectableChip(!showsKept, stringResource(R.string.skipped_pending)) { showsKept = false }
                        SelectableChip(showsKept, stringResource(R.string.skipped_kept)) { showsKept = true }
                    }
                    state.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    if (shown.isEmpty()) {
                        Text(
                            text = stringResource(if (showsKept) R.string.skipped_none_kept else R.string.skipped_none),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            items(shown, key = { it.track.id }) { song ->
                SkippedRow(
                    song = song,
                    isSelected = song.track.id in selectedIds,
                    onSelect = { selectedIds = if (it) selectedIds + song.track.id else selectedIds - song.track.id },
                    onPlay = { viewModel.playerController.playTracks(listOf(song.track)) }
                )
            }
        }
        if (chosen.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(tokens.spaceMd),
                horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setKept(chosen, isKept = !showsKept)
                        selectedIds = emptySet()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(stringResource(if (showsKept) R.string.skipped_review else R.string.skipped_keep).uppercase()) }
                Button(
                    onClick = { viewModel.askToDelete(chosen) },
                    enabled = chosen.any { !it.isStreamed },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.delete).uppercase()) }
            }
        }
    }

    if (state.toDelete.isNotEmpty()) {
        DeleteDialog(state, viewModel::confirmDeletion, viewModel::onConsent, viewModel::cancelDeletion)
    }
}

@Composable
private fun SkippedRow(song: SkippedSong, isSelected: Boolean, onSelect: (Boolean) -> Unit, onPlay: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val times = pluralStringResource(R.plurals.skipped_times, song.count, song.count)
    val place = if (song.track.isStreamed) " · " + stringResource(R.string.skipped_only_server) else ""
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isSelected, role = Role.Checkbox, onValueChange = onSelect)
            .padding(start = tokens.spaceMd, end = tokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = isSelected, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
        SongLabel(
            song.track.title, "${song.track.artist} · $times$place", song.track.albumArtUri,
            Modifier.weight(1f).padding(vertical = tokens.spaceSm)
        )
        // To remember which one it was
        IconButton(onClick = onPlay) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.skipped_listen, song.track.title))
        }
    }
}

/** Asks before the files are deleted. Android may ask too, if the app can't write in their folders. */
@Composable
private fun DeleteDialog(state: SkippedUiState, onConfirm: () -> Unit, onConsent: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onConsent(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(state.request) {
        state.request?.let { launcher.launch(IntentSenderRequest.Builder(it).build()) }
    }
    AlertDialog(
        onDismissRequest = { if (!state.isWorking) onDismiss() },
        title = { Text(pluralStringResource(R.plurals.skipped_delete_title, state.toDelete.size, state.toDelete.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(state.toDelete.take(NAMES).joinToString("\n") { "• ${it.title}" } + if (state.toDelete.size > NAMES) "\n…" else "")
                Text(stringResource(R.string.skipped_delete_desc))
                if (state.hasRemote) Text(stringResource(R.string.skipped_delete_server))
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !state.isWorking) {
                Text(
                    text = stringResource(R.string.delete).uppercase(),
                    color = if (state.isWorking) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.isWorking) { Text(stringResource(R.string.cancel).uppercase()) }
        }
    )
}

/** How many songs the question names. */
private const val NAMES = 6
