package com.xpidermetal.app.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsCandidate
import com.xpidermetal.app.core.model.ScraperSiteConfig
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.core.model.LyricsSourceType
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsLostException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.data.lyrics.AlbumLyricsSelector
import com.xpidermetal.app.data.lyrics.AlbumTrackDownloadStatus
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LyricsSearchUiState(
    val track: Track? = null,
    val titleQuery: String = "",
    val artistQuery: String = "",
    val albumQuery: String = "",
    val isSearching: Boolean = false,
    val candidates: List<LyricsCandidate> = emptyList(),
    val selectedForPreview: LyricsCandidate? = null,
    /** Whether the first of [candidates] is this song for sure, and not only the most similar one. */
    val isFirstSure: Boolean = false,
    val hasSearched: Boolean = false,
    /** For a song that is only in Jellyfin, while the user confirms it. */
    val pendingUpload: String? = null,
    val isUploading: Boolean = false,
    val error: String? = null
)

data class AlbumDownloadUiState(
    val albumName: String = "",
    val tracks: List<Track> = emptyList(),
    val upgradePlainOnly: Boolean = true,
    val isRunning: Boolean = false,
    val hasStarted: Boolean = false,
    val statuses: List<AlbumTrackDownloadStatus> = emptyList()
)

@HiltViewModel
class LyricsSearchViewModel @Inject constructor(
    private val lyricsRepository: LyricsRepository,
    private val libraryRepository: LibraryRepository,
    private val jellyfinLyricsRepository: JellyfinLyricsRepository,
    private val strings: AppStrings,
    private val saver: LyricsSaver,
    settingsRepository: AppSettingsRepository
) : ViewModel() {

    private val _searchState = MutableStateFlow(LyricsSearchUiState())
    val searchState: StateFlow<LyricsSearchUiState> = _searchState.asStateFlow()

    private val _albumState = MutableStateFlow<AlbumDownloadUiState?>(null)
    val albumState: StateFlow<AlbumDownloadUiState?> = _albumState.asStateFlow()

    val scraperSites: StateFlow<List<ScraperSiteConfig>> = settingsRepository.lyricsSettings
        .map { it.scraperSites }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ScraperSiteConfig.Defaults
        )

    private val _saved = Channel<String>(Channel.CONFLATED)

    /** Tells, once, that the lyrics of the song were saved or uploaded: there is nothing else to do here. */
    val saved: Flow<String> = _saved.receiveAsFlow()

    val saving: StateFlow<LyricsSavingState> = saver.state

    private var searchJob: Job? = null
    private var saveJob: Job? = null
    private var albumJob: Job? = null

    fun loadTrackById(trackId: Long) {
        viewModelScope.launch {
            val track = libraryRepository.getTrackById(trackId) ?: return@launch
            startForTrack(track)
        }
    }

    fun startForTrack(track: Track) {
        _searchState.value = LyricsSearchUiState(
            track = track,
            titleQuery = track.title,
            artistQuery = track.artist,
            albumQuery = track.album
        )
        runSearch()
    }

    fun updateTitleQuery(value: String) {
        _searchState.update { it.copy(titleQuery = value) }
    }

    fun updateArtistQuery(value: String) {
        _searchState.update { it.copy(artistQuery = value) }
    }

    fun runSearch() {
        val current = _searchState.value
        val track = current.track ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.update { it.copy(isSearching = true, error = null) }
            val found = lyricsRepository.searchCandidates(
                title = current.titleQuery,
                artist = current.artistQuery,
                album = current.albumQuery,
                durationMs = track.durationMs
            ).filter { it.bestContent.isNotBlank() }.distinctBy { it.bestContent }
            val selection = AlbumLyricsSelector.select(
                MetalQueryNormalizer.normalize(current.titleQuery, current.artistQuery, current.albumQuery, track.durationMs),
                found, syncedOnly = false
            )
            val best = selection?.candidate
            _searchState.update {
                it.copy(
                    isSearching = false,
                    hasSearched = true,
                    candidates = listOfNotNull(best) + (found - setOfNotNull(best)),
                    // Its times are of another version if only its text was chosen
                    isFirstSure = selection != null && selection.isSynced == best?.isSynced
                )
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        _searchState.update { it.copy(isSearching = false, hasSearched = true) }
    }

    fun selectCandidateForPreview(candidate: LyricsCandidate?) {
        _searchState.update { it.copy(selectedForPreview = candidate) }
    }

    /** Saves them in this phone, or asks before sending them to the server if the song is only there. */
    fun use(content: String) {
        val track = _searchState.value.track ?: return
        _searchState.update {
            it.copy(selectedForPreview = null, error = null, pendingUpload = content.trim().takeIf { track.isRemote })
        }
        if (track.isRemote || saveJob?.isActive == true) return
        saveJob = viewModelScope.launch {
            val error = saver.save(track, content.trim())
            _searchState.update { it.copy(error = error) }
            if (error == null) _saved.trySend(strings.get(R.string.lyrics_saved))
        }
    }

    fun cancelSave() {
        saveJob?.cancel()
        _searchState.update { it.copy(pendingUpload = null) }
    }

    /** For a song that is only in Jellyfin: there is no file here to save them next to. */
    fun confirmUpload() {
        val current = _searchState.value
        val track = current.track ?: return
        val content = current.pendingUpload ?: return
        if (current.isUploading) return
        _searchState.update { it.copy(isUploading = true, pendingUpload = null) }
        viewModelScope.launch {
            var isUploaded = false
            val message = try {
                val lyrics = LrcParser.parse(content, LyricsSourceType.JELLYFIN)
                isUploaded = jellyfinLyricsRepository.uploadNew(track.id, lyrics)
                strings.get(if (isUploaded) R.string.lyrics_uploaded else R.string.lyrics_upload_kept)
            } catch (e: JellyfinException) {
                describeUploadFailure(e, strings)
            } catch (_: JellyfinLyricsLostException) {
                strings.get(R.string.lyrics_upload_lost)
            }
            // Another song may have been opened meanwhile
            if (_searchState.value.track?.id != track.id) return@launch
            _searchState.update { it.copy(isUploading = false, error = message.takeIf { !isUploaded }) }
            if (isUploaded) _saved.trySend(message)
        }
    }

    // ---- Per-album download flow ----

    fun openAlbumDownload(albumName: String, tracks: List<Track>) {
        albumJob?.cancel()
        _albumState.value = AlbumDownloadUiState(
            albumName = albumName,
            tracks = tracks
        )
    }

    fun updateAlbumUpgradePlain(upgrade: Boolean) {
        _albumState.update { it?.copy(upgradePlainOnly = upgrade) }
    }

    fun startAlbumDownload() {
        val st = _albumState.value ?: return
        if (st.isRunning) return
        albumJob?.cancel()
        albumJob = viewModelScope.launch {
            _albumState.update { it?.copy(isRunning = true, hasStarted = true) }
            lyricsRepository.downloadForAlbum(
                tracks = st.tracks,
                upgradePlainOnly = st.upgradePlainOnly
            ) { statuses ->
                _albumState.update { it?.copy(statuses = statuses) }
            }
            _albumState.update { it?.copy(isRunning = false) }
        }
    }

    fun dismissAlbumDownload() {
        albumJob?.cancel()
        _albumState.value = null
    }
}
