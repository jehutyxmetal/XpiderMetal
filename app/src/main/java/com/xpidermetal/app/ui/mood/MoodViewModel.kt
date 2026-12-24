package com.xpidermetal.app.ui.mood

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.MoodSource
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.ai.MoodAiException
import com.xpidermetal.app.data.audio.AnalysisProgress
import com.xpidermetal.app.data.audio.SongAnalysisRepository
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.DetectedMood
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.repository.MoodPlaylist
import com.xpidermetal.app.data.repository.MoodRepository
import com.xpidermetal.app.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class MoodUiState(
    val isWorking: Boolean = false,
    val playlist: MoodPlaylist? = null,
    val error: String? = null,
    /** The name with which it was saved. */
    val savedAs: String? = null
)

@HiltViewModel
class MoodViewModel @Inject constructor(
    private val moodRepository: MoodRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    songAnalysis: SongAnalysisRepository,
    private val strings: AppStrings,
    val playerController: PlayerController
) : ViewModel() {
    private val _state = MutableStateFlow(MoodUiState())
    val state: StateFlow<MoodUiState> = _state.asStateFlow()
    private var job: Job? = null

    val current: StateFlow<DetectedMood?> = moodRepository.current
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val source: StateFlow<MoodSource> = settingsRepository.moodSource
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoodSource.PHONE)

    val acceptedAis: StateFlow<Set<MoodSource>> = settingsRepository.acceptedAiMoods
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val aiSettings: StateFlow<AiSyncSettings?> = settingsRepository.aiSyncSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while the library is not being measured. */
    val progress: StateFlow<AnalysisProgress?> = combine(songAnalysis.progress, settingsRepository.analyzesLibrary) { progress, isOn ->
        progress.takeIf { isOn && !it.isComplete }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun chooseSource(source: MoodSource) {
        job?.cancel()
        _state.value = MoodUiState()
        viewModelScope.launch { settingsRepository.setMoodSource(source) }
    }

    fun acceptAi(source: MoodSource) {
        viewModelScope.launch {
            settingsRepository.acceptAiMood(source)
            chooseSource(source)
        }
    }

    fun detect(locale: Locale) {
        if (_state.value.isWorking) return
        _state.value = MoodUiState(isWorking = true)
        job = viewModelScope.launch {
            val result = try {
                val playlist = moodRepository.createPlaylist(settingsRepository.moodSource.first(), locale)
                when {
                    playlist == null -> MoodUiState(
                        error = strings.get(
                            if (libraryRepository.getLastPlayed() == null) R.string.mood_no_history else R.string.mood_unknown
                        )
                    )
                    playlist.tracks.isEmpty() -> MoodUiState(playlist = playlist, error = strings.get(R.string.mood_no_songs))
                    else -> MoodUiState(playlist = playlist)
                }
            } catch (e: MoodAiException) {
                MoodUiState(error = e.message)
            }
            _state.value = result
        }
    }

    fun save(name: String) {
        val current = _state.value
        val playlist = current.playlist ?: return
        if (current.savedAs != null) return
        // At once, so that a double tap doesn't save it twice
        _state.value = current.copy(savedAs = name)
        viewModelScope.launch {
            val saved = libraryRepository.createPlaylist(name, playlist.tracks)
            if (_state.value.playlist === playlist) _state.value = _state.value.copy(savedAs = saved)
        }
    }
}
