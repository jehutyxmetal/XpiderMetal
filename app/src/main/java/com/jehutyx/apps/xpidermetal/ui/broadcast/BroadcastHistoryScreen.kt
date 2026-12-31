package com.jehutyx.apps.xpidermetal.ui.broadcast

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.broadcast.IcyTitle
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryRow
import com.jehutyx.apps.xpidermetal.data.db.BroadcastSongEntity
import com.jehutyx.apps.xpidermetal.ui.home.SongSearchSheet
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.youtube.Question

/** What was heard of the radio and the podcasts. That of the music is another one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastHistoryScreen(viewModel: BroadcastHistoryViewModel, onBack: () -> Unit, onOpen: (BroadcastHistoryEntity) -> Unit, onOpenNowPlaying: () -> Unit) {
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    var isPodcast by rememberSaveable { mutableStateOf(false) }
    var isClearing by remember { mutableStateOf(false) }
    var searched by rememberSaveable { mutableStateOf<String?>(null) }
    val rows = if (isPodcast) episodes else stations

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.broadcast_history)) },
            navigationIcon = { BackButton(onBack) },
            actions = {
                if (!rows.isNullOrEmpty()) {
                    IconButton(onClick = { isClearing = true }) { Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(R.string.clear_history)) }
                }
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            SelectableChip(!isPodcast, stringResource(R.string.broadcast_radio)) { isPodcast = false }
            SelectableChip(isPodcast, stringResource(R.string.broadcast_podcasts)) { isPodcast = true }
        }
        // Before it is read it would look empty
        if (rows == null) return@Column
        LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace), modifier = Modifier.fillMaxSize()) {
            if (rows.isEmpty()) item { Hint(stringResource(R.string.broadcast_history_empty)) }
            items(rows, key = { it.entry.id }) { row ->
                HistoryItem(row, songs[row.entry.id].orEmpty(), onOpen = { onOpen(row.entry) }, onDelete = { viewModel.delete(row.entry) }) {
                    searched = IcyTitle.searchText(it)
                }
            }
        }
    }
    if (isClearing) {
        Question(
            text = stringResource(if (isPodcast) R.string.broadcast_clear_podcasts else R.string.broadcast_clear_radio),
            accept = stringResource(R.string.delete),
            onAccept = {
                isClearing = false
                viewModel.clear(isPodcast)
            },
            onDismiss = { isClearing = false }
        )
    }
    searched?.let { query ->
        SongSearchSheet(
            tracks = tracks,
            startingQuery = query,
            onPlay = { found, index ->
                searched = null
                viewModel.playSongs(found, index)
                onOpenNowPlaying()
            },
            onDismiss = { searched = null }
        )
    }
}

@Composable
private fun HistoryItem(row: BroadcastHistoryRow, songs: List<BroadcastSongEntity>, onOpen: () -> Unit, onDelete: () -> Unit, onSearch: (String) -> Unit) {
    val entry = row.entry
    val context = LocalContext.current
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val date = DateUtils.formatDateTime(
        context, entry.startedAtMs, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
    )
    val duration = row.durationMs ?: 0L
    val progress = when {
        row.isPlayed == true -> stringResource(R.string.episode_played)
        duration > 0L -> stringResource(R.string.episode_progress, ((row.positionMs ?: 0L) * 100 / duration).toInt())
        else -> null
    }
    Column {
        ItemRow(
            title = entry.title,
            detail = listOf(entry.subtitle, date).filter { it.isNotEmpty() }.joinToString(" · "),
            note = listOfNotNull(
                if (entry.listenedMs < 60_000L) stringResource(R.string.broadcast_heard_little)
                else stringResource(R.string.broadcast_heard, entry.listenedMs / 60_000L),
                progress
            ).joinToString(" · "),
            coverUrl = entry.coverUrl,
            placeholder = if (entry.isPodcast) Icons.Outlined.Podcasts else Icons.Outlined.Radio,
            isOnAir = false,
            onClick = onOpen
        ) {
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.broadcast_history_remove, entry.title)) }
        }
        if (songs.isEmpty()) return@Column
        TextButton(onClick = { isOpen = !isOpen }, modifier = Modifier.padding(start = 72.dp)) {
            Text(pluralStringResource(R.plurals.radio_songs, songs.size, songs.size))
        }
        if (isOpen) songs.forEach { song ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onSearch(song.title) }.heightIn(min = 48.dp).padding(start = 84.dp, end = 16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        DateUtils.formatDateTime(context, song.heardAtMs, DateUtils.FORMAT_SHOW_TIME), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.radio_find_song), modifier = Modifier.size(20.dp))
            }
        }
    }
}
