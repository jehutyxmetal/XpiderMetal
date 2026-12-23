package com.xpidermetal.app.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsCandidate
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.ScraperSiteConfig
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.core.model.LyricsSourceType
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsLostException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.data.lyrics.AlbumTrackDownloadStatus
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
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
    val pendingSaveContent: String? = null,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val needsSafFolderPath: String? = null
)

data class AlbumDownloadUiState(
    val albumName: String = "",
    val tracks: List<Track> = emptyList(),
    val selectedTarget: LyricsSaveTarget = LyricsSaveTarget.BOTH,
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

    private var searchJob: Job? = null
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
            _searchState.update {
                it.copy(
                    isSearching = true,
                    statusMessage = null,
                    needsSafFolderPath = null
                )
            }
            val found = lyricsRepository.searchCandidates(
                title = current.titleQuery,
                artist = current.artistQuery,
                album = current.albumQuery,
                durationMs = track.durationMs
            )
            _searchState.update {
                it.copy(
                    isSearching = false,
                    candidates = found,
                    statusMessage = if (found.isEmpty()) {
                        strings.get(R.string.search_no_results)
                    } else null
                )
            }
        }
    }

    fun selectCandidateForPreview(candidate: LyricsCandidate?) {
        _searchState.update { it.copy(selectedForPreview = candidate) }
    }

    fun requestSaveContent(content: String) {
        _searchState.update {
            it.copy(
                selectedForPreview = null,
                pendingSaveContent = content.trim(),
                statusMessage = null,
                needsSafFolderPath = null
            )
        }
    }

    fun cancelPendingSave() {
        _searchState.update { it.copy(pendingSaveContent = null) }
    }

    fun confirmSave(target: LyricsSaveTarget) {
        val current = _searchState.value
        val track = current.track ?: return
        val content = current.pendingSaveContent ?: return

        viewModelScope.launch {
            _searchState.update { it.copy(isSaving = true, pendingSaveContent = null) }
            when (val res = lyricsRepository.saveLyrics(track, content, target)) {
                is LyricsSaveResult.Success -> {
                    val refreshed = libraryRepository.getTrackById(track.id) ?: track
                    _searchState.update {
                        it.copy(
                            track = refreshed,
                            isSaving = false,
                            needsSafFolderPath = null,
                            statusMessage = when (target) {
                                LyricsSaveTarget.LRC_FILE -> strings.get(R.string.saved_lrc)
                                LyricsSaveTarget.EMBED_AUDIO -> strings.get(R.string.saved_embedded, track.format.displayLabel)
                                LyricsSaveTarget.BOTH -> strings.get(R.string.saved_both, track.format.displayLabel)
                            }
                        )
                    }
                }
                is LyricsSaveResult.NeedsSafPermission -> {
                    _searchState.update {
                        it.copy(
                            isSaving = false,
                            pendingSaveContent = content,
                            needsSafFolderPath = res.folderPath,
                            statusMessage = strings.get(R.string.saf_needed_to_save, res.folderPath)
                        )
                    }
                }
                is LyricsSaveResult.Error -> {
                    _searchState.update {
                        it.copy(
                            isSaving = false,
                            statusMessage = res.message
                        )
                    }
                }
            }
        }
    }

    /** For a song that is only in Jellyfin: there is no file here to save them next to. */
    fun confirmUpload() {
        val current = _searchState.value
        val track = current.track ?: return
        val content = current.pendingSaveContent ?: return
        if (current.isSaving) return
        _searchState.update { it.copy(isSaving = true, pendingSaveContent = null) }
        viewModelScope.launch {
            val message = try {
                val lyrics = LrcParser.parse(content, LyricsSourceType.JELLYFIN)
                val isUploaded = jellyfinLyricsRepository.uploadNew(track.id, lyrics)
                strings.get(if (isUploaded) R.string.lyrics_uploaded else R.string.lyrics_upload_kept)
            } catch (e: JellyfinException) {
                describeUploadFailure(e, strings)
            } catch (_: JellyfinLyricsLostException) {
                strings.get(R.string.lyrics_upload_lost)
            }
            // Another song may have been opened meanwhile
            _searchState.update { if (it.track?.id == track.id) it.copy(isSaving = false, statusMessage = message) else it }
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

    fun updateAlbumSaveTarget(target: LyricsSaveTarget) {
        _albumState.update { it?.copy(selectedTarget = target) }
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
                target = st.selectedTarget,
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
