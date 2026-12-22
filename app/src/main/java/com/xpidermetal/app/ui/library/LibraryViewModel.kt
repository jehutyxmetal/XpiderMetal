package com.xpidermetal.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.core.model.Album
import com.xpidermetal.app.core.model.Artist
import com.xpidermetal.app.core.model.FolderItem
import com.xpidermetal.app.core.model.Genre
import com.xpidermetal.app.core.model.LyricsFilter
import com.xpidermetal.app.core.model.Playlist
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    GENRES,
    FOLDERS,
    PLAYLISTS,
    FAVORITES,
    HISTORY
}

sealed interface LibraryDrillDown {
    data class AlbumDetail(val album: Album) : LibraryDrillDown
    data class ArtistDetail(val artist: Artist) : LibraryDrillDown
    data class GenreDetail(val genre: Genre) : LibraryDrillDown
    data class FolderDetail(val folder: FolderItem) : LibraryDrillDown
    data class PlaylistDetail(val playlist: Playlist) : LibraryDrillDown
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val searchQuery: String = "",
    val lyricsFilter: LyricsFilter = LyricsFilter.ALL,
    val isScanning: Boolean = false,
    val lastScanMessage: String? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val folders: List<FolderItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val recentHistory: List<Track> = emptyList(),
    val drillDown: LibraryDrillDown? = null,
    val drillDownTracks: List<Track> = emptyList()
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    val playerController: PlayerController
) : ViewModel() {

    private val selectedTab = MutableStateFlow(LibraryTab.SONGS)
    private val searchQuery = MutableStateFlow("")
    private val lyricsFilter = MutableStateFlow(LyricsFilter.ALL)
    private val isScanning = MutableStateFlow(false)
    private val lastScanMessage = MutableStateFlow<String?>(null)
    private val drillDown = MutableStateFlow<LibraryDrillDown?>(null)
    private val playlistDetailTracks = MutableStateFlow<List<Track>>(emptyList())

    private val baseDataFlow = combine(
        libraryRepository.allTracks,
        libraryRepository.albums,
        libraryRepository.artists,
        libraryRepository.genres,
        libraryRepository.folders
    ) { tracks, albums, artists, genres, folders ->
        BaseLibraryData(tracks, albums, artists, genres, folders)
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
        selectedTab,
        searchQuery,
        lyricsFilter,
        isScanning,
        lastScanMessage
    ) { tab, query, filter, scanning, scanMsg ->
        FilterState(tab, query, filter, scanning, scanMsg)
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
                .filter { it.folderPath == d.folder.path }
                .sortedBy { it.fileName.lowercase() }
            is LibraryDrillDown.PlaylistDetail -> extra.playlistTracks
        }.filter { matchesQuery(it, q) && matchesLyricsFilter(it, filter.lyricsFilter) }

        LibraryUiState(
            selectedTab = filter.tab,
            searchQuery = filter.query,
            lyricsFilter = filter.lyricsFilter,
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
            playlists = if (q.isEmpty()) extra.playlists else extra.playlists.filter {
                it.name.lowercase().contains(q)
            },
            favorites = extra.favorites.filter { matchesQuery(it, q) && matchesLyricsFilter(it, filter.lyricsFilter) },
            recentHistory = extra.recentHistory.filter { matchesQuery(it, q) && matchesLyricsFilter(it, filter.lyricsFilter) },
            drillDown = extra.drillDown,
            drillDownTracks = drillTracks
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    fun selectTab(tab: LibraryTab) {
        selectedTab.value = tab
        drillDown.value = null
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun selectLyricsFilter(filter: LyricsFilter) {
        lyricsFilter.value = filter
    }

    fun openDrillDown(target: LibraryDrillDown) {
        drillDown.value = target
        if (target is LibraryDrillDown.PlaylistDetail) {
            viewModelScope.launch {
                libraryRepository.observeTracksInPlaylist(target.playlist.id).collect { tracks ->
                    if (drillDown.value == target) {
                        playlistDetailTracks.value = tracks
                    }
                }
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
                    lastScanMessage.value = "${res.totalTracks} canciones (${res.withLrcFiles} .lrc) en ${res.durationMs} ms"
                }
                .onFailure { err ->
                    lastScanMessage.value = "Error al escanear: ${err.localizedMessage}"
                }
            isScanning.value = false
        }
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
        LyricsFilter.NO_LYRICS -> !track.lyricsStatus.hasAnyLyrics
        LyricsFilter.PLAIN_ONLY -> track.lyricsStatus.isPlainOnly
        LyricsFilter.SYNCED -> track.lyricsStatus.isSynced
        LyricsFilter.HAS_LRC -> track.lyricsStatus.hasLrcFile
        LyricsFilter.HAS_EMBEDDED -> track.lyricsStatus.hasEmbeddedLyrics
    }

    private data class BaseLibraryData(
        val tracks: List<Track>,
        val albums: List<Album>,
        val artists: List<Artist>,
        val genres: List<Genre>,
        val folders: List<FolderItem>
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
        val query: String,
        val lyricsFilter: LyricsFilter,
        val isScanning: Boolean,
        val lastScanMessage: String?
    )
}
