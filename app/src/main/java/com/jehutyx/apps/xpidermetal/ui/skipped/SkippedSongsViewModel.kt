package com.jehutyx.apps.xpidermetal.ui.skipped

import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.core.util.SongSkip
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.repository.SkipRepository
import com.jehutyx.apps.xpidermetal.data.repository.SkippedSong
import com.jehutyx.apps.xpidermetal.data.repository.SongDeleter
import com.jehutyx.apps.xpidermetal.data.repository.SongsDeletion
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SkippedUiState(
    /** Those that are being asked about, only of the phone. Empty when nothing is asked. */
    val toDelete: List<Track> = emptyList(),
    /** Whether others were chosen that are not on the phone. */
    val hasRemote: Boolean = false,
    val isWorking: Boolean = false,
    /** What Android has to ask. */
    val request: IntentSender? = null,
    val message: String? = null
)

@HiltViewModel
class SkippedSongsViewModel @Inject constructor(
    private val skipRepository: SkipRepository,
    private val songDeleter: SongDeleter,
    private val strings: AppStrings,
    settingsRepository: AppSettingsRepository,
    val playerController: PlayerController
) : ViewModel() {

    /** Null until they are read. */
    val songs: StateFlow<List<SkippedSong>?> = skipRepository.songs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val limit: StateFlow<Int> = settingsRepository.skipLimit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongSkip.DEFAULT_TIMES)

    private val _state = MutableStateFlow(SkippedUiState())
    val state: StateFlow<SkippedUiState> = _state.asStateFlow()

    /** What Android was asked about, and what comes after it. */
    private var pending: SongsDeletion? = null
    private var deleted = 0
    private var failed = 0

    fun setKept(tracks: List<Track>, isKept: Boolean) {
        _state.update { it.copy(message = null) }
        viewModelScope.launch { skipRepository.setKept(tracks.map { it.id }, isKept) }
    }

    fun askToDelete(tracks: List<Track>) {
        val local = tracks.filter { !it.isStreamed }
        if (local.isNotEmpty()) _state.value = SkippedUiState(toDelete = local, hasRemote = local.size < tracks.size)
    }

    fun cancelDeletion() {
        _state.value = SkippedUiState()
    }

    fun confirmDeletion() {
        val tracks = _state.value.toDelete
        if (tracks.isEmpty() || _state.value.isWorking) return
        deleted = 0
        failed = 0
        run { songDeleter.deleteAll(tracks) }
    }

    /** What the user answered to Android. */
    fun onConsent(isGranted: Boolean) {
        val asked = pending ?: return
        pending = null
        if (isGranted) run { songDeleter.afterConsentOfAll(asked) } else finish()
    }

    private fun run(step: suspend () -> SongsDeletion) {
        _state.update { it.copy(isWorking = true, request = null) }
        viewModelScope.launch {
            val result = step()
            deleted += result.deleted.size
            failed += result.failed
            playerController.removeFromQueue(result.queueIds)
            skipRepository.forget(result.deleted.map { it.id })
            if (result.request == null) return@launch finish()
            pending = result
            _state.update { it.copy(request = result.request) }
        }
    }

    private fun finish() {
        val message = listOfNotNull(
            deleted.takeIf { it > 0 }?.let { strings.plural(R.plurals.skipped_deleted, it) },
            failed.takeIf { it > 0 }?.let { strings.plural(R.plurals.skipped_failed, it) }
        ).joinToString(" ")
        _state.value = SkippedUiState(message = message.ifEmpty { null })
    }
}
