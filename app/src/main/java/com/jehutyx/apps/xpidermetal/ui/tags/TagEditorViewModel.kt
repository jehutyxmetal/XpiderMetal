package com.jehutyx.apps.xpidermetal.ui.tags

import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.core.util.SongClue
import com.jehutyx.apps.xpidermetal.core.util.TagCase
import com.jehutyx.apps.xpidermetal.core.util.TagSuggestions
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.tags.SongInfoSource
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
    val hasFailed: Boolean = false,
    /** For the other images of the song, of which several can be chosen. Otherwise one of them for the cover. */
    val isForPictures: Boolean = false,
    /** They stay when something else is looked for. */
    val selected: List<CoverResult> = emptyList()
)

/** The rest of the tags of a song, from its artist and its title. */
data class SongLookup(
    val artist: String,
    val title: String,
    /** Null until it is looked for. */
    val results: List<SongMatch>? = null,
    val isWorking: Boolean = false,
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
    val lookup: SongLookup? = null,
    /** While the internet is asked for the tags that are blank. */
    val isCompleting: Boolean = false,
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
    private val infoSource: SongInfoSource,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings,
    safFolderManager: SafFolderManager
) : ViewModel() {
    private val trackId: Long = savedStateHandle["trackId"] ?: 0L
    private var searchJob: Job? = null
    private var lookupJob: Job? = null
    private var library = TagSuggestions(emptyList())

    private val _uiState = MutableStateFlow(TagEditorUiState())
    val uiState: StateFlow<TagEditorUiState> = _uiState.asStateFlow()

    /** Nothing can be saved in a folder that the user has not authorized. */
    val needsPermission: StateFlow<Boolean> = combine(_uiState, libraryRepository.safFolders) { state, granted ->
        state.track != null && !safFolderManager.hasWriteAccessForFolder(state.track.folderPath, granted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val suggests: StateFlow<Boolean> = settingsRepository.tagSuggestions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            // The simple mode of the app has no way to leave the advanced one
            combine(settingsRepository.tagEditorAdvanced, settingsRepository.appMode) { isAdvanced, mode -> isAdvanced && mode.isAdvanced }
                .collect { isAdvanced -> _uiState.update { it.copy(isAdvanced = isAdvanced) } }
        }
    }

    fun setSuggests(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setTagSuggestions(isOn) }
    }

    /** What the library has that goes on like what is written. */
    fun suggestionsFor(field: SongField, fields: Map<SongField, String>): List<String> = library.of(field, fields)

    /** An album also brings what its other songs have in common. */
    fun accept(field: SongField, value: String) {
        setField(field, value)
        if (field == SongField.ALBUM) _uiState.update { it.copy(fields = it.fields + library.ofAlbum(value, it.fields)) }
    }

    /** Of the names that are shown. Numbers and comments stay as they are. */
    fun changeCase(case: TagCase) = _uiState.update { state ->
        val shown = state.fields.filter { (field, _) ->
            !field.isNumber && field != SongField.COMMENT && (state.isAdvanced || !field.isAdvanced)
        }
        state.copy(fields = state.fields + shown.mapValues { (_, value) -> case.apply(value) }, message = null)
    }

    /** Asks the internet for the tags that are blank. They are not saved until the user has seen them. */
    fun complete() {
        val state = _uiState.value
        val track = state.track ?: return
        if (state.isCompleting || state.working != null) return
        val missing = MissingInfo.of(state.fields, hasCover = true)
        if (missing.isEmpty()) return _uiState.update { it.copy(isError = false, message = strings.get(R.string.tags_complete_nothing)) }
        _uiState.update { it.copy(isCompleting = true, message = null) }
        viewModelScope.launch {
            val clue = SongClue.of(state.fields, track.fileName, track.folderPath, track.durationMs)
            val answer = infoSource.find(clue)
            val found = answer.match?.fill(missing, clue).orEmpty()
            _uiState.update { now ->
                // Not over what was written meanwhile
                val blank = MissingInfo.of(now.fields, hasCover = true).mapNotNull { it.field }
                val match = answer.match
                now.copy(
                    isCompleting = false,
                    fields = now.fields + found.filterKeys { it in blank },
                    isError = found.isEmpty(),
                    message = when {
                        found.isEmpty() -> strings.get(if (answer.hasFailed) R.string.cover_search_failed else R.string.tags_complete_none)
                        else -> strings.get(R.string.tags_complete_done, "${match?.title} · ${match?.artist}")
                    }
                )
            }
        }
    }

    fun openLookup() {
        val fields = _uiState.value.fields
        val artist = MissingInfo.valueOf(fields, SongField.ARTIST).orEmpty()
        val title = MissingInfo.valueOf(fields, SongField.TITLE).orEmpty()
        _uiState.update { it.copy(lookup = SongLookup(artist, title)) }
        lookUp(artist, title)
    }

    /** Both are needed: with only one of them it could be any song. */
    fun lookUp(artist: String, title: String) {
        if (artist.isBlank() || title.isBlank()) return
        lookupJob?.cancel()
        _uiState.update { it.copy(lookup = SongLookup(artist.trim(), title.trim(), isWorking = true)) }
        lookupJob = viewModelScope.launch {
            val durationSec = ((_uiState.value.track?.durationMs ?: 0L) / 1000).toInt()
            val results = infoSource.search(artist, title, durationSec)
            _uiState.update {
                it.copy(lookup = it.lookup?.copy(results = results.orEmpty(), isWorking = false, hasFailed = results == null))
            }
        }
    }

    /** Fills in the rest with what that song has. The artist and the title stay as the user wrote them. */
    fun useMatch(match: SongMatch) {
        val lookup = _uiState.value.lookup ?: return
        lookupJob?.cancel()
        _uiState.update { it.copy(lookup = lookup.copy(isWorking = true)) }
        lookupJob = viewModelScope.launch {
            val found = infoSource.details(match).allFields() +
                mapOf(SongField.ARTIST to lookup.artist, SongField.TITLE to lookup.title)
            _uiState.update { state ->
                state.copy(
                    lookup = null,
                    // Nothing changes without being seen
                    fields = state.fields + found.filter { (field, value) ->
                        (state.isAdvanced || !field.isAdvanced) && !SongMatch.isLessExact(field, value, state.fields[field])
                    },
                    isError = false,
                    message = strings.get(R.string.tags_complete_done, "${match.title} · ${match.artist}")
                )
            }
        }
    }

    fun closeLookup() {
        lookupJob?.cancel()
        _uiState.update { it.copy(lookup = null) }
    }

    /** Keeps what was written and not saved yet. */
    private suspend fun load() {
        val local = libraryRepository.getLocalTracksOnce()
        val track = local.find { it.id == trackId }
        val tags = track?.let { tagRepository.load(it) }
        val pictures = track?.let { tagRepository.pictures(it) }.orEmpty()
        library = TagSuggestions(local)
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

    /** It is kept for the next songs. */
    fun setAdvanced(isAdvanced: Boolean) {
        viewModelScope.launch { settingsRepository.setTagEditorAdvanced(isAdvanced) }
    }

    fun addPictures(uris: List<Uri>) = editPictures { track ->
        val images = uris.map { tagRepository.readImage(it) }
        val result = tagRepository.addPictures(track, images.filterNotNull())
        if (null in images) result.copy(errors = result.errors + strings.get(R.string.cover_failed)) else result
    }

    fun removePicture(picture: SongPicture) = editPictures { tagRepository.removePicture(it, picture) }

    fun useAsCover(picture: SongPicture) = editPictures { tagRepository.setFrontCover(listOf(it), picture) {} }

    private fun editPictures(working: String = strings.get(R.string.tags_images_saving), edit: suspend (Track) -> TagSaveResult) {
        val state = _uiState.value
        val track = state.track ?: return
        if (state.working != null) return
        _uiState.update { it.copy(working = working, message = null) }
        viewModelScope.launch { finish(edit(track).errors, strings.get(R.string.tags_images_saved)) }
    }

    fun useLocalImage(uri: Uri) = attach(strings.get(R.string.cover_reading)) { tagRepository.readImage(uri) }

    /** Downloads it and puts it in the files, all at once. */
    fun useWebImage(result: CoverResult) {
        closeSearch()
        attach(strings.get(R.string.cover_downloading)) { download(result) }
    }

    private suspend fun download(result: CoverResult): CoverImage? {
        // The big one doesn't always exist
        val bytes = coverSource.download(result.imageUrl) ?: coverSource.download(result.thumbnailUrl)
        return bytes?.let { withContext(Dispatchers.Default) { CoverImages.prepare(it) } }
    }

    /** Those that were chosen, next to the images that the song has. */
    fun addWebPictures() {
        val chosen = _uiState.value.search?.selected.orEmpty()
        closeSearch()
        if (chosen.isEmpty()) return
        editPictures(strings.get(R.string.tags_images_downloading)) { track ->
            val images = chosen.map { download(it) }
            val result = tagRepository.addPictures(track, images.filterNotNull())
            if (null in images) result.copy(errors = result.errors + strings.get(R.string.cover_failed)) else result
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

    /** @param isForPictures for the other images, and not for the cover */
    fun openSearch(isForPictures: Boolean = false) {
        val fields = _uiState.value.fields
        val artist = fields[SongField.ALBUM_ARTIST].orEmpty().ifBlank { fields[SongField.ARTIST].orEmpty() }
        val album = fields[SongField.ALBUM].orEmpty()
        _uiState.update { it.copy(search = CoverSearch(artist, album, isForPictures = isForPictures)) }
        search(artist, album)
    }

    fun search(artist: String, album: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(search = it.search?.copy(artist = artist, album = album, results = null, hasFailed = false)) }
        searchJob = viewModelScope.launch {
            val results = coverSource.search(artist, album)
            _uiState.update { it.copy(search = it.search?.copy(results = results.orEmpty(), hasFailed = results == null)) }
        }
    }

    /** No more than [MAX_PICTURES]: each of them makes the file bigger. */
    fun toggleResult(result: CoverResult) = _uiState.update { state ->
        val search = state.search ?: return@update state
        val selected = when {
            result in search.selected -> search.selected - result
            search.selected.size < MAX_PICTURES -> search.selected + result
            else -> return@update state
        }
        state.copy(search = search.copy(selected = selected))
    }

    fun closeSearch() {
        searchJob?.cancel()
        _uiState.update { it.copy(search = null) }
    }

    fun rename() {
        _uiState.value.track?.let { organizer.openRename(listOf(it)) }
    }

    companion object {
        /** Images that are added at once. */
        const val MAX_PICTURES = 5
    }
}
