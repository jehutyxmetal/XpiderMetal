package com.jehutyx.apps.xpidermetal.ui.library

import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import androidx.compose.material.icons.outlined.Diamond
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.equalizer.label
import androidx.compose.material.icons.outlined.Equalizer
import com.jehutyx.apps.xpidermetal.ui.components.grouped
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.core.model.FavoriteKind
import com.jehutyx.apps.xpidermetal.core.model.LibrarySource
import com.jehutyx.apps.xpidermetal.core.model.LibraryTab
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.ui.components.TrackRow
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.FilterChip
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onSearchLyrics: (Long) -> Unit,
    onDownloadLyrics: (Track) -> Unit,
    onEditLyrics: (Long) -> Unit,
    onEditTags: (Long) -> Unit,
    onRenameFiles: (List<Track>) -> Unit,
    onRestructureFolders: (List<Track>) -> Unit,
    onDownloadAlbumLyrics: (String, List<Track>) -> Unit,
    onUploadSongs: (List<Track>) -> Unit,
    onDownloadSongs: (List<Track>) -> Unit,
    onEditTabs: () -> Unit,
    onOpenVis: () -> Unit,
    /** With any of the songs of the artist. */
    onOpenArtistInfo: (Long) -> Unit,
    /** What another screen asked to see here, once. */
    target: LibraryTarget? = null,
    onTargetShown: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val historyDay by viewModel.historyDay.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()

    val playAndOpen = { tracks: List<Track>, index: Int ->
        viewModel.playList(tracks, index)
        onOpenNowPlaying()
    }

    LaunchedEffect(target) {
        if (target != null) {
            viewModel.show(target)
            onTargetShown()
        }
    }

    val openArtistInfo = { artist: Artist ->
        state.allTracks.firstOrNull { it.artist == artist.name }?.let { onOpenArtistInfo(it.id) }
        Unit
    }

    val canUploadSongs by viewModel.canUploadSongs.collectAsStateWithLifecycle()
    var selectedIds by remember(state.selectedTab, state.drillDown) { mutableStateOf(emptySet<Long>()) }
    val selection = TrackSelection(
        ids = selectedIds,
        onToggle = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
        onUploadSongs = { track: Track -> onUploadSongs(listOf(track)) }.takeIf { canUploadSongs }
    )

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showShuffleMethods by remember { mutableStateOf(false) }
    var equalizerGenre by rememberSaveable { mutableStateOf<String?>(null) }
    val genreEqualizers by viewModel.genreEqualizers.collectAsStateWithLifecycle()
    val shuffleMethod by viewModel.shuffleMethod.collectAsStateWithLifecycle()
    var trackPendingPlaylist by remember { mutableStateOf<Track?>(null) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::addFolder)
    }

    equalizerGenre?.let { GenreEqualizerSheet(it, viewModel, onDismiss = { equalizerGenre = null }) }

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
            if (selectedIds.isNotEmpty()) {
                val shown = if (activeDrill != null) state.drillDownTracks else when (state.selectedTab) {
                    LibraryTab.FAVORITES -> state.favorites
                    LibraryTab.HISTORY -> state.historyTracks
                    LibraryTab.VIS -> state.visTracks
                    else -> state.tracks
                }
                // Without those that a filter hides
                val chosen = shown.filter { it.id in selectedIds }
                SelectionToolbar(
                    count = chosen.size,
                    onClose = { selectedIds = emptySet() },
                    onSelectAll = { selectedIds = shown.mapTo(HashSet()) { it.id } },
                    actions = {
                        val inServer = chosen.filter { it.isRemote && it.isStreamed }
                        if (inServer.isNotEmpty()) {
                            IconButton(onClick = {
                                onDownloadSongs(inServer)
                                selectedIds = emptySet()
                            }) {
                                Icon(Icons.Outlined.DownloadForOffline, contentDescription = stringResource(R.string.download_action))
                            }
                        }
                        RenameFilesButton(isEnabled = chosen.any { !it.isRemote }) {
                            onRenameFiles(chosen)
                            selectedIds = emptySet()
                        }
                        if (canUploadSongs) {
                            UploadSongsButton(isEnabled = chosen.any { !it.isRemote }) {
                                onUploadSongs(chosen)
                                selectedIds = emptySet()
                            }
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
                        when (activeDrill) {
                            is LibraryDrillDown.AlbumDetail -> {
                                // The one of the drill-down is as it was when it was opened
                                val isFavorite = state.favoriteAlbums.any { it.id == activeDrill.album.id }
                                FavoriteButton(isFavorite) { viewModel.toggleFavorite(activeDrill.album.copy(isFavorite = isFavorite)) }
                            }
                            is LibraryDrillDown.ArtistDetail -> {
                                ArtistInfoButton { openArtistInfo(activeDrill.artist) }
                                val isFavorite = state.favoriteArtists.any { it.name == activeDrill.artist.name }
                                FavoriteButton(isFavorite) { viewModel.toggleFavorite(activeDrill.artist.copy(isFavorite = isFavorite)) }
                            }
                            is LibraryDrillDown.GenreDetail -> GenreEqualizerButton { equalizerGenre = activeDrill.genre.name }
                            else -> Unit
                        }
                        if (tracks.isNotEmpty()) {
                            val onPhone = tracks.filterNot { it.isRemote }
                            if (onPhone.isNotEmpty()) {
                                IconButton(onClick = { onDownloadAlbumLyrics(drillTitle, onPhone) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.download_album_lyrics))
                                }
                            }
                            if (onPhone.isNotEmpty() && (activeDrill is LibraryDrillDown.AlbumDetail || activeDrill is LibraryDrillDown.FolderDetail)) {
                                RenameFilesButton { onRenameFiles(onPhone) }
                            }
                            if (activeDrill is LibraryDrillDown.FolderDetail) {
                                RestructureButton {
                                    // This folder may not be there afterwards
                                    viewModel.closeDrillDown()
                                    onRestructureFolders(onPhone)
                                }
                            }
                            if (canUploadSongs && onPhone.isNotEmpty()) {
                                UploadSongsButton { onUploadSongs(onPhone) }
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
                            LibraryTab.FAVORITES -> state.sectionTracks()
                            LibraryTab.HISTORY -> state.historyTracks
                            LibraryTab.VIS -> state.visTracks
                            else -> state.tracks
                        }
                        CountSummary(
                            count = state.sectionSize,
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
                    containerColor = LocalXpiderTokens.current.screen,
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

            if (activeDrill == null && state.selectedTab == LibraryTab.FAVORITES) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FavoriteKind.entries.forEach { kind ->
                        SelectableChip(kind == state.favoriteKind, tabLabel(kind.tab)) { viewModel.selectFavoriteKind(kind) }
                    }
                }
            }

            // What decides between the list and the covers of what is shown
            val gridTab = if (state.selectedTab == LibraryTab.FAVORITES) state.favoriteKind.tab else state.selectedTab
            val isGrid = gridTab in state.gridTabs
            SectionActions(
                isEnabled = if (activeDrill != null) state.drillDownTracks.isNotEmpty() else state.sectionSize > 0,
                onPlay = { isShuffled -> viewModel.playSection(isShuffled, onOpenNowPlaying) },
                onChooseShuffle = { showShuffleMethods = true },
                shuffleMethod = shuffleMethod
            ) {
                val inServer = if (activeDrill is LibraryDrillDown.AlbumDetail) {
                    state.drillDownTracks.filter { it.isRemote && it.isStreamed }
                } else {
                    emptyList()
                }
                if ((activeDrill is LibraryDrillDown.AlbumDetail || activeDrill is LibraryDrillDown.PlaylistDetail) &&
                    state.drillDownTracks.size > 1
                ) {
                    IconButton(onClick = {
                        viewModel.playMix(state.drillDownTracks)
                        onOpenNowPlaying()
                    }) {
                        Icon(Icons.Outlined.GraphicEq, contentDescription = stringResource(R.string.mix_play_as_mix))
                    }
                }
                if (inServer.isNotEmpty()) {
                    TextButton(onClick = { onDownloadSongs(inServer) }) {
                        Icon(Icons.Outlined.DownloadForOffline, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.download_action).uppercase(), style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (activeDrill == null && state.selectedTab == LibraryTab.HISTORY && !historyDay?.daysWithSongs.isNullOrEmpty()) {
                    TextButton(onClick = viewModel::clearHistory) { Text(stringResource(R.string.clear_history)) }
                }
                if (activeDrill == null && state.selectedTab == LibraryTab.FOLDERS && state.folders.isNotEmpty()) {
                    RestructureButton {
                        val shown = state.folders.mapTo(HashSet()) { it.path }
                        onRestructureFolders(state.allTracks.filter { !it.isRemote && it.folderPath in shown })
                    }
                }
                if (activeDrill == null && gridTab.hasGrid) {
                    GridToggle(isGrid) { viewModel.setGrid(gridTab, it) }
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

            val trackList: @Composable (List<Track>, ((Track) -> Unit)?) -> Unit = { tracks, onRemoveFromPlaylist ->
                TrackListSection(
                    selection = selection,
                    tracks = tracks,
                    activeTrackId = playback.currentTrack?.id,
                    onPlay = { idx -> playAndOpen(tracks, idx) },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onPlayNext = viewModel.playerController::playNext,
                    onAddToQueue = viewModel.playerController::addToQueue,
                    onAddToPlaylist = { trackPendingPlaylist = it },
                    onSearchLyrics = { onSearchLyrics(it.id) },
                    onDownloadLyrics = onDownloadLyrics,
                    onEditLyrics = { onEditLyrics(it.id) },
                    onEditTags = { onEditTags(it.id) },
                    onDownloadSong = { onDownloadSongs(listOf(it)) },
                    onRemoveFromPlaylist = onRemoveFromPlaylist
                )
            }
            val albumList: @Composable (List<Album>) -> Unit = { albums ->
                AlbumsView(
                    albums = albums,
                    isGrid = isGrid,
                    onOpen = { viewModel.openDrillDown(LibraryDrillDown.AlbumDetail(it)) },
                    onToggleFavorite = viewModel::toggleFavorite
                )
            }
            val artistList: @Composable (List<Artist>) -> Unit = { artists ->
                ArtistsView(
                    artists = artists,
                    isGrid = isGrid,
                    onOpen = { viewModel.openDrillDown(LibraryDrillDown.ArtistDetail(it)) },
                    onOpenInfo = openArtistInfo,
                    onToggleFavorite = viewModel::toggleFavorite
                )
            }

            if (activeDrill != null) {
                trackList(
                    state.drillDownTracks,
                    (activeDrill as? LibraryDrillDown.PlaylistDetail)?.let { drill ->
                        { track -> viewModel.removeTrackFromPlaylist(drill.playlist.id, track.id) }
                    }
                )
            } else {
                when (state.selectedTab) {
                    LibraryTab.SONGS -> trackList(state.tracks, null)

                    LibraryTab.ALBUMS -> albumList(state.albums)

                    LibraryTab.ARTISTS -> artistList(state.artists)

                    LibraryTab.GENRES -> LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
                        items(state.genres, key = { it.name }) { genre ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openDrillDown(LibraryDrillDown.GenreDetail(genre)) }
                                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(genre.name, style = MaterialTheme.typography.titleMedium)
                                    genreEqualizers[genre.name]?.let {
                                        Text(
                                            text = stringResource(R.string.genre_eq_row, it.label()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(grouped(genre.trackCount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                GenreEqualizerButton { equalizerGenre = genre.name }
                            }
                        }
                    }

                    LibraryTab.FOLDERS -> FoldersView(
                        folders = state.folders,
                        removedFolders = state.removedFolders,
                        isGrid = isGrid,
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
                                Icon(
                                    if (playlist.isOfGames) Icons.Outlined.SportsEsports else Icons.AutoMirrored.Outlined.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                    Text(pluralStringResource(R.plurals.songs, playlist.trackCount, playlist.trackCount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!playlist.isOfGames) {
                                    IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_playlist))
                                    }
                                }
                            }
                        }
                    }

                    LibraryTab.FAVORITES -> when {
                        state.sectionSize == 0 -> EmptyMessage(R.string.empty_favorites)
                        state.favoriteKind == FavoriteKind.SONGS -> trackList(state.favorites, null)
                        state.favoriteKind == FavoriteKind.ALBUMS -> albumList(state.favoriteAlbums)
                        else -> artistList(state.favoriteArtists)
                    }

                    LibraryTab.VIS -> {
                        OptionRow(
                            icon = Icons.Outlined.Diamond,
                            title = stringResource(R.string.vis_open_profile),
                            detail = stringResource(R.string.vis_title),
                            onClick = onOpenVis
                        )
                        if (state.visTracks.isEmpty()) EmptyMessage(R.string.vis_empty) else trackList(state.visTracks, null)
                    }

                    LibraryTab.HISTORY -> {
                        historyDay?.let { HistoryDayHeader(it, viewModel::showHistoryOf) }
                        if (historyDay?.tracks?.isEmpty() == true) {
                            EmptyMessage(R.string.history_empty_day)
                        } else {
                            trackList(state.historyTracks, null)
                        }
                    }
                }
            }
        }
    }

    if (showShuffleMethods) {
        ShuffleMethodSheet(
            selected = shuffleMethod,
            onChoose = { method ->
                showShuffleMethods = false
                viewModel.shuffleSection(method, onOpenNowPlaying)
            },
            onDismiss = { showShuffleMethods = false }
        )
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

/** Choosing several songs. */
private class TrackSelection(
    val ids: Set<Long>,
    val onToggle: (Long) -> Unit,
    /** Null if there is nowhere to upload them. */
    val onUploadSongs: ((Track) -> Unit)?
)

@Composable
private fun TrackListSection(
    selection: TrackSelection,
    tracks: List<Track>,
    activeTrackId: Long?,
    onPlay: (Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onSearchLyrics: (Track) -> Unit,
    onDownloadLyrics: (Track) -> Unit,
    onEditLyrics: (Track) -> Unit,
    onEditTags: (Track) -> Unit,
    onDownloadSong: (Track) -> Unit,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null
) {
    if (tracks.isEmpty()) {
        EmptyMessage(R.string.empty_library)
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                isActive = track.id == activeTrackId,
                onClick = { if (selection.ids.isEmpty()) onPlay(index) else selection.onToggle(track.id) },
                onLongClick = { selection.onToggle(track.id) },
                isSelected = if (selection.ids.isEmpty()) null else track.id in selection.ids,
                onUploadSong = selection.onUploadSongs?.takeIf { !track.isRemote }?.let { upload -> { upload(track) } },
                onToggleFavorite = { onToggleFavorite(track) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                onSearchLyrics = { onSearchLyrics(track) },
                onDownloadLyrics = { onDownloadLyrics(track) },
                onEditLyrics = { onEditLyrics(track) },
                onEditTags = { onEditTags(track) },
                onDownloadSong = { onDownloadSong(track) },
                onRemoveFromPlaylist = onRemoveFromPlaylist?.let { remove -> { remove(track) } }
            )
        }
    }
}

@Composable
private fun EmptyMessage(text: Int) {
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
                text = stringResource(text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UploadSongsButton(isEnabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = isEnabled) {
        Icon(Icons.Outlined.CloudUpload, contentDescription = stringResource(R.string.upload_title))
    }
}

@Composable
private fun RenameFilesButton(isEnabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = isEnabled) {
        Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = stringResource(R.string.rename_files))
    }
}

@Composable
private fun RestructureButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Outlined.AccountTree, contentDescription = stringResource(R.string.restructure_folders))
    }
}

/** The section where the same kind of thing is. */
private val FavoriteKind.tab: LibraryTab
    get() = when (this) {
        FavoriteKind.SONGS -> LibraryTab.SONGS
        FavoriteKind.ALBUMS -> LibraryTab.ALBUMS
        FavoriteKind.ARTISTS -> LibraryTab.ARTISTS
    }

@Composable
internal fun SelectableChip(isSelected: Boolean, label: String, onClick: () -> Unit) {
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

internal fun totalDuration(tracks: List<Track>): String {
    val minutes = tracks.sumOf { it.durationMs } / 60_000L
    return if (minutes >= 60) "%,d h %d min".format(minutes / 60, minutes % 60) else "$minutes min"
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
    LibraryTab.VIS -> stringResource(R.string.vis_short)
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

@Composable
private fun GenreEqualizerButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Outlined.Equalizer,
            contentDescription = stringResource(R.string.genre_eq_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
