package com.jehutyx.apps.xpidermetal.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.AppLanguage
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.DarkModePreference
import com.jehutyx.apps.xpidermetal.core.model.ThemeConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.core.model.TitleFont
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WelcomeViewModel @Inject constructor(private val settingsRepository: AppSettingsRepository) : ViewModel() {
    val mode: StateFlow<AppMode> = settingsRepository.appMode.stateIn(viewModelScope, SharingStarted.Eagerly, AppMode.ADVANCED)
    val theme: StateFlow<ThemeConfig> = settingsRepository.themeConfig.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeConfig())

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setTitleFont(font: TitleFont) {
        viewModelScope.launch { settingsRepository.setTitleFont(font) }
    }

    fun setDarkMode(preference: DarkModePreference) {
        viewModelScope.launch { settingsRepository.setDarkMode(preference) }
    }

    fun setPalette(palette: CustomThemePalette) {
        viewModelScope.launch { settingsRepository.setCustomPalette(palette) }
    }

    fun setMode(mode: AppMode) {
        viewModelScope.launch { settingsRepository.setAppMode(mode) }
    }

    fun finish() {
        viewModelScope.launch {
            // It was already asked for in the last page
            settingsRepository.setFileAccessAsked()
            settingsRepository.setWelcomeSeen(true)
        }
    }
}
