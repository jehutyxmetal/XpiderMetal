package com.xpidermetal.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.core.util.ListeningStats
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
    val playerController: PlayerController
) : ViewModel() {
    /** Null while it loads. */
    val stats: StateFlow<ListeningStats?> = libraryRepository.listeningStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
