package com.xpidermetal.app.ui.library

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsFilter
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.ui.components.TrackArtwork
import com.xpidermetal.app.ui.components.TrackRow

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
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackPendingPlaylist by remember { mutableStateOf<Track?>(null) }

    if (!hasAudioPermission) {
        PermissionGate(
            onGrant = onRequestAudioPermission,
            modifier = modifier
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            val activeDrill = state.drillDown
            if (activeDrill != null) {
                val drillTitle = when (activeDrill) {
                    is LibraryDrillDown.AlbumDetail -> activeDrill.album.name
                    is LibraryDrillDown.ArtistDetail -> activeDrill.artist.name
                    is LibraryDrillDown.GenreDetail -> activeDrill.genre.name
                    is LibraryDrillDown.FolderDetail -> activeDrill.folder.displayName
                    is LibraryDrillDown.PlaylistDetail -> activeDrill.playlist.name
                }
                TopAppBar(
                    title = {
                        Text(
                            text = drillTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = viewModel::closeDrillDown) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    },
                    actions = {
                        if (state.drillDownTracks.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    onDownloadAlbumLyrics(drillTitle, state.drillDownTracks)
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Descargar letras del álbum")
                            }
                            IconButton(
                                onClick = {
                                    viewModel.playList(state.drillDownTracks, 0)
                                    onOpenNowPlaying()
                                }
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Reproducir todo")
                            }
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        if (state.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 16.dp)
                                    .size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(onClick = viewModel::scanLibrary) {
                                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.scan_library))
                            }
                        }
                    }
                )
            }

            // Search bar
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearch("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Lyrics Status filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LyricsFilterChip(LyricsFilter.ALL, stringResource(R.string.filter_all), state.lyricsFilter, viewModel::selectLyricsFilter)
                LyricsFilterChip(LyricsFilter.NO_LYRICS, stringResource(R.string.filter_no_lyrics), state.lyricsFilter, viewModel::selectLyricsFilter)
                LyricsFilterChip(LyricsFilter.PLAIN_ONLY, stringResource(R.string.filter_plain), state.lyricsFilter, viewModel::selectLyricsFilter)
                LyricsFilterChip(LyricsFilter.SYNCED, stringResource(R.string.filter_synced), state.lyricsFilter, viewModel::selectLyricsFilter)
                LyricsFilterChip(LyricsFilter.HAS_LRC, stringResource(R.string.filter_lrc), state.lyricsFilter, viewModel::selectLyricsFilter)
                LyricsFilterChip(LyricsFilter.HAS_EMBEDDED, stringResource(R.string.filter_embedded), state.lyricsFilter, viewModel::selectLyricsFilter)
            }

            state.lastScanMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            if (activeDrill != null) {
                TrackListSection(
                    tracks = state.drillDownTracks,
                    activeTrackId = playback.currentTrack?.id,
                    onPlay = { idx -> viewModel.playList(state.drillDownTracks, idx) },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onPlayNext = viewModel.playerController::playNext,
                    onAddToQueue = viewModel.playerController::addToQueue,
                    onAddToPlaylist = { trackPendingPlaylist = it },
                    onSearchLyrics = { onSearchLyrics(it.id) },
                    onEditLyrics = { onEditLyrics(it.id) }
                )
            } else {
                val tabs = LibraryTab.entries
                ScrollableTabRow(
                    selectedTabIndex = tabs.indexOf(state.selectedTab),
                    edgePadding = 12.dp
                ) {
                    tabs.forEach { tab ->
                        Tab(
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            text = { Text(tabLabel(tab)) }
                        )
                    }
                }

                when (state.selectedTab) {
                    LibraryTab.SONGS -> TrackListSection(
                        tracks = state.tracks,
                        activeTrackId = playback.currentTrack?.id,
                        onPlay = { idx -> viewModel.playList(state.tracks, idx) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onPlayNext = viewModel.playerController::playNext,
                        onAddToQueue = viewModel.playerController::addToQueue,
                        onAddToPlaylist = { trackPendingPlaylist = it },
                        onSearchLyrics = { onSearchLyrics(it.id) },
                    onEditLyrics = { onEditLyrics(it.id) }
                    )

                    LibraryTab.ALBUMS -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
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
                                    Text(album.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${album.artist} • ${album.trackCount} pistas (${album.syncedCount} sync)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Default.Album, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    LibraryTab.ARTISTS -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(state.artists, key = { it.name }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.ArtistDetail(artist)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${artist.albumCount} álbumes • ${artist.trackCount} canciones",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    LibraryTab.GENRES -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(state.genres, key = { it.name }) { genre ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.GenreDetail(genre)) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Text(genre.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text("${genre.trackCount}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    LibraryTab.FOLDERS -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(state.folders, key = { it.path }) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.FolderDetail(folder)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(folder.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${folder.path.ifBlank { "/" }} • ${folder.trackCount} pistas",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (folder.hasSafWriteAccess) {
                                    Icon(
                                        imageVector = Icons.Default.LockOpen,
                                        contentDescription = "SAF autorizado",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    LibraryTab.PLAYLISTS -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(state.playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.PlaylistDetail(playlist)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${playlist.trackCount} canciones", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Eliminar playlist")
                                }
                            }
                        }
                    }

                    LibraryTab.FAVORITES -> TrackListSection(
                        tracks = state.favorites,
                        activeTrackId = playback.currentTrack?.id,
                        onPlay = { idx -> viewModel.playList(state.favorites, idx) },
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
                                    Text("Limpiar historial")
                                }
                            }
                        }
                        TrackListSection(
                            tracks = state.recentHistory,
                            activeTrackId = playback.currentTrack?.id,
                            onPlay = { idx -> viewModel.playList(state.recentHistory, idx) },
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

        if (state.selectedTab == LibraryTab.PLAYLISTS && state.drillDown == null) {
            FloatingActionButton(
                onClick = { showCreatePlaylistDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.create_playlist))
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
            title = { Text("Agregar a playlist") },
            text = {
                if (state.playlists.isEmpty()) {
                    Text("Primero crea una playlist en la pestaña Playlists.")
                } else {
                    Column {
                        state.playlists.forEach { playlist ->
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
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
private fun TrackListSection(
    tracks: List<Track>,
    activeTrackId: Long?,
    onPlay: (Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onSearchLyrics: (Track) -> Unit,
    onEditLyrics: (Track) -> Unit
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
                    imageVector = Icons.Default.MusicNote,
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

    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                isActive = track.id == activeTrackId,
                onClick = { onPlay(index) },
                onToggleFavorite = { onToggleFavorite(track) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                onSearchLyrics = { onSearchLyrics(track) },
                onEditLyrics = { onEditLyrics(track) }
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
) {
    FilterChip(
        selected = selected == filter,
        onClick = { onSelect(filter) },
        label = { Text(label) }
    )
}

@Composable
private fun tabLabel(tab: LibraryTab): String = when (tab) {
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
private fun PermissionGate(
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
                imageVector = Icons.Default.MusicNote,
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
                placeholder = { Text("Ej. Black Metal Nocturno") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text("Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
