package com.xpidermetal.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.core.model.EqPreset
import com.xpidermetal.app.core.model.SurpriseEra
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.player.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val tracks: List<Track> = emptyList(),
    val lastPlayed: Track? = null,
    val recentlyAdded: List<Track> = emptyList(),
    val eraCounts: Map<SurpriseEra, Int> = emptyMap()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
    settingsRepository: AppSettingsRepository,
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        libraryRepository.allTracks,
        libraryRepository.recentHistory
    ) { tracks, history ->
        HomeUiState(
            tracks = tracks,
            lastPlayed = history.firstOrNull(),
            recentlyAdded = tracks
                .sortedWith(compareByDescending<Track> { it.dateAddedSec }.thenByDescending { it.id })
                .take(RECENTLY_ADDED),
            eraCounts = SurpriseEra.entries.associateWith { era -> tracks.count(era::matches) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** The preset in use, or null while the equalizer is off. */
    val activeEqPreset: StateFlow<EqPreset?> = settingsRepository.audioSettings
        .map { settings -> settings.eqPreset.takeIf { settings.eqEnabled } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun surprise(era: SurpriseEra) {
        playerController.playShuffled(uiState.value.tracks.filter(era::matches))
    }

    fun playRecentlyAdded(index: Int) {
        playerController.playTracks(uiState.value.recentlyAdded, index)
    }

    /** Goes on with the album or whatever is loaded; otherwise plays just that song. */
    fun playLast() {
        val last = uiState.value.lastPlayed ?: return
        val playback = playerController.state.value
        if (playback.currentTrack?.id != last.id) {
            playerController.playTracks(listOf(last))
        } else if (!playback.isPlaying) {
            playerController.playPause()
        }
    }

    private companion object {
        const val RECENTLY_ADDED = 20
    }
}
