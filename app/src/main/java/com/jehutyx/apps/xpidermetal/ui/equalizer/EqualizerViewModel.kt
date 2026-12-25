package com.jehutyx.apps.xpidermetal.ui.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.AudioSettings
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.core.model.ReplayGainMode
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.core.audio.AutoEqCurve
import com.jehutyx.apps.xpidermetal.player.AutoEqualizerMode
import com.jehutyx.apps.xpidermetal.player.EqualizerController
import com.jehutyx.apps.xpidermetal.player.EqualizerHardwareInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    equalizerController: EqualizerController,
    autoEqualizer: AutoEqualizerMode
) : ViewModel() {

    val audioSettings: StateFlow<AudioSettings> = settingsRepository.audioSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AudioSettings()
    )

    val hardwareInfo: StateFlow<EqualizerHardwareInfo> = equalizerController.hardwareInfo

    val autoEqCurve: StateFlow<AutoEqCurve?> = autoEqualizer.curve

    fun setAutoEq(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoEq(isOn) }
    }

    fun setEqEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setEqEnabled(enabled) }
    }

    fun selectPreset(preset: EqPreset) {
        viewModelScope.launch { settingsRepository.setEqPreset(preset) }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = audioSettings.value
        val base = (if (current.eqPreset == EqPreset.CUSTOM) current.customBandLevelsMb else current.eqPreset.bandLevelsMb)
            .toMutableList()
        while (base.size <= bandIndex) base.add(0)
        base[bandIndex] = levelMb
        viewModelScope.launch { settingsRepository.setCustomBandLevels(base) }
    }

    fun setBassBoost(strength: Int) {
        viewModelScope.launch { settingsRepository.setBassBoost(strength) }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        viewModelScope.launch { settingsRepository.setReplayGainMode(mode) }
    }

    fun setReplayGainPreamp(db: Float) {
        viewModelScope.launch { settingsRepository.setReplayGainPreamp(db) }
    }

    fun setGaplessEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setGaplessEnabled(enabled) }
    }
}
