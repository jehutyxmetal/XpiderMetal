package com.jehutyx.apps.xpidermetal.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrackInfoUiState(val isLoading: Boolean = true, val track: Track? = null)

@HiltViewModel
class TrackInfoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    libraryRepository: LibraryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrackInfoUiState())
    val uiState: StateFlow<TrackInfoUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val trackId = savedStateHandle.get<Long>("trackId")
            // Its tags can be edited from here
            libraryRepository.knownTracks.map { tracks -> tracks.find { it.id == trackId } }.distinctUntilChanged()
                .collect { _uiState.value = TrackInfoUiState(isLoading = false, track = it) }
        }
    }
}
