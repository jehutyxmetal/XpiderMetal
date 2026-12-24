package com.xpidermetal.app.ui.mood

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.MoodSource
import com.xpidermetal.app.data.audio.AnalysisProgress
import com.xpidermetal.app.data.audio.SongAnalysisRepository
import com.xpidermetal.app.data.mood.MoodDetection
import com.xpidermetal.app.data.mood.MoodDetector
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.DetectedMood
import com.xpidermetal.app.data.repository.MoodRepository
import com.xpidermetal.app.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class MoodViewModel @Inject constructor(
    moodRepository: MoodRepository,
    private val detector: MoodDetector,
    private val settingsRepository: AppSettingsRepository,
    songAnalysis: SongAnalysisRepository,
    val playerController: PlayerController
) : ViewModel() {
    val state: StateFlow<MoodDetection> = detector.state

    val current: StateFlow<DetectedMood?> = moodRepository.current
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null if the AI of Settings can't tell a mood. */
    val source: StateFlow<MoodSource?> = settingsRepository.moodSource
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoodSource.PHONE)

    val acceptedAis: StateFlow<Set<MoodSource>> = settingsRepository.acceptedAiMoods
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val aiSettings: StateFlow<AiSyncSettings?> = settingsRepository.aiSyncSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while the library is not being measured. */
    val progress: StateFlow<AnalysisProgress?> = combine(songAnalysis.progress, settingsRepository.analyzesLibrary) { progress, isOn ->
        progress.takeIf { isOn && !it.isComplete }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun chooseAi(usesAi: Boolean) {
        detector.clear()
        viewModelScope.launch { settingsRepository.setUsesAiForMood(usesAi) }
    }

    fun acceptAi(source: MoodSource) {
        viewModelScope.launch {
            settingsRepository.acceptAiMood(source)
            chooseAi(true)
        }
    }

    fun detect(source: MoodSource, locale: Locale) = detector.start(source, locale)

    fun setScreenShown(isShown: Boolean) = detector.setScreenShown(isShown)

    fun save(name: String) = detector.save(name)
}

/** Only to reach the detector from the navigation. */
@HiltViewModel
class MoodReadyViewModel @Inject constructor(val detector: MoodDetector) : ViewModel()
