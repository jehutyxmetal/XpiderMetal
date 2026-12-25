package com.jehutyx.apps.xpidermetal.ui.tags

import com.jehutyx.apps.xpidermetal.data.tags.TagSaveResult
import com.jehutyx.apps.xpidermetal.data.tags.SongPicture
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.atLeast
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.CoverResult
import com.jehutyx.apps.xpidermetal.data.tags.CoverSource
import com.jehutyx.apps.xpidermetal.data.tags.FileOrganizer
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongTagRepository
import com.jehutyx.apps.xpidermetal.ui.lyrics.WORK_DIALOG_MS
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

data class CoverSearch(
    val artist: String,
    val album: String,
    /** Null while it searches. */
    val results: List<CoverResult>? = null,
    val hasFailed: Boolean = false
)

data class TagEditorUiState(
    val isLoading: Boolean = true,
    /** Null if it is not in the library, or its file can't be read. */
    val track: Track? = null,
    val saved: Map<SongField, String> = emptyMap(),
    val fields: Map<SongField, String> = emptyMap(),
    val cover: ByteArray? = null,
    /** Whether everything that a file can have is shown. */
    val isAdvanced: Boolean = false,
    /** All of the file, the cover first. */
    val pictures: List<SongPicture> = emptyList(),
    /** The songs of the same album on the phone, this one too. */
    val albumTracks: List<Track> = emptyList(),
    val isCoverForAlbum: Boolean = true,
    val search: CoverSearch? = null,
    /** What is happening, which can't be interrupted. */
    val working: String? = null,
    /** It takes a while, and doesn't need this screen. */
    val isSavingAlbum: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
) {
    val changes: Map<SongField, String> get() = fields.filter { (field, value) -> value.trim() != saved[field].orEmpty() }
    val canSave: Boolean get() = working == null && changes.isNotEmpty() && fields[SongField.TITLE].orEmpty().isNotBlank()
}

