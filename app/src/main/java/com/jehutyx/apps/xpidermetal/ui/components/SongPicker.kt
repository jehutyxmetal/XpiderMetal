package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip

/** An album or a playlist, to choose all its songs at once. */
data class SongGroup(val key: String, val name: String, val detail: String, val coverUri: String?, val tracks: List<Track>)

data class SongChoices(
    val tracks: List<Track> = emptyList(),
    val albums: List<SongGroup> = emptyList(),
    val playlists: List<SongGroup> = emptyList()
)

private enum class PickerTab(val label: Int) {
    SONGS(R.string.tab_songs),
    ALBUMS(R.string.tab_albums),
    PLAYLISTS(R.string.tab_playlists)
}

/** Several songs, in the order in which they are chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongPickerSheet(choices: SongChoices, chosen: List<Track>, onDone: (List<Track>) -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(PickerTab.SONGS) }
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(chosen.associateBy { it.id }) }
    fun toggle(tracks: List<Track>, isOn: Boolean) {
        picked = if (isOn) picked + tracks.filter { it.id !in picked }.associateBy { it.id } else picked - tracks.mapTo(HashSet()) { it.id }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxHeight().imePadding().navigationBarsPadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerTab.entries.forEach { SelectableChip(it == tab, stringResource(it.label)) { tab = it } }
            }
            val words = query.trim()
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (tab == PickerTab.SONGS) {
                    val shown = choices.tracks.filter {
                        words.isEmpty() || it.title.contains(words, true) || it.artist.contains(words, true) || it.album.contains(words, true)
                    }
                    items(shown, key = { it.id }) { track ->
                        PickRow(track.title, "${track.artist} · ${track.album}", track.albumArtUri, track.id in picked) { toggle(listOf(track), it) }
                    }
                } else {
                    val groups = if (tab == PickerTab.ALBUMS) choices.albums else choices.playlists
                    val shown = groups.filter { words.isEmpty() || it.name.contains(words, true) || it.detail.contains(words, true) }
                    items(shown, key = { it.key }) { group ->
                        val count = pluralStringResource(R.plurals.songs, group.tracks.size, group.tracks.size)
                        PickRow(
                            group.name, listOf(group.detail, count).filter { it.isNotBlank() }.joinToString(" · "), group.coverUri,
                            isPicked = group.tracks.all { it.id in picked }
                        ) { toggle(group.tracks, it) }
                    }
                }
            }
            Button(onClick = { onDone(picked.values.toList()) }, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.picker_done, picked.size))
            }
        }
    }
}

/** Only one song, chosen by touching it. [top] is over all of them, until something is searched. */
@Composable
fun OneSongPickerSheet(tracks: List<Track>, onPick: (Track) -> Unit, onDismiss: () -> Unit, top: @Composable () -> Unit = {}) = OnePickerSheet(
    top = top,
    all = tracks,
    keyOf = { it.id },
    isFound = { track, words -> track.title.contains(words, true) || track.artist.contains(words, true) || track.album.contains(words, true) },
    onDismiss = onDismiss
) { track, modifier -> SongLabel(track.title, "${track.artist} · ${track.album}", track.albumArtUri, modifier.clickable { onPick(track) }.padding(horizontal = 16.dp, vertical = 8.dp)) }

/** Only one album, chosen by touching it. */
@Composable
fun OneAlbumPickerSheet(albums: List<Album>, onPick: (Album) -> Unit, onDismiss: () -> Unit) = OnePickerSheet(
    all = albums,
    keyOf = { it.id },
    isFound = { album, words -> album.name.contains(words, true) || album.artist.contains(words, true) },
    onDismiss = onDismiss
) { album, modifier -> SongLabel(album.name, album.artist, album.albumArtUri, modifier.clickable { onPick(album) }.padding(horizontal = 16.dp, vertical = 8.dp)) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> OnePickerSheet(
    all: List<T>, keyOf: (T) -> Any, isFound: (T, String) -> Boolean, onDismiss: () -> Unit, top: @Composable () -> Unit = {}, row: @Composable (T, Modifier) -> Unit
) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxHeight().imePadding().navigationBarsPadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            val words = query.trim()
            val shown = remember(all, words) { if (words.isEmpty()) all else all.filter { isFound(it, words) } }
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                if (words.isEmpty()) item(key = "top") { top() }
                items(shown, key = keyOf) { row(it, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun PickRow(title: String, detail: String, coverUri: String?, isPicked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isPicked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SongLabel(title, detail, coverUri, Modifier.weight(1f))
        Checkbox(checked = isPicked, onCheckedChange = null)
    }
}

@Composable
fun SongLabel(title: String, detail: String, coverUri: String?, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        TrackArtwork(uri = coverUri, size = 44.dp, cornerRadius = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
    }
}

/** One of the chosen songs, which can change its place. */
@Composable
fun OrderedSongRow(track: Track, detail: String, isFirst: Boolean, isLast: Boolean, onMove: (Int) -> Unit, onRemove: () -> Unit, extra: @Composable () -> Unit = {}) {
    Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        SongLabel(track.title, detail, track.albumArtUri, Modifier.weight(1f).padding(vertical = 8.dp))
        extra()
        IconButton(onClick = { onMove(-1) }, enabled = !isFirst) {
            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.song_move_up, track.title))
        }
        IconButton(onClick = { onMove(1) }, enabled = !isLast) {
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = stringResource(R.string.song_move_down, track.title))
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.song_remove, track.title))
        }
    }
}
