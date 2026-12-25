package com.jehutyx.apps.xpidermetal.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.util.ListeningStats
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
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
