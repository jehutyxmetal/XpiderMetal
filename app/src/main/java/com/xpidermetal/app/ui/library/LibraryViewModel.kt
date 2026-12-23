package com.xpidermetal.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Album
import com.xpidermetal.app.core.model.Artist
import com.xpidermetal.app.core.model.FolderItem
import com.xpidermetal.app.core.model.Genre
import com.xpidermetal.app.core.model.LibrarySource
import com.xpidermetal.app.core.model.LibraryTab
import com.xpidermetal.app.core.model.LyricsFilter
import com.xpidermetal.app.core.model.Playlist
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.core.util.FolderVisibility
import com.xpidermetal.app.core.util.UnifiedLibrary
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.scanner.SafFolderManager
import com.xpidermetal.app.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LibraryDrillDown {
    data class AlbumDetail(val album: Album) : LibraryDrillDown
    data class ArtistDetail(val artist: Artist) : LibraryDrillDown
    data class GenreDetail(val genre: Genre) : LibraryDrillDown
    data class FolderDetail(val folder: FolderItem) : LibraryDrillDown
    data class PlaylistDetail(val playlist: Playlist) : LibraryDrillDown
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val tabs: List<LibraryTab> = LibraryTab.entries,
    val searchQuery: String = "",
    val lyricsFilter: LyricsFilter = LyricsFilter.ALL,
    /** Null without Jellyfin: there is nothing to choose. */
    val source: LibrarySource? = null,
    val isScanning: Boolean = false,
    val lastScanMessage: String? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val folders: List<FolderItem> = emptyList(),
    val removedFolders: List<FolderItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** Not filtered by the search, for choosing where to add a track. */
    val allPlaylists: List<Playlist> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val recentHistory: List<Track> = emptyList(),
    val drillDown: LibraryDrillDown? = null,
    val drillDownTracks: List<Track> = emptyList()
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings,
    jellyfinLyricsRepository: JellyfinLyricsRepository,
    val playerController: PlayerController
) : ViewModel() {

    val canUploadLyrics: StateFlow<Boolean> = jellyfinLyricsRepository.canUpload
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Null until one is chosen: the first one is shown. */
    private val selectedTab = MutableStateFlow<LibraryTab?>(null)
    private val searchQuery = MutableStateFlow("")
    private val lyricsFilter = MutableStateFlow(LyricsFilter.ALL)
    private val isScanning = MutableStateFlow(false)
    private val lastScanMessage = MutableStateFlow<String?>(null)
    private val drillDown = MutableStateFlow<LibraryDrillDown?>(null)
    private val playlistDetailTracks = MutableStateFlow<List<Track>>(emptyList())
    private var playlistDetailJob: Job? = null

    private val source = combine(libraryRepository.hasJellyfin, settingsRepository.librarySource) { hasJellyfin, source ->
        source.takeIf { hasJellyfin }
    }

    private val baseDataFlow = combine(
        libraryRepository.allTracks,
        source,
        libraryRepository.safFolders,
        libraryRepository.removedFolders
    ) { all, source, granted, removedFolders ->
        val tracks = all.filter { UnifiedLibrary.matches(it, source ?: LibrarySource.ALL) }
        BaseLibraryData(
            source = source,
            tracks = tracks,
            albums = UnifiedLibrary.albums(tracks),
            artists = UnifiedLibrary.artists(tracks),
            genres = UnifiedLibrary.genres(tracks),
            folders = libraryRepository.foldersOf(tracks, granted),
            removedFolders = removedFolders
        )
    }

    private val extraDataFlow = combine(
        libraryRepository.playlists,
        libraryRepository.favorites,
        libraryRepository.recentHistory,
        drillDown,
        playlistDetailTracks
    ) { playlists, favorites, history, currentDrill, playlistTracks ->
        ExtraLibraryData(playlists, favorites, history, currentDrill, playlistTracks)
    }

    private val filterStateFlow = combine(
        combine(selectedTab, settingsRepository.libraryTabs) { selected, tabs -> selected to tabs.visible },
        searchQuery,
        lyricsFilter,
        isScanning,
        lastScanMessage
    ) { (selected, tabs), query, filter, scanning, scanMsg ->
        FilterState(selected?.takeIf { it in tabs } ?: tabs.first(), tabs, query, filter, scanning, scanMsg)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        baseDataFlow,
        extraDataFlow,
        filterStateFlow
    ) { base, extra, filter ->
        val q = filter.query.trim().lowercase()

        val filteredTracks = base.tracks.filter { track ->
            matchesQuery(track, q) && matchesLyricsFilter(track, filter.lyricsFilter)
        }

        val drillTracks = when (val d = extra.drillDown) {
            null -> emptyList()
            is LibraryDrillDown.AlbumDetail -> base.tracks
                .filter { it.albumId == d.album.id }
                .sortedWith(compareBy({ it.trackNumber }, { it.title.lowercase() }))
            is LibraryDrillDown.ArtistDetail -> base.tracks
                .filter { it.artist == d.artist.name }
                .sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber }))
            is LibraryDrillDown.GenreDetail -> base.tracks
                .filter { it.genre == d.genre.name }
            is LibraryDrillDown.FolderDetail -> base.tracks
                .filter { !it.isRemote && it.folderPath == d.folder.path }
                .sortedBy { it.fileName.lowercase() }
            is LibraryDrillDown.PlaylistDetail -> extra.playlistTracks
        }.filter { matchesQuery(it, q) && matchesLyricsFilter(it, filter.lyricsFilter) }

        fun isShown(track: Track) = matchesQuery(track, q) && matchesLyricsFilter(track, filter.lyricsFilter) &&
            UnifiedLibrary.matches(track, base.source ?: LibrarySource.ALL)

        LibraryUiState(
            selectedTab = filter.tab,
            tabs = filter.tabs,
            searchQuery = filter.query,
            lyricsFilter = filter.lyricsFilter,
            source = base.source,
            isScanning = filter.isScanning,
            lastScanMessage = filter.lastScanMessage,
            tracks = filteredTracks,
            albums = if (q.isEmpty()) base.albums else base.albums.filter {
                it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
            },
            artists = if (q.isEmpty()) base.artists else base.artists.filter {
                it.name.lowercase().contains(q)
            },
            genres = if (q.isEmpty()) base.genres else base.genres.filter {
                it.name.lowercase().contains(q)
            },
            folders = if (q.isEmpty()) base.folders else base.folders.filter {
                it.path.lowercase().contains(q) || it.displayName.lowercase().contains(q)
            },
            removedFolders = if (q.isEmpty()) base.removedFolders else emptyList(),
            playlists = if (q.isEmpty()) extra.playlists else extra.playlists.filter {
                it.name.lowercase().contains(q)
            },
            allPlaylists = extra.playlists,
            favorites = extra.favorites.filter(::isShown),
            recentHistory = extra.recentHistory.filter(::isShown),
            drillDown = extra.drillDown,
            drillDownTracks = drillTracks
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    fun selectTab(tab: LibraryTab) {
        lastScanMessage.value = null
        selectedTab.value = tab
        drillDown.value = null
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun selectLyricsFilter(filter: LyricsFilter) {
        lyricsFilter.value = filter
    }

    fun selectSource(source: LibrarySource) {
        viewModelScope.launch { settingsRepository.setLibrarySource(source) }
    }

    fun openDrillDown(target: LibraryDrillDown) {
        lastScanMessage.value = null
        playlistDetailJob?.cancel()
        playlistDetailTracks.value = emptyList()
        drillDown.value = target
        if (target is LibraryDrillDown.PlaylistDetail) {
            playlistDetailJob = viewModelScope.launch {
                libraryRepository.observeTracksInPlaylist(target.playlist.id).collect { playlistDetailTracks.value = it }
            }
        }
    }

    fun closeDrillDown() {
        drillDown.value = null
    }

    fun scanLibrary() {
        if (isScanning.value) return
        viewModelScope.launch {
            isScanning.value = true
            runCatching { libraryRepository.scanLibrary() }
                .onSuccess { res ->
                    lastScanMessage.value = if (res.totalTracks == 0 && libraryRepository.allTracks.first().isNotEmpty()) {
                        strings.get(R.string.scan_found_nothing)
                    } else {
                        strings.get(
                            R.string.scan_result,
                            strings.plural(R.plurals.songs, res.totalTracks),
                            res.withLrcFiles,
                            res.durationMs
                        )
                    }
                }
                .onFailure { err ->
                    lastScanMessage.value = strings.get(R.string.scan_error, err.localizedMessage.orEmpty())
                }
            isScanning.value = false
        }
    }

    /** Adds the picked folder, with everything inside it, and says how many songs it brought. */
    fun addFolder(treeUri: Uri) {
        viewModelScope.launch {
            val folder = libraryRepository.addSafFolder(treeUri)
            if (folder == null) {
                lastScanMessage.value = strings.get(R.string.folder_add_error)
                return@launch
            }
            isScanning.value = true
            val scan = runCatching { libraryRepository.scanLibrary() }
            isScanning.value = false
            lastScanMessage.value = scan.fold(
                onSuccess = {
                    val root = SafFolderManager.normalizePath(folder.relativePathHint)
                    val count = libraryRepository.allTracks.first()
                        .count { !it.isRemote && FolderVisibility.isInside(it.folderPath, root) }
                    strings.get(R.string.folder_added, folder.displayName, strings.plural(R.plurals.songs, count))
                },
                onFailure = { strings.get(R.string.scan_error, it.localizedMessage.orEmpty()) }
            )
        }
    }

    fun removeFolder(path: String) {
        viewModelScope.launch { libraryRepository.removeFolder(path) }
    }

    fun restoreFolder(path: String) {
        viewModelScope.launch { libraryRepository.restoreFolder(path) }
    }

    fun playList(tracks: List<Track>, startIndex: Int) {
        playerController.playTracks(tracks, startIndex)
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(track.id, track.isFavorite)
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            libraryRepository.createPlaylist(name)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlistId)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            libraryRepository.addTrackToPlaylist(playlistId, trackId)
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            libraryRepository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            libraryRepository.clearHistory()
        }
    }

    private fun matchesQuery(track: Track, query: String): Boolean {
        if (query.isEmpty()) return true
        return track.title.lowercase().contains(query) ||
            track.artist.lowercase().contains(query) ||
            track.album.lowercase().contains(query) ||
            track.genre.lowercase().contains(query) ||
            track.fileName.lowercase().contains(query)
    }

    private fun matchesLyricsFilter(track: Track, filter: LyricsFilter): Boolean = when (filter) {
        LyricsFilter.ALL -> true
        // Nothing is known about the lyrics of a song that is only in Jellyfin
        LyricsFilter.NO_LYRICS -> !track.isRemote && !track.lyricsStatus.hasAnyLyrics
        LyricsFilter.PLAIN_ONLY -> track.lyricsStatus.isPlainOnly
        LyricsFilter.SYNCED -> track.lyricsStatus.isSynced
        LyricsFilter.HAS_LRC -> track.lyricsStatus.hasLrcFile
        LyricsFilter.HAS_EMBEDDED -> track.lyricsStatus.hasEmbeddedLyrics
    }

    private data class BaseLibraryData(
        val source: LibrarySource?,
        val tracks: List<Track>,
        val albums: List<Album>,
        val artists: List<Artist>,
        val genres: List<Genre>,
        val folders: List<FolderItem>,
        val removedFolders: List<FolderItem>
    )

    private data class ExtraLibraryData(
        val playlists: List<Playlist>,
        val favorites: List<Track>,
        val recentHistory: List<Track>,
        val drillDown: LibraryDrillDown?,
        val playlistTracks: List<Track>
    )

    private data class FilterState(
        val tab: LibraryTab,
        val tabs: List<LibraryTab>,
        val query: String,
        val lyricsFilter: LyricsFilter,
        val isScanning: Boolean,
        val lastScanMessage: String?
    )
}
