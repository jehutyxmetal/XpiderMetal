package com.xpidermetal.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.player.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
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

    private val _pendingOffsetSaveContent = MutableStateFlow<String?>(null)
    val pendingOffsetSaveContent: StateFlow<String?> = _pendingOffsetSaveContent.asStateFlow()

    private val _offsetSaveMessage = MutableStateFlow<String?>(null)
    val offsetSaveMessage: StateFlow<String?> = _offsetSaveMessage.asStateFlow()

    init {
        viewModelScope.launch {
            playerController.state
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .collect { trackId ->
                    _offsetSaveMessage.value = null
                    if (trackId == null) {
                        _activeLyrics.value = null
                    } else {
                        reloadLyricsFor(trackId)
                    }
                }
        }
    }

    fun reloadCurrentLyrics() {
        val id = playerController.state.value.currentTrack?.id ?: return
        viewModelScope.launch { reloadLyricsFor(id) }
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
                    reloadLyricsFor(track.id)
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

    private suspend fun reloadLyricsFor(trackId: Long) {
        val freshTrack = libraryRepository.getTrackById(trackId)
        _activeLyrics.value = freshTrack?.takeIf { !it.isRemote }?.let { lyricsRepository.loadLyricsForTrack(it) }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(track.id, track.isFavorite)
        }
    }
}
