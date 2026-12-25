package com.jehutyx.apps.xpidermetal.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class WelcomeViewModel @Inject constructor(private val settingsRepository: AppSettingsRepository) : ViewModel() {
    val mode: StateFlow<AppMode> = settingsRepository.appMode.stateIn(viewModelScope, SharingStarted.Eagerly, AppMode.ADVANCED)
    val birthday: StateFlow<LocalDate?> = settingsRepository.birthday.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setMode(mode: AppMode) {
        viewModelScope.launch { settingsRepository.setAppMode(mode) }
    }

    fun setBirthday(day: LocalDate?) {
        viewModelScope.launch { settingsRepository.setBirthday(day) }
    }

    /** @param sawPermissions then the access to the files was already asked for here */
    fun finish(sawPermissions: Boolean) {
        viewModelScope.launch {
            if (sawPermissions) settingsRepository.setFileAccessAsked()
            settingsRepository.setWelcomeSeen(true)
        }
    }
}
