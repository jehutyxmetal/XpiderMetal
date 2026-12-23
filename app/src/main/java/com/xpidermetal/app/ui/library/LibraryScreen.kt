package com.xpidermetal.app.ui.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LibrarySource
import com.xpidermetal.app.core.model.LibraryTab
import com.xpidermetal.app.core.model.LyricsFilter
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.ui.components.JellyfinAlbumIcon
import com.xpidermetal.app.ui.components.TrackArtwork
import com.xpidermetal.app.ui.components.TrackRow
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onSearchLyrics: (Long) -> Unit,
    onEditLyrics: (Long) -> Unit,
    onDownloadAlbumLyrics: (String, List<Track>) -> Unit,
    onUploadLyrics: (List<Track>) -> Unit,
    onEditTabs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()

    val playAndOpen = { tracks: List<Track>, index: Int ->
        viewModel.playList(tracks, index)
        onOpenNowPlaying()
    }

    val canUploadLyrics by viewModel.canUploadLyrics.collectAsStateWithLifecycle()
    var selectedIds by remember(state.selectedTab, state.drillDown) { mutableStateOf(emptySet<Long>()) }
    // For now this is all that can be done with several at once
    val selection = TrackSelection(
        ids = selectedIds,
        onToggle = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
        onUploadLyrics = { track -> onUploadLyrics(listOf(track)) }
    ).takeIf { canUploadLyrics }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackPendingPlaylist by remember { mutableStateOf<Track?>(null) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::addFolder)
    }

    if (!hasAudioPermission) {
        PermissionGate(
            onGrant = onRequestAudioPermission,
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = state.drillDown != null, onBack = viewModel::closeDrillDown)

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            val activeDrill = state.drillDown
            if (selection != null && selectedIds.isNotEmpty()) {
                val shown = if (activeDrill != null) state.drillDownTracks else when (state.selectedTab) {
                    LibraryTab.FAVORITES -> state.favorites
                    LibraryTab.HISTORY -> state.recentHistory
                    else -> state.tracks
                }
                // Without those that a filter hides
                val chosen = shown.filter { it.id in selectedIds }
                SelectionToolbar(
                    count = chosen.size,
                    onClose = { selectedIds = emptySet() },
                    onSelectAll = { selectedIds = shown.mapTo(HashSet()) { it.id } },
                    actions = {
                        IconButton(
                            onClick = {
                                onUploadLyrics(chosen)
                                selectedIds = emptySet()
                            },
                            enabled = chosen.isNotEmpty()
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = stringResource(R.string.lyrics_upload_action))
                        }
                    }
                )
            } else if (activeDrill != null) {
                val drillTitle = when (activeDrill) {
                    is LibraryDrillDown.AlbumDetail -> activeDrill.album.name
                    is LibraryDrillDown.ArtistDetail -> activeDrill.artist.name
                    is LibraryDrillDown.GenreDetail -> activeDrill.genre.name
                    is LibraryDrillDown.FolderDetail -> activeDrill.folder.displayName
                    is LibraryDrillDown.PlaylistDetail -> activeDrill.playlist.name
                }
                val tracks = state.drillDownTracks
                LibraryToolbar(
                    query = state.searchQuery,
                    onQueryChange = viewModel::updateSearch,
                    onBack = viewModel::closeDrillDown,
                    summary = {
                        SummaryLines(
                            title = drillTitle,
                            detail = pluralStringResource(R.plurals.songs, tracks.size, tracks.size) +
                                " · " + totalDuration(tracks)
                        )
                    },
                    actions = {
                        if (tracks.isNotEmpty()) {
                            val onPhone = tracks.filterNot { it.isRemote }
                            if (onPhone.isNotEmpty()) {
                                IconButton(onClick = { onDownloadAlbumLyrics(drillTitle, onPhone) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.download_album_lyrics))
                                }
                            }
                            if (canUploadLyrics && onPhone.any { it.isInJellyfin }) {
                                IconButton(onClick = { onUploadLyrics(onPhone) }) {
                                    Icon(Icons.Outlined.CloudUpload, contentDescription = stringResource(R.string.lyrics_upload_action))
                                }
                            }
                            IconButton(
                                onClick = { playAndOpen(tracks, 0) }
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.play_all))
                            }
                        }
                    }
                )
            } else {
                LibraryToolbar(
                    query = state.searchQuery,
                    onQueryChange = viewModel::updateSearch,
                    onBack = null,
                    summary = {
                        val shownTracks = when (state.selectedTab) {
                            LibraryTab.FAVORITES -> state.favorites
                            LibraryTab.HISTORY -> state.recentHistory
                            else -> state.tracks
                        }
                        CountSummary(
                            count = when (state.selectedTab) {
                                LibraryTab.ALBUMS -> state.albums.size
                                LibraryTab.ARTISTS -> state.artists.size
                                LibraryTab.GENRES -> state.genres.size
                                LibraryTab.FOLDERS -> state.folders.size
                                LibraryTab.PLAYLISTS -> state.playlists.size
                                else -> shownTracks.size
                            },
                            label = tabLabel(state.selectedTab),
                            detail = totalDuration(shownTracks)
                        )
                    },
                    actions = {
                        if (state.selectedTab == LibraryTab.PLAYLISTS) {
                            IconButton(onClick = { showCreatePlaylistDialog = true }) {
                                Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = stringResource(R.string.create_playlist))
                            }
                        } else {
                            IconButton(onClick = { folderPicker.launch(null) }) {
                                Icon(Icons.Outlined.CreateNewFolder, contentDescription = stringResource(R.string.folder_add))
                            }
                        }
                        IconButton(onClick = viewModel::scanLibrary, enabled = !state.isScanning) {
                            Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.scan_library))
                        }
                    }
                )

                val tabs = state.tabs
                ScrollableTabRow(
                    selectedTabIndex = tabs.indexOf(state.selectedTab).coerceAtLeast(0),
                    edgePadding = 4.dp,
                    containerColor = MaterialTheme.colorScheme.background,
                    divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
                ) {
                    tabs.forEach { tab ->
                        Tab(
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            text = { Text(tabLabel(tab).uppercase(), style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                    Tab(
                        selected = false,
                        onClick = onEditTabs,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        icon = { Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.settings_tabs)) }
                    )
                }
            }

            state.source?.let { source ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectableChip(source == LibrarySource.ALL, stringResource(R.string.filter_all)) { viewModel.selectSource(LibrarySource.ALL) }
                    SelectableChip(source == LibrarySource.LOCAL, stringResource(R.string.source_local)) { viewModel.selectSource(LibrarySource.LOCAL) }
                    SelectableChip(source == LibrarySource.JELLYFIN, stringResource(R.string.settings_jellyfin)) { viewModel.selectSource(LibrarySource.JELLYFIN) }
                }
            }

            // Only the lists of songs can be filtered by their lyrics
            if (activeDrill != null || state.selectedTab in TRACK_TABS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LyricsFilterChip(LyricsFilter.ALL, stringResource(R.string.filter_all), state.lyricsFilter, viewModel::selectLyricsFilter)
                    LyricsFilterChip(LyricsFilter.NO_LYRICS, stringResource(R.string.filter_no_lyrics), state.lyricsFilter, viewModel::selectLyricsFilter)
                    LyricsFilterChip(LyricsFilter.PLAIN_ONLY, stringResource(R.string.filter_plain), state.lyricsFilter, viewModel::selectLyricsFilter)
                    LyricsFilterChip(LyricsFilter.SYNCED, stringResource(R.string.filter_synced), state.lyricsFilter, viewModel::selectLyricsFilter)
                    LyricsFilterChip(LyricsFilter.HAS_LRC, stringResource(R.string.filter_lrc), state.lyricsFilter, viewModel::selectLyricsFilter)
                    LyricsFilterChip(LyricsFilter.HAS_EMBEDDED, stringResource(R.string.filter_embedded), state.lyricsFilter, viewModel::selectLyricsFilter)
                }
            }

            val status = if (state.isScanning) stringResource(R.string.scanning) else state.lastScanMessage
            status?.let { msg ->
                Text(
                    text = "[$msg]",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (activeDrill != null) {
                TrackListSection(
                    selection = selection,
                    tracks = state.drillDownTracks,
                    activeTrackId = playback.currentTrack?.id,
                    onPlay = { idx -> playAndOpen(state.drillDownTracks, idx) },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onPlayNext = viewModel.playerController::playNext,
                    onAddToQueue = viewModel.playerController::addToQueue,
                    onAddToPlaylist = { trackPendingPlaylist = it },
                    onSearchLyrics = { onSearchLyrics(it.id) },
                    onEditLyrics = { onEditLyrics(it.id) },
                    onRemoveFromPlaylist = (activeDrill as? LibraryDrillDown.PlaylistDetail)?.let { drill ->
                        { track -> viewModel.removeTrackFromPlaylist(drill.playlist.id, track.id) }
                    }
                )
            } else {
                when (state.selectedTab) {
                    LibraryTab.SONGS -> TrackListSection(
                        selection = selection,
                        tracks = state.tracks,
                        activeTrackId = playback.currentTrack?.id,
                        onPlay = { idx -> playAndOpen(state.tracks, idx) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onPlayNext = viewModel.playerController::playNext,
                        onAddToQueue = viewModel.playerController::addToQueue,
                        onAddToPlaylist = { trackPendingPlaylist = it },
                        onSearchLyrics = { onSearchLyrics(it.id) },
                        onEditLyrics = { onEditLyrics(it.id) }
                    )

                    LibraryTab.ALBUMS -> LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
                        items(state.albums, key = { it.id }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.AlbumDetail(album)) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(uri = album.albumArtUri, size = 54.dp, cornerRadius = 10.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        JellyfinAlbumIcon(album)
                                    }
                                    Text(
                                        text = pluralStringResource(R.plurals.tracks, album.trackCount, album.trackCount).let { count ->
                                            // Nothing is known about the lyrics of what is only in Jellyfin
                                            if (album.remoteCount == album.trackCount) {
                                                "${album.artist} • $count"
                                            } else {
                                                stringResource(R.string.album_row, album.artist, count, album.syncedCount)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Outlined.Album, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    LibraryTab.ARTISTS -> LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
                        items(state.artists, key = { it.name }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.ArtistDetail(artist)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = pluralStringResource(R.plurals.albums, artist.albumCount, artist.albumCount) +
                                            " • " + pluralStringResource(R.plurals.songs, artist.trackCount, artist.trackCount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    LibraryTab.GENRES -> LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
                        items(state.genres, key = { it.name }) { genre ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.GenreDetail(genre)) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Text(genre.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text("${genre.trackCount}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    LibraryTab.FOLDERS -> FolderList(
                        folders = state.folders,
                        removedFolders = state.removedFolders,
                        onOpen = { viewModel.openDrillDown(LibraryDrillDown.FolderDetail(it)) },
                        onAdd = { folderPicker.launch(null) },
                        onRemove = { viewModel.removeFolder(it.path) },
                        onRestore = { viewModel.restoreFolder(it.path) }
                    )

                    LibraryTab.PLAYLISTS -> LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
                        items(state.playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.PlaylistDetail(playlist)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                    Text(pluralStringResource(R.plurals.songs, playlist.trackCount, playlist.trackCount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_playlist))
                                }
                            }
                        }
                    }

                    LibraryTab.FAVORITES -> TrackListSection(
                        selection = selection,
                        tracks = state.favorites,
                        activeTrackId = playback.currentTrack?.id,
                        onPlay = { idx -> playAndOpen(state.favorites, idx) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onPlayNext = viewModel.playerController::playNext,
                        onAddToQueue = viewModel.playerController::addToQueue,
                        onAddToPlaylist = { trackPendingPlaylist = it },
                        onSearchLyrics = { onSearchLyrics(it.id) },
                        onEditLyrics = { onEditLyrics(it.id) }
                    )

                    LibraryTab.HISTORY -> Column(modifier = Modifier.fillMaxSize()) {
                        if (state.recentHistory.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = viewModel::clearHistory) {
                                    Text(stringResource(R.string.clear_history))
                                }
                            }
                        }
                        TrackListSection(
                            selection = selection,
                            tracks = state.recentHistory,
                            activeTrackId = playback.currentTrack?.id,
                            onPlay = { idx -> playAndOpen(state.recentHistory, idx) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel.playerController::playNext,
                            onAddToQueue = viewModel.playerController::addToQueue,
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onSearchLyrics = { onSearchLyrics(it.id) },
                            onEditLyrics = { onEditLyrics(it.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreatePlaylistDialog = false
            }
        )
    }

    trackPendingPlaylist?.let { track ->
        AlertDialog(
            onDismissRequest = { trackPendingPlaylist = null },
            title = { Text(stringResource(R.string.add_to_playlist_title)) },
            text = {
                if (state.allPlaylists.isEmpty()) {
                    Text(stringResource(R.string.no_playlists_yet))
                } else {
                    Column {
                        state.allPlaylists.forEach { playlist ->
                            TextButton(
                                onClick = {
                                    viewModel.addTrackToPlaylist(playlist.id, track.id)
                                    trackPendingPlaylist = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(playlist.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackPendingPlaylist = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}

/** Choosing several songs. Not offered when there is nothing to do with them. */
private class TrackSelection(
    val ids: Set<Long>,
    val onToggle: (Long) -> Unit,
    val onUploadLyrics: (Track) -> Unit
)

@Composable
private fun TrackListSection(
    selection: TrackSelection?,
    tracks: List<Track>,
    activeTrackId: Long?,
    onPlay: (Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onSearchLyrics: (Track) -> Unit,
    onEditLyrics: (Track) -> Unit,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null
) {
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.empty_library),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                isActive = track.id == activeTrackId,
                onClick = { if (selection?.ids.isNullOrEmpty()) onPlay(index) else selection?.onToggle?.invoke(track.id) },
                onLongClick = selection?.let { { it.onToggle(track.id) } },
                isSelected = selection?.ids?.takeIf { it.isNotEmpty() }?.contains(track.id),
                onUploadLyrics = selection
                    ?.takeIf { !track.isRemote && track.isInJellyfin && track.lyricsStatus.hasAnyLyrics }
                    ?.let { { it.onUploadLyrics(track) } },
                onToggleFavorite = { onToggleFavorite(track) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                onSearchLyrics = { onSearchLyrics(track) },
                onEditLyrics = { onEditLyrics(track) },
                onRemoveFromPlaylist = onRemoveFromPlaylist?.let { remove -> { remove(track) } }
            )
        }
    }
}

@Composable
private fun LyricsFilterChip(
    filter: LyricsFilter,
    label: String,
    selected: LyricsFilter,
    onSelect: (LyricsFilter) -> Unit
) = SelectableChip(selected == filter, label) { onSelect(filter) }

@Composable
private fun SelectableChip(isSelected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(label.uppercase(), style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}

private val TRACK_TABS = setOf(LibraryTab.SONGS, LibraryTab.FAVORITES, LibraryTab.HISTORY)

internal fun totalDuration(tracks: List<Track>): String {
    val minutes = tracks.sumOf { it.durationMs } / 60_000L
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

@Composable
internal fun tabLabel(tab: LibraryTab): String = when (tab) {
    LibraryTab.SONGS -> stringResource(R.string.tab_songs)
    LibraryTab.ALBUMS -> stringResource(R.string.tab_albums)
    LibraryTab.ARTISTS -> stringResource(R.string.tab_artists)
    LibraryTab.GENRES -> stringResource(R.string.tab_genres)
    LibraryTab.FOLDERS -> stringResource(R.string.tab_folders)
    LibraryTab.PLAYLISTS -> stringResource(R.string.tab_playlists)
    LibraryTab.FAVORITES -> stringResource(R.string.tab_favorites)
    LibraryTab.HISTORY -> stringResource(R.string.tab_history)
}

@Composable
internal fun PermissionGate(
    onGrant: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.permission_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onGrant) {
                Text(stringResource(R.string.permission_grant))
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_playlist)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text(stringResource(R.string.playlist_name_example)) },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
