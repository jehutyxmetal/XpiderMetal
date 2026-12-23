package com.xpidermetal.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.player.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How the search in Jellyfin goes, for a song without lyrics on this phone. */
enum class ServerLyricsState { NOT_NEEDED, LOADING, NONE, FAILED }

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val jellyfinLyricsRepository: JellyfinLyricsRepository,
    jellyfinCatalog: JellyfinCatalogRepository,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings
) : ViewModel() {

    val progressEffect: StateFlow<ProgressEffect> = settingsRepository.progressEffect
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressEffect.SEGMENTS)

    fun setProgressEffect(effect: ProgressEffect) {
        viewModelScope.launch { settingsRepository.setProgressEffect(effect) }
    }

    private val _activeLyrics = MutableStateFlow<ParsedLyrics?>(null)
    val activeLyrics: StateFlow<ParsedLyrics?> = _activeLyrics.asStateFlow()

    private val _serverLyrics = MutableStateFlow(ServerLyricsState.NOT_NEEDED)
    val serverLyrics: StateFlow<ServerLyricsState> = _serverLyrics.asStateFlow()

    /** The same song on this phone, for one that comes from Jellyfin, or in Jellyfin for one of this phone. */
    private val links = jellyfinCatalog.links
    private var lyricsJob: Job? = null

    private val _pendingOffsetSaveContent = MutableStateFlow<String?>(null)
    val pendingOffsetSaveContent: StateFlow<String?> = _pendingOffsetSaveContent.asStateFlow()

    private val _offsetSaveMessage = MutableStateFlow<String?>(null)
    val offsetSaveMessage: StateFlow<String?> = _offsetSaveMessage.asStateFlow()

    init {
        viewModelScope.launch {
            var shownId: Long? = null
            combine(playerController.state.map { it.currentTrack?.id }, links) { id, links ->
                Triple(id, links.localIds[id], links.copies[id])
            }.distinctUntilChanged().collect { (trackId) ->
                // Those of the previous song would stay while the server answers
                if (trackId != shownId) {
                    _offsetSaveMessage.value = null
                    _activeLyrics.value = null
                }
                shownId = trackId
                if (trackId != null) loadLyrics(trackId)
            }
        }
    }

    fun reloadCurrentLyrics() {
        val id = playerController.state.value.currentTrack?.id ?: return
        loadLyrics(id)
    }

    fun requestSaveOffsetLyrics(content: String) {
        _pendingOffsetSaveContent.value = content
    }

    fun cancelSaveOffsetLyrics() {
        _pendingOffsetSaveContent.value = null
    }

    fun confirmSaveOffsetLyrics(target: LyricsSaveTarget) {
        val track = playerController.state.value.currentTrack ?: return
        val content = _pendingOffsetSaveContent.value ?: return
        _pendingOffsetSaveContent.value = null
        viewModelScope.launch {
            when (val res = lyricsRepository.saveLyrics(track, content, target)) {
                is LyricsSaveResult.Success -> {
                    _offsetSaveMessage.value = strings.get(R.string.offset_saved)
                    loadLyrics(track.id)
                }
                is LyricsSaveResult.NeedsSafPermission -> {
                    _offsetSaveMessage.value = strings.get(R.string.saf_missing_for_folder, res.folderPath)
                }
                is LyricsSaveResult.Error -> {
                    _offsetSaveMessage.value = res.message
                }
            }
        }
    }

    /** Those of this phone first, and otherwise those of Jellyfin. */
    private fun loadLyrics(trackId: Long) {
        lyricsJob?.cancel()
        _serverLyrics.value = ServerLyricsState.NOT_NEEDED
        lyricsJob = viewModelScope.launch {
            val track = libraryRepository.getTrackById(links.value.localIds[trackId] ?: trackId)
            val local = track?.takeIf { !it.isRemote }?.let { lyricsRepository.loadLyricsForTrack(it) }
            if (local != null || (trackId >= 0 && trackId !in links.value.copies)) {
                _activeLyrics.value = local
                return@launch
            }
            _serverLyrics.value = ServerLyricsState.LOADING
            try {
                val found = jellyfinLyricsRepository.load(trackId)
                _activeLyrics.value = found
                _serverLyrics.value = if (found == null) ServerLyricsState.NONE else ServerLyricsState.NOT_NEEDED
            } catch (_: JellyfinException) {
                _serverLyrics.value = ServerLyricsState.FAILED
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(track.id, track.isFavorite)
        }
    }
}
