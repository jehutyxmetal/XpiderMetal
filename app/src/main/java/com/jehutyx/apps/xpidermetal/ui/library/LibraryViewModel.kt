package com.jehutyx.apps.xpidermetal.ui.library

import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.core.model.FavoriteKind
import com.jehutyx.apps.xpidermetal.core.model.FolderItem
import com.jehutyx.apps.xpidermetal.core.audio.AutoEqualizer
import com.jehutyx.apps.xpidermetal.core.audio.EqRecommendation
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.core.model.Genre
import com.jehutyx.apps.xpidermetal.core.model.LibrarySource
import com.jehutyx.apps.xpidermetal.core.model.LibraryTab
import com.jehutyx.apps.xpidermetal.core.model.Playlist
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.FolderVisibility
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.MoodAnalyzer
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.ManualScan
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.sftp.SftpRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Enough to know how a genre sounds, without waiting much. */
private const val SONGS_TO_RECOMMEND = 8

data class HistoryDay(
    val day: LocalDate,
    val tracks: List<Track>,
    /** Estimated in the phone. Null if there is nothing to know it from. */
    val mood: Mood?,
    val daysWithSongs: Set<LocalDate>
)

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
    /** Null without Jellyfin: there is nothing to choose. */
    val source: LibrarySource? = null,
    val isScanning: Boolean = false,
    val lastScanMessage: String? = null,
    val tracks: List<Track> = emptyList(),
    /** Not filtered by the search, for playing the albums, artists... that it finds. */
    val allTracks: List<Track> = emptyList(),
    val gridTabs: Set<LibraryTab> = emptySet(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val folders: List<FolderItem> = emptyList(),
    val removedFolders: List<FolderItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** Not filtered by the search, for choosing where to add a track. */
    val allPlaylists: List<Playlist> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val favoriteAlbums: List<Album> = emptyList(),
    val favoriteArtists: List<Artist> = emptyList(),
    val favoriteKind: FavoriteKind = FavoriteKind.SONGS,
    val historyTracks: List<Track> = emptyList(),
    val visTracks: List<Track> = emptyList(),
    val drillDown: LibraryDrillDown? = null,
    val drillDownTracks: List<Track> = emptyList()
) {
    /** How many things the section shows. */
    val sectionSize: Int
        get() = when (selectedTab) {
            LibraryTab.SONGS -> tracks.size
            LibraryTab.ALBUMS -> albums.size
            LibraryTab.ARTISTS -> artists.size
            LibraryTab.GENRES -> genres.size
            LibraryTab.FOLDERS -> folders.size
            LibraryTab.PLAYLISTS -> playlists.size
            LibraryTab.HISTORY -> historyTracks.size
            LibraryTab.VIS -> visTracks.size
            LibraryTab.FAVORITES -> when (favoriteKind) {
                FavoriteKind.SONGS -> favorites.size
                FavoriteKind.ALBUMS -> favoriteAlbums.size
                FavoriteKind.ARTISTS -> favoriteArtists.size
            }
        }

    /** Everything in the section, in the order in which it is shown. The playlists have to be read apart. */
    fun sectionTracks(): List<Track> = if (drillDown != null) drillDownTracks else when (selectedTab) {
        LibraryTab.SONGS -> tracks
        LibraryTab.HISTORY -> historyTracks
        LibraryTab.VIS -> visTracks
        LibraryTab.ALBUMS -> tracksOfAlbums(albums)
        LibraryTab.ARTISTS -> tracksOfArtists(artists)
        LibraryTab.GENRES -> {
            val byGenre = allTracks.groupBy { it.genre }
            genres.flatMap { byGenre[it.name].orEmpty() }
        }
        LibraryTab.FOLDERS -> {
            val byFolder = allTracks.filterNot { it.isRemote }.groupBy { it.folderPath }
            folders.flatMap { folder -> byFolder[folder.path].orEmpty().sortedBy { it.fileName.lowercase() } }
        }
        LibraryTab.FAVORITES -> when (favoriteKind) {
            FavoriteKind.SONGS -> favorites
            FavoriteKind.ALBUMS -> tracksOfAlbums(favoriteAlbums)
            FavoriteKind.ARTISTS -> tracksOfArtists(favoriteArtists)
        }
        LibraryTab.PLAYLISTS -> emptyList()
    }

    private fun tracksOfAlbums(albums: List<Album>): List<Track> {
        val byAlbum = allTracks.groupBy { it.albumId }
        return albums.flatMap { byAlbum[it.id].orEmpty().sortedWith(UnifiedLibrary.byAlbumOrder) }
    }

    private fun tracksOfArtists(artists: List<Artist>): List<Track> {
        val byArtist = allTracks.groupBy { it.artist }
        return artists.flatMap { byArtist[it.name].orEmpty().sortedWith(UnifiedLibrary.byArtistOrder) }
    }
}

