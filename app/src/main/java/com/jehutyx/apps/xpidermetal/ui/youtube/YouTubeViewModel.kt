package com.jehutyx.apps.xpidermetal.ui.youtube

import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadEntity
import kotlinx.coroutines.flow.first
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeQuality
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeDownload
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeDownloadManager
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeFolder
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeKind
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideo
import com.jehutyx.apps.xpidermetal.data.youtube.YtDlp
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** What is asked before a download can start. */
enum class YouTubeQuestion { FOLDER, MOBILE_DATA }

data class YouTubeUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    /** The one on the player. */
    val playing: YouTubeVideo? = null,
    /** YouTube doesn't let some of them be seen in other apps. */
    val hasPlayerFailed: Boolean = false,
    /** Null until something was searched. */
    val results: List<YouTubeVideo>? = null,
    /** Null if it went well; blank if there is no explanation. */
    val error: String? = null,
    val question: YouTubeQuestion? = null,
    val version: String? = null,
    val isUpdating: Boolean = false,
    val hasUpdateFailed: Boolean = false
)

@HiltViewModel
class YouTubeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val ytDlp: YtDlp,
    private val folder: YouTubeFolder,
    private val manager: YouTubeDownloadManager,
    private val playerController: PlayerController,
    private val settingsRepository: AppSettingsRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(YouTubeUiState(query = savedStateHandle.get<String>(QUERY).orEmpty(), version = ytDlp.version))
    val uiState: StateFlow<YouTubeUiState> = _uiState.asStateFlow()

    val downloads: StateFlow<List<YouTubeDownload>> = manager.downloads
    /** Null until it is read. */
    val history: StateFlow<List<YouTubeDownloadEntity>?> = manager.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun clearHistory() {
        viewModelScope.launch { manager.clearHistory() }
    }

    val folderName: StateFlow<String?> = folder.name.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val quality: StateFlow<YouTubeQuality> = settingsRepository.youTubeQuality
        .stateIn(viewModelScope, SharingStarted.Eagerly, YouTubeQuality())

    fun setQuality(quality: YouTubeQuality) {
        viewModelScope.launch { settingsRepository.setYouTubeQuality(quality) }
    }

    private var searchJob: Job? = null
    private var wanted: Pair<YouTubeVideo, YouTubeKind>? = null

    /** It was opened for a video and not to search, so there is no list to go back to. */
    val isForVideo: Boolean = savedStateHandle.get<Boolean>(IS_VIDEO) == true

    init {
        val id = savedStateHandle.get<String>(VIDEO_ID).orEmpty()
        if (id.isNotEmpty()) {
            val title = savedStateHandle.get<String>(TITLE).orEmpty()
            play(YouTubeVideo(id, title, savedStateHandle.get<String>(CHANNEL).orEmpty(), durationSec = null, views = null))
        } else if (_uiState.value.query.isNotBlank()) {
            search()
        }
    }

    /** The music stops, so as not to hear both. */
    fun play(video: YouTubeVideo) {
        playerController.pause()
        _uiState.update { it.copy(playing = video, hasPlayerFailed = false) }
    }

    fun closeVideo() = _uiState.update { it.copy(playing = null, hasPlayerFailed = false) }

    fun onPlayerError() = _uiState.update { it.copy(hasPlayerFailed = true) }

    fun setQuery(query: String) = _uiState.update { it.copy(query = query) }

    fun search() {
        val query = _uiState.value.query.trim()
        if (query.isEmpty()) return
        YouTubeVideo.idOf(query)?.let { return open(it) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, error = null) }
            try {
                val results = ytDlp.search(query)
                _uiState.update { it.copy(isSearching = false, results = results) }
                if (isForVideo) results.firstOrNull()?.let(::play)
            } catch (e: IOException) {
                _uiState.update { it.copy(isSearching = false, results = null, error = e.message.orEmpty()) }
            }
        }
    }

    /** What was in the clipboard. The page of a video opens at once. */
    fun paste(text: String) {
        val line = text.trim().lineSequence().firstOrNull().orEmpty()
        setQuery(line)
        if (YouTubeVideo.idOf(line) != null) search()
    }

    /** It plays at once, and its title comes later: yt-dlp takes a while. */
    private fun open(id: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(isSearching = false, error = null) }
        play(YouTubeVideo(id, title = "", channel = "", durationSec = null, views = null))
        searchJob = viewModelScope.launch {
            val video = try {
                ytDlp.find(id)
            } catch (_: IOException) {
                // It may still be downloaded, with its address as its name
                YouTubeVideo(id, title = id, channel = "YouTube", durationSec = null, views = null)
            }
            _uiState.update { if (it.playing?.id == id) it.copy(playing = video) else it }
        }
    }

    /** Asks first for whatever is missing. */
    fun download(video: YouTubeVideo, kind: YouTubeKind) {
        wanted = video to kind
        when {
            folderName.value == null -> _uiState.update { it.copy(question = YouTubeQuestion.FOLDER) }
            manager.isMetered -> _uiState.update { it.copy(question = YouTubeQuestion.MOBILE_DATA) }
            else -> startWanted()
        }
    }

    fun acceptMobileData() = startWanted()

    private fun startWanted() {
        _uiState.update { it.copy(question = null) }
        val (video, kind) = wanted ?: return
        wanted = null
        viewModelScope.launch { manager.download(video, kind, settingsRepository.youTubeQuality.first()) }
    }

    fun closeQuestion(keepWanted: Boolean = false) {
        if (!keepWanted) wanted = null
        _uiState.update { it.copy(question = null) }
    }

    /** Goes on with the download that asked for it. */
    fun chooseFolder(tree: Uri?) {
        if (tree == null) {
            wanted = null
            return
        }
        viewModelScope.launch {
            folder.choose(tree)
            if (wanted == null) return@launch
            if (manager.isMetered) _uiState.update { it.copy(question = YouTubeQuestion.MOBILE_DATA) } else startWanted()
        }
    }

    fun cancel(download: YouTubeDownload) = manager.cancel(download)

    fun updateYtDlp() {
        if (_uiState.value.isUpdating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdating = true, hasUpdateFailed = false) }
            val hasFailed = try {
                ytDlp.update()
                false
            } catch (_: IOException) {
                true
            }
            _uiState.update { it.copy(isUpdating = false, hasUpdateFailed = hasFailed, version = ytDlp.version) }
        }
    }

    companion object {
        const val QUERY = "query"
        const val IS_VIDEO = "isVideo"
        const val VIDEO_ID = "id"
        const val TITLE = "title"
        const val CHANNEL = "channel"
    }
}