@HiltViewModel
class TagEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val libraryRepository: LibraryRepository,
    private val tagRepository: SongTagRepository,
    private val coverSource: CoverSource,
    private val organizer: FileOrganizer,
    private val strings: AppStrings,
    safFolderManager: SafFolderManager
) : ViewModel() {
    private val trackId: Long = savedStateHandle["trackId"] ?: 0L
    private var searchJob: Job? = null

    private val _uiState = MutableStateFlow(TagEditorUiState())
    val uiState: StateFlow<TagEditorUiState> = _uiState.asStateFlow()

    /** Nothing can be saved in a folder that the user has not authorized. */
    val needsPermission: StateFlow<Boolean> = combine(_uiState, libraryRepository.safFolders) { state, granted ->
        state.track != null && !safFolderManager.hasWriteAccessForFolder(state.track.folderPath, granted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch { load() }
    }

    /** Keeps what was written and not saved yet. */
    private suspend fun load() {
        val local = libraryRepository.getLocalTracksOnce()
        val track = local.find { it.id == trackId }
        val tags = track?.let { tagRepository.load(it) }
        val pictures = track?.let { tagRepository.pictures(it) }.orEmpty()
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                track = track.takeIf { tags != null },
                saved = tags?.fields.orEmpty(),
                fields = tags?.fields.orEmpty() + state.changes,
                cover = tags?.cover,
                pictures = pictures,
                albumTracks = local.filter { it.albumId == track?.albumId }
            )
        }
    }

    fun setField(field: SongField, value: String) {
        val clean = if (field.isNumber) value.filter(Char::isDigit).take(4) else value.replace("\n", " ")
        _uiState.update { it.copy(fields = it.fields + (field to clean), message = null) }
    }

    fun setCoverForAlbum(isForAlbum: Boolean) = _uiState.update { it.copy(isCoverForAlbum = isForAlbum) }

    fun save() {
        val state = _uiState.value
        val track = state.track ?: return
        if (!state.canSave) return
        val changes = state.changes
        _uiState.update { it.copy(working = strings.get(R.string.tags_saving), message = null) }
        viewModelScope.launch {
            val result = atLeast(WORK_DIALOG_MS) { tagRepository.save(listOf(track), changes, cover = null) }
            // What was written is now in the file
            if (result.saved > 0) _uiState.update { it.copy(saved = it.saved + changes.mapValues { (_, value) -> value.trim() }) }
            finish(result.errors, strings.get(R.string.tags_saved))
        }
    }

    fun setAdvanced(isAdvanced: Boolean) = _uiState.update { it.copy(isAdvanced = isAdvanced) }

    fun addPictures(uris: List<Uri>) = editPictures { track ->
        val images = uris.map { tagRepository.readImage(it) }
        val result = tagRepository.addPictures(track, images.filterNotNull())
        if (null in images) result.copy(errors = result.errors + strings.get(R.string.cover_failed)) else result
    }

    fun removePicture(picture: SongPicture) = editPictures { tagRepository.removePicture(it, picture) }

    fun useAsCover(picture: SongPicture) = editPictures { tagRepository.setFrontCover(listOf(it), picture) {} }

    private fun editPictures(edit: suspend (Track) -> TagSaveResult) {
        val state = _uiState.value
        val track = state.track ?: return
        if (state.working != null) return
        _uiState.update { it.copy(working = strings.get(R.string.tags_images_saving), message = null) }
        viewModelScope.launch { finish(edit(track).errors, strings.get(R.string.tags_images_saved)) }
    }

    fun useLocalImage(uri: Uri) = attach(strings.get(R.string.cover_reading)) { tagRepository.readImage(uri) }

    /** Downloads it and puts it in the files, all at once. */
    fun useWebImage(result: CoverResult) {
        closeSearch()
        attach(strings.get(R.string.cover_downloading)) {
            // The big one doesn't always exist
            val bytes = coverSource.download(result.imageUrl) ?: coverSource.download(result.thumbnailUrl)
            bytes?.let { withContext(Dispatchers.Default) { CoverImages.prepare(it) } }
        }
    }

    private fun attach(working: String, getImage: suspend () -> CoverImage?) {
        val state = _uiState.value
        val track = state.track ?: return
        if (state.working != null) return
        val tracks = if (state.isCoverForAlbum) state.albumTracks.ifEmpty { listOf(track) } else listOf(track)
        _uiState.update { it.copy(working = working, message = null) }
        viewModelScope.launch {
            val image = getImage()
            if (image == null) {
                finish(listOf(strings.get(R.string.cover_failed)), "")
                return@launch
            }
            val result = tagRepository.save(tracks, emptyMap(), image) { done ->
                _uiState.update { it.copy(isSavingAlbum = tracks.size > 1, working = strings.get(R.string.cover_saving, done + 1, tracks.size)) }
            }
            finish(result.errors, strings.plural(R.plurals.cover_saved, result.saved))
        }
    }

    private suspend fun finish(errors: List<String>, success: String) {
        load()
        _uiState.update {
            it.copy(working = null, isSavingAlbum = false, isError = errors.isNotEmpty(), message = if (errors.isEmpty()) success else errors.joinToString("\n"))
        }
    }

    fun openSearch() {
        val fields = _uiState.value.fields
        val artist = fields[SongField.ALBUM_ARTIST].orEmpty().ifBlank { fields[SongField.ARTIST].orEmpty() }
        search(artist, fields[SongField.ALBUM].orEmpty())
    }

    fun search(artist: String, album: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(search = CoverSearch(artist, album)) }
        searchJob = viewModelScope.launch {
            val results = coverSource.search(artist, album)
            _uiState.update { it.copy(search = it.search?.copy(results = results.orEmpty(), hasFailed = results == null)) }
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        _uiState.update { it.copy(search = null) }
    }

    fun rename() {
        _uiState.value.track?.let { organizer.openRename(listOf(it)) }
    }
}