/** What another screen wants to see in the library. */
sealed interface LibraryTarget {
    data class Detail(val drillDown: LibraryDrillDown) : LibraryTarget
    data class Favorites(val kind: FavoriteKind) : LibraryTarget
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    visRepository: VisRepository,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings,
    sftpRepository: SftpRepository,
    val playerController: PlayerController,
    private val manualScan: ManualScan,
    private val songAnalysis: SongAnalysisRepository
) : ViewModel() {

    val genreEqualizers: StateFlow<Map<String, EqPreset>> = settingsRepository.genreEqualizers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val isAutoEq: StateFlow<Boolean> = settingsRepository.audioSettings.map { it.isAuto }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setAutoEq(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoEq(isOn) }
    }

    /** @param preset null to leave it to the automatic one */
    fun setGenreEqualizer(genre: String, preset: EqPreset?) {
        viewModelScope.launch { settingsRepository.setGenreEqualizer(genre, preset) }
    }

    /** With some songs of the genre, and more of those that are already measured. Null if nothing is known of it. */
    suspend fun recommendEqualizer(genre: String): EqRecommendation? {
        val songs = libraryRepository.getAllTracksOnce().filter { it.genre == genre }
        val known = songAnalysis.features.first()
        val measured = songs.mapNotNull { known[it.id] }
        val others = songs.filter { it.id !in known }.take((SONGS_TO_RECOMMEND - measured.size).coerceAtLeast(0))
        return AutoEqualizer.recommend(genre, measured + songAnalysis.quickFeaturesOf(others).values)
    }

    val canUploadSongs: StateFlow<Boolean> = sftpRepository.canUpload
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Null until one is chosen: the first one is shown. */
    private val selectedTab = MutableStateFlow<LibraryTab?>(null)
    private val searchQuery = MutableStateFlow("")
    private val favoriteKind = MutableStateFlow(FavoriteKind.SONGS)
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
        libraryRepository.removedFolders,
        libraryRepository.collectionFavorites
    ) { all, source, granted, removedFolders, marked ->
        val tracks = all.filter { UnifiedLibrary.matches(it, source ?: LibrarySource.ALL) }
        BaseLibraryData(
            source = source,
            tracks = tracks,
            albums = marked.markAlbums(UnifiedLibrary.albums(tracks)),
            artists = marked.markArtists(UnifiedLibrary.artists(tracks)),
            genres = UnifiedLibrary.genres(tracks),
            folders = libraryRepository.foldersOf(tracks, granted),
            removedFolders = removedFolders
        )
    }

    /** Null for today, also after midnight. */
    private val chosenDay = MutableStateFlow<LocalDate?>(null)

    /** What was heard on the chosen day. Null while it loads. */
    val historyDay: StateFlow<HistoryDay?> = combine(
        libraryRepository.historyByDay,
        chosenDay,
        source,
        songAnalysis.features
    ) { allDays, chosen, source, features ->
        // The calendar and the mood are of what the list shows
        val days = allDays.mapValues { (_, tracks) -> tracks.filter { UnifiedLibrary.matches(it, source ?: LibrarySource.ALL) } }
            .filterValues { it.isNotEmpty() }
        val day = chosen ?: LocalDate.now()
        val tracks = days[day].orEmpty()
        HistoryDay(day, tracks, MoodAnalyzer.ofSongs(tracks, features)?.strongest, days.keys)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun showHistoryOf(day: LocalDate) {
        chosenDay.value = day.takeIf { it != LocalDate.now() }
    }

    private val extraDataFlow = combine(
        libraryRepository.playlists,
        combine(libraryRepository.favorites, visRepository.songs, ::Pair),
        historyDay,
        drillDown,
        playlistDetailTracks
    ) { playlists, (favorites, vis), history, currentDrill, playlistTracks ->
        ExtraLibraryData(playlists, favorites, vis, history?.tracks.orEmpty(), currentDrill, playlistTracks)
    }

    private val filterStateFlow = combine(
        combine(selectedTab, settingsRepository.libraryTabs) { selected, tabs -> selected to tabs.visible },
        searchQuery,
        combine(favoriteKind, settingsRepository.gridTabs, ::Pair),
        isScanning,
        lastScanMessage
    ) { (selected, tabs), query, (kind, gridTabs), scanning, scanMsg ->
        FilterState(selected?.takeIf { it in tabs } ?: tabs.first(), tabs, query, kind, gridTabs, scanning, scanMsg)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        baseDataFlow,
        extraDataFlow,
        filterStateFlow
    ) { base, extra, filter ->
        val q = filter.query.trim().lowercase()

        val filteredTracks = base.tracks.filter { matchesQuery(it, q) }
        val albums = if (q.isEmpty()) base.albums else base.albums.filter {
            it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
        val artists = if (q.isEmpty()) base.artists else base.artists.filter { it.name.lowercase().contains(q) }

        // An album of the server takes the id of the one on the phone when it is downloaded
        val drillDown = when (val d = extra.drillDown) {
            is LibraryDrillDown.AlbumDetail -> if (base.tracks.any { it.albumId == d.album.id }) d else {
                base.albums.find { it.name.equals(d.album.name, true) && it.artist.equals(d.album.artist, true) }
                    ?.let(LibraryDrillDown::AlbumDetail) ?: d
            }
            else -> d
        }
        val drillTracks = when (val d = drillDown) {
            null -> emptyList()
            is LibraryDrillDown.AlbumDetail -> base.tracks
                .filter { it.albumId == d.album.id }
                .sortedWith(UnifiedLibrary.byAlbumOrder)
            is LibraryDrillDown.ArtistDetail -> base.tracks
                .filter { it.artist == d.artist.name }
                .sortedWith(UnifiedLibrary.byArtistOrder)
            is LibraryDrillDown.GenreDetail -> base.tracks
                .filter { it.genre == d.genre.name }
            is LibraryDrillDown.FolderDetail -> base.tracks
                .filter { !it.isRemote && it.folderPath == d.folder.path }
                .sortedBy { it.fileName.lowercase() }
            is LibraryDrillDown.PlaylistDetail -> extra.playlistTracks
        }.filter { matchesQuery(it, q) }

        fun isShown(track: Track) = matchesQuery(track, q) &&
            UnifiedLibrary.matches(track, base.source ?: LibrarySource.ALL)

        LibraryUiState(
            selectedTab = filter.tab,
            tabs = filter.tabs,
            searchQuery = filter.query,
            gridTabs = filter.gridTabs,
            favoriteKind = filter.favoriteKind,
            source = base.source,
            isScanning = filter.isScanning,
            lastScanMessage = filter.lastScanMessage,
            tracks = filteredTracks,
            allTracks = base.tracks,
            albums = albums,
            artists = artists,
            favoriteAlbums = albums.filter { it.isFavorite },
            favoriteArtists = artists.filter { it.isFavorite },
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
            historyTracks = extra.historyTracks.filter(::isShown),
            visTracks = extra.vis.filter(::isShown),
            drillDown = drillDown,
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

    fun selectFavoriteKind(kind: FavoriteKind) {
        favoriteKind.value = kind
    }

    fun setGrid(tab: LibraryTab, isGrid: Boolean) {
        viewModelScope.launch { settingsRepository.setGrid(tab, isGrid) }
    }

    /** Coming from another screen, where neither the search nor the chosen source were visible. */
    fun show(target: LibraryTarget) {
        searchQuery.value = ""
        when (target) {
            is LibraryTarget.Favorites -> {
                favoriteKind.value = target.kind
                selectTab(LibraryTab.FAVORITES)
            }
            is LibraryTarget.Detail -> {
                openDrillDown(target.drillDown)
                viewModelScope.launch { includeSourceOf(target.drillDown) }
            }
        }
    }

    private suspend fun includeSourceOf(target: LibraryDrillDown) {
        val source = settingsRepository.librarySource.first()
        val isHidden = libraryRepository.allTracks.first().none { track ->
            UnifiedLibrary.matches(track, source) && when (target) {
                is LibraryDrillDown.AlbumDetail -> track.albumId == target.album.id
                is LibraryDrillDown.ArtistDetail -> track.artist == target.artist.name
                else -> true
            }
        }
        if (isHidden) settingsRepository.setLibrarySource(LibrarySource.ALL)
    }

    val shuffleMethod: StateFlow<ShuffleMethod> = settingsRepository.shuffleMethod
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShuffleMethod.ROUNDS)

    /** Shuffles the section in that way, which is also the one of the next times. */
    fun shuffleSection(method: ShuffleMethod, onStarted: () -> Unit) {
        viewModelScope.launch {
            settingsRepository.setShuffleMethod(method)
            playSection(isShuffled = true, onStarted)
        }
    }

    /** Plays everything that the section shows. */
    fun playSection(isShuffled: Boolean, onStarted: () -> Unit) {
        val state = uiState.value
        viewModelScope.launch {
            val tracks = if (state.drillDown == null && state.selectedTab == LibraryTab.PLAYLISTS) {
                state.playlists.flatMap { libraryRepository.getTracksInPlaylistOnce(it.id) }.distinctBy { it.id }
            } else {
                state.sectionTracks()
            }
            if (tracks.isEmpty()) return@launch
            if (isShuffled) playerController.playShuffled(tracks) else playerController.playInOrder(tracks)
            onStarted()
        }
    }

    fun playMix(tracks: List<Track>) = playerController.playMix(tracks)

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
            lastScanMessage.value = manualScan.run()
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
                    val count = libraryRepository.readAllTracks()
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

    fun toggleFavorite(album: Album) {
        viewModelScope.launch { libraryRepository.toggleFavorite(album) }
    }

    fun toggleFavorite(artist: Artist) {
        viewModelScope.launch { libraryRepository.toggleFavorite(artist) }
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
        chosenDay.value = null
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
        val vis: List<Track>,
        val historyTracks: List<Track>,
        val drillDown: LibraryDrillDown?,
        val playlistTracks: List<Track>
    )

    private data class FilterState(
        val tab: LibraryTab,
        val tabs: List<LibraryTab>,
        val query: String,
        val favoriteKind: FavoriteKind,
        val gridTabs: Set<LibraryTab>,
        val isScanning: Boolean,
        val lastScanMessage: String?
    )
}
