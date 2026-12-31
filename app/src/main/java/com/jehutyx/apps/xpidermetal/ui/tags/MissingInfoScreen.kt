package com.jehutyx.apps.xpidermetal.ui.tags

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.data.tags.IncompleteSong
import com.jehutyx.apps.xpidermetal.data.tags.InfoSearch
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** The songs that lack tags or a cover. What they lack is looked for, shown and only then written. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissingInfoScreen(viewModel: MissingInfoViewModel, onBack: () -> Unit, onEdit: (Long) -> Unit, onAuthorizeFolder: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val needsPermission by viewModel.needsPermission.collectAsStateWithLifecycle()
    val tokens = LocalXpiderTokens.current
    val isIdle = state.work == null
    LifecycleResumeEffect(Unit) {
        viewModel.onReturn()
        onPauseOrDispose {}
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = if (state.chosen.isEmpty()) stringResource(R.string.missing_title)
                    else pluralStringResource(R.plurals.selected_songs, state.chosen.size, state.chosen.size),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = viewModel::toggleAll, enabled = isIdle && state.shown.isNotEmpty()) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
            }
        )
        val songs = state.songs
        if (songs != null && songs.isNotEmpty()) Filters(songs, state.filter, isIdle, viewModel::setFilter)
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Column(modifier = Modifier.padding(tokens.spaceMd), verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                    if (songs?.isEmpty() == true) Text(stringResource(R.string.missing_none), style = MaterialTheme.typography.bodyLarge)
                    state.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    if (songs?.isNotEmpty() == true) {
                        Text(
                            text = stringResource(R.string.missing_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(state.shown, key = { it.track.id }) { song ->
                SongRow(
                    song = song,
                    search = state.found[song.track.id],
                    isSelected = song.track.id in state.selected,
                    isEnabled = isIdle,
                    onToggle = { viewModel.toggle(song.track.id) },
                    onEdit = {
                        viewModel.onEdit(song.track)
                        onEdit(song.track.id)
                    }
                )
            }
        }
        Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = tokens.spaceMd, vertical = tokens.spaceSm)) {
            if (state.work != null) {
                Working(state, onStop = viewModel::stopSearch)
            } else if (state.chosen.isNotEmpty()) {
                if (needsPermission) {
                    Text(stringResource(R.string.missing_needs_folder), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onAuthorizeFolder) { Text(stringResource(R.string.file_access_allow).uppercase()) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                    val button = Modifier.weight(1f).heightIn(min = 48.dp)
                    val toSave = state.toSave.size
                    if (toSave > 0) {
                        OutlinedButton(onClick = viewModel::search, modifier = button) {
                            Text(stringResource(R.string.missing_search, state.chosen.size).uppercase(), maxLines = 1)
                        }
                        Button(onClick = viewModel::save, enabled = !needsPermission, modifier = button) {
                            Text(stringResource(R.string.missing_save, toSave).uppercase(), maxLines = 1)
                        }
                    } else {
                        Button(onClick = viewModel::search, modifier = button) {
                            Text(stringResource(R.string.missing_search, state.chosen.size).uppercase(), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Filters(songs: List<IncompleteSong>, filter: MissingInfo?, isEnabled: Boolean, onFilter: (MissingInfo?) -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = LocalXpiderTokens.current.spaceMd)
) {
    SelectableChip(filter == null, "${stringResource(R.string.filter_all)} ${songs.size}") { if (isEnabled) onFilter(null) }
    MissingInfo.entries.forEach { info ->
        val count = songs.count { info in it.missing }
        if (count > 0) SelectableChip(filter == info, "${nameOf(info)} $count") { if (isEnabled) onFilter(info) }
    }
}

@Composable
private fun Working(state: MissingInfoUiState, onStop: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
        val text = when (state.work) {
            MissingInfoWork.SEARCHING -> R.string.missing_searching
            MissingInfoWork.SAVING -> R.string.missing_saving
            else -> R.string.missing_reading
        }
        Text(stringResource(text, state.done, state.total), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(
            progress = { if (state.total == 0) 0f else state.done.toFloat() / state.total },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
    }
    // Only the search: a file must not be left half written
    if (state.work == MissingInfoWork.SEARCHING) TextButton(onClick = onStop) { Text(stringResource(R.string.cancel).uppercase()) }
}

@Composable
private fun SongRow(song: IncompleteSong, search: InfoSearch?, isSelected: Boolean, isEnabled: Boolean, onToggle: () -> Unit, onEdit: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val track: Track = song.track
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isSelected, enabled = isEnabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = tokens.spaceMd, end = tokens.spaceXs, top = tokens.spaceSm, bottom = tokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = isSelected, onCheckedChange = null, enabled = isEnabled, modifier = Modifier.padding(end = 12.dp))
        WebPicture(
            // The new one, to see whether it is right
            urls = listOfNotNull(search?.info?.thumbnailUrl, track.albumArtUri.takeIf { MissingInfo.COVER !in song.missing }),
            placeholder = Icons.Outlined.MusicNote,
            shape = RoundedCornerShape(tokens.radiusAlbumArt),
            modifier = Modifier.size(56.dp)
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(track.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = stringResource(R.string.missing_of, song.missing.map { nameOf(it) }.joinToString(", ").lowercase()),
                style = MaterialTheme.typography.bodySmall,
                color = quiet
            )
            val info = search?.info
            if (info != null) {
                val what = info.infos.map { kind -> listOfNotNull(nameOf(kind).lowercase(), kind.field?.let(info.fields::get)).joinToString(" ") }.joinToString(", ")
                Text(
                    text = if (info.isSure) stringResource(R.string.missing_found, what)
                    else stringResource(R.string.missing_maybe, info.title, info.artist, what),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (info.isSure) MaterialTheme.colorScheme.primary else tokens.signal
                )
            } else if (search != null) {
                Text(
                    text = stringResource(if (search.hasFailed) R.string.missing_offline else R.string.missing_not_found),
                    style = MaterialTheme.typography.bodySmall,
                    color = quiet
                )
            }
        }
        IconButton(onClick = onEdit, enabled = isEnabled) {
            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.missing_edit, track.fileName))
        }
    }
}

@Composable
private fun nameOf(info: MissingInfo): String = stringResource(info.field?.label ?: R.string.missing_cover)
