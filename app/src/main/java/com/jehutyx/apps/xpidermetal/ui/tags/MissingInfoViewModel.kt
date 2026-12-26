package com.jehutyx.apps.xpidermetal.ui.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.CoverSource
import com.jehutyx.apps.xpidermetal.data.tags.IncompleteSong
import com.jehutyx.apps.xpidermetal.data.tags.InfoSearch
import com.jehutyx.apps.xpidermetal.data.tags.MissingInfoRepository
import com.jehutyx.apps.xpidermetal.data.tags.SongTagRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class MissingInfoWork { READING, SEARCHING, SAVING }

data class MissingInfoUiState(
    /** Null until the files are read. */
    val songs: List<IncompleteSong>? = null,
    /** Only the songs that lack this one, or all of them if null. */
    val filter: MissingInfo? = null,
    val selected: Set<Long> = emptySet(),
    /** What each song that was looked for got. */
    val found: Map<Long, InfoSearch> = emptyMap(),
    val work: MissingInfoWork? = MissingInfoWork.READING,
    val done: Int = 0,
    val total: Int = 0,
    val message: String? = null
) {
    val shown: List<IncompleteSong> get() = songs.orEmpty().filter { filter == null || filter in it.missing }
    val chosen: List<IncompleteSong> get() = shown.filter { it.track.id in selected }

    /** Of the chosen ones, those with something to write. */
    val toSave: List<IncompleteSong> get() = chosen.filter { found[it.track.id]?.info != null }
}

@HiltViewModel
class MissingInfoViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val missingInfo: MissingInfoRepository,
    private val tagRepository: SongTagRepository,
    private val coverSource: CoverSource,
    private val strings: AppStrings,
    safFolderManager: SafFolderManager
) : ViewModel() {
    private val _state = MutableStateFlow(MissingInfoUiState())
    val state: StateFlow<MissingInfoUiState> = _state.asStateFlow()

    /** Whether some of the chosen songs are in a folder where nothing can be written. */
    val needsPermission: StateFlow<Boolean> = combine(_state, libraryRepository.safFolders) { state, granted ->
        state.chosen.any { !safFolderManager.hasWriteAccessForFolder(it.track.folderPath, granted) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var searchJob: Job? = null
    private var editedId: Long? = null

    init {
        viewModelScope.launch {
            val tracks = libraryRepository.getLibraryFilesOnce()
            _state.update { it.copy(total = tracks.size) }
            val songs = missingInfo.incomplete(tracks) { done -> _state.update { it.copy(done = done) } }
            _state.update { it.copy(songs = songs.sortedWith(ORDER), work = null) }
        }
    }

    fun setFilter(filter: MissingInfo?) = _state.update { it.copy(filter = filter, selected = emptySet()) }

    fun toggle(id: Long) = _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun toggleAll() = _state.update { state ->
        val all = state.shown.mapTo(HashSet()) { it.track.id }
        state.copy(selected = if (state.selected.containsAll(all)) emptySet() else all)
    }

    fun search() {
        val songs = _state.value.chosen
        if (songs.isEmpty() || _state.value.work != null) return
        _state.update { it.copy(work = MissingInfoWork.SEARCHING, done = 0, total = songs.size, message = null) }
        searchJob = viewModelScope.launch {
            songs.forEachIndexed { index, song ->
                val result = missingInfo.search(song)
                _state.update { state ->
                    // The user has to look at the doubtful ones and choose them
                    val stays = result.info?.isSure == true
                    state.copy(
                        done = index + 1,
                        found = state.found + (song.track.id to result),
                        selected = if (stays) state.selected else state.selected - song.track.id
                    )
                }
            }
            _state.update { it.copy(work = null) }
        }
    }

    /** What was found until now stays. */
    fun stopSearch() {
        searchJob?.cancel()
        _state.update { it.copy(work = null) }
    }

    fun save() {
        val state = _state.value
        val songs = state.toSave
        if (songs.isEmpty() || state.work != null) return
        _state.update { it.copy(work = MissingInfoWork.SAVING, done = 0, total = songs.size, message = null) }
        viewModelScope.launch {
            val infos = songs.associate { it.track to state.found.getValue(it.track.id).info!! }
            // The songs of an album share their cover, and usually go together
            var last: Pair<String, CoverImage?>? = null
            val result = tagRepository.saveEach(
                changes = infos.mapValues { it.value.fields },
                title = strings.get(R.string.missing_title),
                coverOf = { track ->
                    infos.getValue(track).let { info ->
                        info.coverUrl?.let { url ->
                            last?.takeIf { it.first == url }?.second ?: download(url, info.thumbnailUrl).also { last = url to it }
                        }
                    }
                },
                onProgress = { done -> _state.update { it.copy(done = done) } }
            )
            recheck(songs.map { it.track })
            val saved = strings.plural(R.plurals.missing_saved, result.saved).takeIf { result.saved > 0 }
            _state.update { it.copy(work = null, message = (listOfNotNull(saved) + result.errors).joinToString("\n")) }
        }
    }

    private suspend fun download(url: String, smallUrl: String?): CoverImage? {
        // The big one doesn't always exist
        val bytes = coverSource.download(url) ?: smallUrl?.let { coverSource.download(it) }
        return bytes?.let { withContext(Dispatchers.Default) { CoverImages.prepare(it) } }
    }

    /** The user goes to the editor of that song. */
    fun onEdit(track: Track) {
        editedId = track.id
    }

    fun onReturn() {
        val id = editedId ?: return
        editedId = null
        val song = _state.value.songs.orEmpty().find { it.track.id == id } ?: return
        viewModelScope.launch { recheck(listOf(song.track)) }
    }

    /** Those that now have it all leave the list. */
    private suspend fun recheck(tracks: List<Track>) {
        val ids = tracks.mapTo(HashSet()) { it.id }
        val now = missingInfo.incomplete(libraryRepository.getLibraryFilesOnce().filter { it.id in ids })
        _state.update { state ->
            state.copy(
                songs = (state.songs.orEmpty().filter { it.track.id !in ids } + now).sortedWith(ORDER),
                found = state.found - ids,
                selected = state.selected - ids
            )
        }
    }

    private companion object {
        /** The songs of a folder together. */
        val ORDER = compareBy<IncompleteSong>({ it.track.folderPath.lowercase() }, { it.track.fileName.lowercase() })
    }
}
