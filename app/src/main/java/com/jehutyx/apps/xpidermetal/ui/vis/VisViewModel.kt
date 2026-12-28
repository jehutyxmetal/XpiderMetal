package com.jehutyx.apps.xpidermetal.ui.vis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.VisPlay
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.components.SongChoices
import com.jehutyx.apps.xpidermetal.ui.components.SongSet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VisUiState(
    val songs: List<Track> = emptyList(),
    val profile: VisProfile? = null,
    /** By the id of the song. */
    val comments: Map<Long, String> = emptyMap(),
    val play: VisPlay? = null
)

@HiltViewModel
class VisViewModel @Inject constructor(
    private val visRepository: VisRepository,
    libraryRepository: LibraryRepository,
    val playerController: PlayerController
) : ViewModel() {

    /** Null until it is read. */
    val state: StateFlow<VisUiState?> = combine(visRepository.songs, visRepository.profile, visRepository.comments, visRepository.play, ::VisUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val choices: StateFlow<SongChoices> = SongSet.choices(libraryRepository)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongChoices())

    fun remove(track: Track) {
        viewModelScope.launch { visRepository.set(track.id, isVis = false) }
    }

    fun comment(track: Track, text: String) {
        viewModelScope.launch { visRepository.comment(track.id, text) }
    }

    fun choose(tracks: List<Track>) {
        viewModelScope.launch {
            val before = visRepository.ids.first()
            val now = tracks.mapTo(HashSet()) { it.id }
            // The first that was chosen stays on top
            tracks.asReversed().filter { it.id !in before }.forEach { visRepository.set(it.id, isVis = true) }
            visRepository.songs.first().filter { it.id !in now }.forEach { visRepository.set(it.id, isVis = false) }
        }
    }
}
