package com.jehutyx.apps.xpidermetal.ui.info

import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.repository.SongDeleteResult
import com.jehutyx.apps.xpidermetal.data.repository.SongDeleter
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrackInfoUiState(val isLoading: Boolean = true, val track: Track? = null)

/** A song that is about to be deleted. With a [request], Android has to ask the user. */
data class SongDeletion(
    val track: Track,
    val isWorking: Boolean = false,
    val request: IntentSender? = null,
    val error: String? = null
)

@HiltViewModel
class TrackInfoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    libraryRepository: LibraryRepository,
    private val songDeleter: SongDeleter,
    private val playerController: PlayerController
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrackInfoUiState())
    val uiState: StateFlow<TrackInfoUiState> = _uiState.asStateFlow()

    private val _deletion = MutableStateFlow<SongDeletion?>(null)
    val deletion: StateFlow<SongDeletion?> = _deletion.asStateFlow()

    private val _isDeleted = MutableStateFlow(false)

    /** There is nothing left to show. */
    val isDeleted: StateFlow<Boolean> = _isDeleted.asStateFlow()

    fun askToDelete(track: Track) {
        _deletion.value = SongDeletion(track)
    }

    fun cancelDeletion() {
        _deletion.value = null
    }

    fun confirmDeletion() = runDeletion { songDeleter.delete(it) }

    /** What the user answered to Android. */
    fun onDeletionConsent(isGranted: Boolean) {
        if (isGranted) runDeletion { songDeleter.afterConsent(it) } else cancelDeletion()
    }

    private fun runDeletion(step: suspend (Track) -> SongDeleteResult) {
        val track = _deletion.value?.track ?: return
        _deletion.value = SongDeletion(track, isWorking = true)
        viewModelScope.launch {
            when (val result = step(track)) {
                is SongDeleteResult.Deleted -> {
                    playerController.removeFromQueue(result.ids)
                    _deletion.value = null
                    _isDeleted.value = true
                }
                is SongDeleteResult.NeedsConsent -> _deletion.value = SongDeletion(track, isWorking = true, request = result.request)
                is SongDeleteResult.Failed -> _deletion.value = SongDeletion(track, error = result.message)
            }
        }
    }

    init {
        viewModelScope.launch {
            val trackId = savedStateHandle.get<Long>("trackId")
            // Its tags can be edited from here
            libraryRepository.knownTracks.map { tracks -> tracks.find { it.id == trackId } }.distinctUntilChanged()
                .collect { _uiState.value = TrackInfoUiState(isLoading = false, track = it) }
        }
    }
}
