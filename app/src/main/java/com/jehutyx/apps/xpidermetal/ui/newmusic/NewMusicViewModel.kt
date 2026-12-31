package com.jehutyx.apps.xpidermetal.ui.newmusic

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.FileMovePlanner
import com.jehutyx.apps.xpidermetal.core.util.FileNamePattern
import com.jehutyx.apps.xpidermetal.core.util.FileNameTags
import com.jehutyx.apps.xpidermetal.core.util.FolderPattern
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.core.util.MoveLayout
import com.jehutyx.apps.xpidermetal.core.util.MovePlan
import com.jehutyx.apps.xpidermetal.core.util.MoveProblem
import com.jehutyx.apps.xpidermetal.core.util.NameToken
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewFileKind
import com.jehutyx.apps.xpidermetal.core.util.NewFolder
import com.jehutyx.apps.xpidermetal.core.util.NewMusic
import com.jehutyx.apps.xpidermetal.core.util.NewMusicNaming
import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.core.util.TakenChoice
import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import com.jehutyx.apps.xpidermetal.data.newmusic.ChangeResult
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicContent
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicFiles
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicMove
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicOrganizer
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicTags
import com.jehutyx.apps.xpidermetal.data.newmusic.NewSongInfo
import com.jehutyx.apps.xpidermetal.data.newmusic.TrashItem
import com.jehutyx.apps.xpidermetal.data.newmusic.Unpacking
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.CoverResult
import com.jehutyx.apps.xpidermetal.data.tags.CoverSource
import com.jehutyx.apps.xpidermetal.data.tags.InfoSearch
import com.jehutyx.apps.xpidermetal.data.tags.MissingInfoRepository
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongInfoSource
import com.jehutyx.apps.xpidermetal.data.tags.SongTagRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class NewMusicWork { CHANGING, WRITING, SEARCHING }

/** A new name for a file. [problem] says why it stays as it is. */
data class NameChange(val file: NewFile, val name: String, val problem: MoveProblem? = null)

/** What is going to be moved, for the user to look at it before. */
data class MoveReview(
    val destination: FolderPlace,
    val layout: MoveLayout,
    /** Null while it is being thought. */
    val plan: MovePlan? = null,
    val taken: Set<String> = emptySet(),
    val choices: Map<String, TakenChoice> = emptyMap(),
    val error: String? = null
) {
    fun choiceOf(id: String): TakenChoice = choices[id] ?: TakenChoice.SKIP

    val count: Int get() = plan?.moves.orEmpty().count { it.file.id !in taken || choiceOf(it.file.id) != TakenChoice.SKIP }
}

data class NewMusicUiState(
    val place: FolderPlace? = null,
    /** Until it is known whether there is one, and what it has. */
    val isLoading: Boolean = true,
    /** Whether the folder is being read, also when what it had is still shown. */
    val isReading: Boolean = false,
    val error: String? = null,
    val content: NewMusicContent = NewMusicContent(),
    /** By the id of the file, as they are read. */
    val infos: Map<String, NewSongInfo> = emptyMap(),
    /** The folder that is shown, inside of the place. */
    val folder: String = "",
    val selected: Set<String> = emptySet(),
    val work: NewMusicWork? = null,
    val done: Int = 0,
    val total: Int = 0,
    val message: String? = null,
    val found: Map<String, InfoSearch> = emptyMap(),
    val trash: List<TrashItem>? = null,
    val review: MoveReview? = null
) {
    val folders: List<NewFolder> get() = content.folders.filter { it.parent == folder }

    /** Only the songs. The rest goes with its folder, and the archives have their own list. */
    val files: List<NewFile> get() = content.songs.filter { it.folder == folder }

    /** Those of the folder that is shown and the ones inside. */
    val archives: List<NewFile> get() = content.files.filter { it.kind == NewFileKind.ARCHIVE && NewMusic.isIn(it.folder, folder) }

    val chosenArchives: List<NewFile> get() = content.files.filter { it.kind == NewFileKind.ARCHIVE && it.id in selected }

    val chosenSongs: List<NewFile> get() = content.songs.filter { it.id in selected }

    private val songKeys by lazy { content.songs.mapTo(HashSet()) { it.parentId to it.baseName.lowercase() } }

    fun isWithSong(file: NewFile) = file.kind == NewFileKind.LYRICS && (file.parentId to file.baseName.lowercase()) in songKeys

    /** The images next to these songs, or in a folder inside of theirs, such as the one of the scans. The ones that look like a front go first. */
    fun imagesOf(songs: List<NewFile>): List<NewFile> {
        val folders = songs.mapTo(HashSet()) { it.folder }
        return content.files.filter { file ->
            // Next to the folders of the artists there can be the images of anything
            file.kind == NewFileKind.IMAGE && folders.any { if (it.isEmpty()) file.folder.isEmpty() else NewMusic.isIn(file.folder, it) }
        }.sortedByDescending { file -> FRONT_NAMES.any { it in file.baseName.lowercase() } }
    }

    /** What the songs of a folder have in common, for its name. Null until all of them are read. */
    fun commonIn(folder: NewFolder): Map<NameToken, String>? {
        val songs = content.songs.filter { NewMusic.isIn(it.folder, folder.path) }
        val read = songs.map { it to (infos[it.id] ?: return null) }
        return FolderPattern.common(read.map { (song, info) -> info.asTrack(song) }, read.map { it.second.text(SongField.ALBUM_ARTIST) })
    }

    fun hasLyrics(song: NewFile) = content.files.any { it.isLyricsOf(song) }

    fun inside(folder: NewFolder): List<NewFile> = content.files.filter { NewMusic.isIn(it.folder, folder.path) && !isWithSong(it) }

    private companion object {
        val FRONT_NAMES = listOf("cover", "folder", "front", "portada")
    }
}

@HiltViewModel
class NewMusicViewModel @Inject constructor(
    val player: NewMusicPlayer,
    private val organizer: NewMusicOrganizer,
    private val tags: NewMusicTags,
    private val missingInfo: MissingInfoRepository,
    private val coverSource: CoverSource,
    private val infoSource: SongInfoSource,
    private val tagRepository: SongTagRepository,
    private val settingsRepository: AppSettingsRepository,
    libraryRepository: LibraryRepository,
    private val strings: AppStrings
) : ViewModel() {
    private val _state = MutableStateFlow(NewMusicUiState())
    val state: StateFlow<NewMusicUiState> = _state.asStateFlow()
    val move: StateFlow<NewMusicMove?> = organizer.move
    val unpacking: StateFlow<Unpacking?> = organizer.unpacking

    /** Changes when the user authorizes another one. */
    val authorized: StateFlow<Int> = libraryRepository.safFolders.map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val hasFullAccess: StateFlow<Boolean> = libraryRepository.hasFullFileAccess

    /** What the user chose the last time to rename and to read the names. Null until it is read. */
    val naming: StateFlow<NewMusicNaming?> = settingsRepository.newMusicNaming.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** It is kept when it is chosen, also if nothing is renamed after all. */
    fun saveNaming(change: (NewMusicNaming) -> NewMusicNaming) {
        viewModelScope.launch { settingsRepository.updateNewMusicNaming(change) }
    }

    /** Where the list of each folder was, by its path: the first one that was seen, and how much of it was hidden. */
    private val places = HashMap<String, Pair<Int, Int>>()

    fun placeIn(folder: String): Pair<Int, Int> = places[folder] ?: (0 to 0)

    fun keepPlace(folder: String, index: Int, offset: Int) {
        places[folder] = index to offset
    }


    private var opened: NewMusicOrganizer.Opened? = null
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var reviewJob: Job? = null
    private val covers = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val coverReads = Semaphore(3)

    init {
        viewModelScope.launch {
            settingsRepository.newMusicPlace.collect { place ->
                // What was left playing goes on when its folder is opened again
                if (player.place != place) player.stop()
                places.clear()
                covers.evictAll()
                _state.value = NewMusicUiState(place = place, isLoading = place != null)
                if (place != null) reload()
            }
        }
        viewModelScope.launch {
            var wasRunning = false
            combine(organizer.move, organizer.unpacking) { move, unpacking -> move?.isRunning == true || unpacking?.isRunning == true }.distinctUntilChanged().collect { isRunning ->
                if (wasRunning && !isRunning) reload()
                wasRunning = isRunning
            }
        }
    }

    /** For files that something else changed. */
    fun readAgain() {
        player.stop()
        covers.evictAll()
        _state.update { it.copy(infos = emptyMap()) }
        reload()
    }

    /** Reads the folder again. What was known of the songs that are still there stays. */
    fun reload() {
        val place = _state.value.place ?: return
        loadJob?.cancel()
        _state.update { it.copy(isReading = true) }
        loadJob = viewModelScope.launch {
            try {
                val current = organizer.open(place).also { opened = it }
                val content = organizer.read(current)
                val ids = content.files.mapTo(HashSet()) { it.id }
                _state.update { state ->
                    state.copy(
                        isLoading = false, isReading = false, error = null, content = content,
                        infos = state.infos.filterKeys { it in ids },
                        selected = state.selected.filterTo(HashSet()) { it in ids },
                        found = state.found.filterKeys { it in ids },
                        // It may have been renamed, or be empty and gone
                        folder = generateSequence(state.folder) { it.substringBeforeLast('/', "") }.first { path -> path.isEmpty() || content.folders.any { it.path == path } }
                    )
                }
                val read = HashMap<String, NewSongInfo>()
                val left = content.songs.filter { it.id !in _state.value.infos }
                left.forEachIndexed { index, song ->
                    read[song.id] = tags.read(current.tree, song)
                    // A few at a time: each one draws the list again
                    if (read.size >= 8 || index == left.lastIndex) {
                        val some = read.toMap()
                        read.clear()
                        _state.update { it.copy(infos = it.infos + some) }
                    }
                }
            } catch (e: java.io.IOException) {
                _state.update { it.copy(isLoading = false, isReading = false, error = organizer.describe(e), content = NewMusicContent()) }
            } catch (e: SecurityException) {
                _state.update { it.copy(isLoading = false, isReading = false, error = organizer.describe(e), content = NewMusicContent()) }
            } catch (e: IllegalArgumentException) {
                _state.update { it.copy(isLoading = false, isReading = false, error = organizer.describe(e), content = NewMusicContent()) }
            }
        }
    }

    /** Null while there is none. */
    suspend fun coverOf(file: NewFile): Bitmap? {
        covers.get(file.id)?.let { return it }
        val tree = opened?.tree ?: return null
        return coverReads.withPermit { tags.cover(tree, file, COVER_SIDE) }?.also { covers.put(file.id, it) }
    }

    /** One of the images of the folder, ready to go in the songs. Null if it can't be read. */
    suspend fun imageOf(file: NewFile): CoverImage? {
        val tree = opened?.tree ?: return null
        return attempt { tags.image(tree, file) }
    }

    // The folder

    suspend fun places(): List<FolderPlace> = organizer.places()

    /** Null if it can't be read. */
    suspend fun foldersIn(place: FolderPlace): List<FolderPlace>? = attempt { organizer.foldersIn(place) }

    suspend fun createFolder(place: FolderPlace, name: String): FolderPlace? = attempt { organizer.createFolder(place, UploadPaths.cleanName(name.trim())) }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun songsOfLibrary(place: FolderPlace): Int = organizer.songsOfLibrary(place)

    fun setPlace(place: FolderPlace?) {
        viewModelScope.launch { settingsRepository.setNewMusicPlace(place) }
    }

    /** What was chosen in a folder is not chosen anymore in another one, where it could not be seen. */
    fun openFolder(path: String) {
        // One that is entered begins at its top. One that is gone back to stays where it was
        if (!NewMusic.isIn(_state.value.folder, path)) places.remove(path)
        _state.update { it.copy(folder = path, selected = emptySet()) }
    }

    fun goUp() = openFolder(_state.value.folder.substringBeforeLast('/', ""))

    // What is chosen

    fun toggle(file: NewFile) = _state.update { it.copy(selected = if (file.id in it.selected) it.selected - file.id else it.selected + file.id) }

    fun toggle(folder: NewFolder) = _state.update { state ->
        val ids = state.inside(folder).mapTo(HashSet()) { it.id }
        state.copy(selected = if (state.selected.containsAll(ids)) state.selected - ids else state.selected + ids)
    }

    /** All that is in the folder that is shown. */
    fun toggleAll() = _state.update { state ->
        // Here only the songs are seen, and a folder inside goes whole
        val ids = state.content.files.filter { file ->
            NewMusic.isIn(file.folder, state.folder) && !state.isWithSong(file) && (file.folder != state.folder || file.kind == NewFileKind.SONG)
        }.mapTo(HashSet()) { it.id }
        state.copy(selected = if (state.selected.containsAll(ids)) state.selected - ids else state.selected + ids)
    }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    // Listening

    fun play(file: NewFile) {
        if (player.state.value?.id == file.id) return player.toggle()
        val current = opened ?: return
        val place = _state.value.place ?: return
        val infos = _state.value.infos
        val songs = _state.value.files.filter { it.kind == NewFileKind.SONG }
        val items = songs.map { song ->
            fun tag(field: SongField) = infos[song.id]?.text(field)?.ifBlank { null }
            NewMusicItem(song.id, organizer.uriOf(current, song), tag(SongField.TITLE) ?: song.name, tag(SongField.ARTIST))
        }
        player.play(place, items, songs.indexOfFirst { it.id == file.id }.coerceAtLeast(0))
    }

    // Archives

    fun unpack(archives: List<NewFile>) {
        val place = _state.value.place ?: return
        player.stop()
        organizer.forgetMove()
        _state.update { it.copy(selected = emptySet(), message = null) }
        organizer.startUnpacking(place, archives)
    }

    fun stopUnpacking() = organizer.stopUnpacking()

    fun forgetUnpacking() = organizer.forgetUnpacking()

    /** Null leaves them where they are. */
    fun finishUnpacking(toTrash: Boolean?) {
        val archives = unpacking.value?.unpacked.orEmpty()
        organizer.forgetUnpacking()
        when (toTrash) {
            true -> change(archives, R.plurals.new_music_trashed) { trashArchive(it) }
            false -> change(archives, R.plurals.new_music_emptied) { deleteArchive(it) }
            null -> Unit
        }
    }

    // Names and trash

    private fun <T> change(items: List<T>, summary: Int, action: NewMusicFiles.(T) -> Unit) {
        val place = _state.value.place ?: return
        if (_state.value.work != null || items.isEmpty()) return
        // It would go on reading a file that is no longer there
        player.stop()
        organizer.forgetMove()
        _state.update { it.copy(work = NewMusicWork.CHANGING, done = 0, total = 0, message = null) }
        viewModelScope.launch { finish(organizer.change(place, items, action), summary) }
    }

    private fun finish(result: ChangeResult, summary: Int) {
        val done = strings.plural(summary, result.done).takeIf { result.done > 0 }
        _state.update { it.copy(work = null, message = (listOfNotNull(done) + result.errors).joinToString("\n")) }
        reload()
    }

    /** [name] without the extension. */
    fun rename(file: NewFile, name: String) {
        val extension = file.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        change(listOf(file), R.plurals.new_music_renamed) { rename(it, UploadPaths.cleanName(name.trim()) + extension) }
    }

    /** [pattern] can also be a name as it is. */
    fun rename(folder: NewFolder, pattern: String, values: Map<NameToken, String>) {
        val folders = FolderPattern.folders(pattern, values)
        if (folders.isEmpty()) return
        change(listOf(folder), R.plurals.new_music_renamed) { relocate(it, FolderPattern.target(it.parent, folders)) }
    }

    /** What [pattern] gives for the chosen songs. */
    fun namesFor(pattern: String): List<NameChange> {
        val state = _state.value
        val songs = state.content.songs.withIndex().toList()
        if (!FileNamePattern.isValid(pattern)) return emptyList()
        val byId = songs.associate { (index, song) -> index + 1L to song }
        val tracks = songs.mapNotNull { (index, song) -> state.infos[song.id]?.asTrack(song)?.copy(id = index + 1L) }
        val chosen = tracks.filter { byId.getValue(it.id).id in state.selected }
        return FileMovePlanner.rename(chosen, pattern, tracks).map { NameChange(byId.getValue(it.track.id), it.fileName, it.problem) }
    }

    /** What [pattern] gives for the first of the chosen songs. Null while it is not read. */
    fun exampleOf(pattern: String): String? {
        val state = _state.value
        val song = state.chosenSongs.firstOrNull { it.id in state.infos } ?: return null
        return FileNamePattern.fileName(pattern, state.infos.getValue(song.id).asTrack(song))
    }

    fun renameAll(pattern: String, names: List<NameChange>) {
        saveNaming { it.copy(filePattern = pattern) }
        change(names.filter { it.problem == null }, R.plurals.new_music_renamed) { rename(it.file, it.name) }
    }

    fun trash(folder: NewFolder) = change(listOf(folder), R.plurals.new_music_trashed) { trash(it) }

    /** Without going through the trash. */
    fun delete(folder: NewFolder) = change(listOf(folder), R.plurals.new_music_emptied) { delete(it) }

    fun trash(file: NewFile) = change(listOf(file), R.plurals.new_music_trashed) { throwAway(it) }

    /** An archive goes with all of its parts. */
    private fun NewMusicFiles.throwAway(file: NewFile) = if (file.kind == NewFileKind.ARCHIVE) trashArchive(file) else trash(file)

    fun trashSelected() {
        val (folders, files) = NewMusic.whole(_state.value.content.files, _state.value.content.folders, _state.value.selected)
        change(folders + files, R.plurals.new_music_trashed) { item -> if (item is NewFolder) trash(item) else throwAway(item as NewFile) }
    }

    fun openTrash() {
        val place = _state.value.place ?: return
        viewModelScope.launch {
            val items = attempt { organizer.trashed(place) }.orEmpty()
            _state.update { it.copy(trash = items) }
        }
    }

    fun closeTrash() = _state.update { it.copy(trash = null) }

    fun restore(items: List<TrashItem>) {
        closeTrash()
        change(items, R.plurals.new_music_restored) { restore(it) }
    }

    fun emptyTrash() {
        val count = _state.value.trash.orEmpty().size
        closeTrash()
        val place = _state.value.place ?: return
        if (_state.value.work != null) return
        _state.update { it.copy(work = NewMusicWork.CHANGING, message = null) }
        viewModelScope.launch {
            val result = organizer.change(place, listOf(Unit)) { emptyTrash() }
            finish(result.copy(done = if (result.errors.isEmpty()) count else 0), R.plurals.new_music_emptied)
        }
    }

    // Tags

    suspend fun readImage(uri: Uri): CoverImage? = tagRepository.readImage(uri)

    /** The same in all the chosen songs. */
    fun writeTags(fields: Map<SongField, String>, cover: CoverImage?) {
        if (fields.isEmpty() && cover == null) return
        write(_state.value.chosenSongs.associateWith { fields }) { cover }
    }

    /** What the names of the chosen songs say. With [replaces], also instead of what they already have. */
    fun tagsFromNames(pattern: String?, replaces: Boolean): Map<NewFile, Map<SongField, String>> {
        val state = _state.value
        return state.chosenSongs.associateWith { song ->
            val read = if (pattern == null) FileNameTags.guess(song.name) else FileNameTags.read(pattern, song.name)
            val known = state.infos[song.id]?.tags.orEmpty()
            read.filter { (field, value) -> if (replaces) known[field].orEmpty() != value else MissingInfo.valueOf(known, field) == null }
        }
    }

    fun writeEach(changes: Map<NewFile, Map<SongField, String>>) = write(changes.filterValues { it.isNotEmpty() }) { null }

    private fun write(changes: Map<NewFile, Map<SongField, String>>, coverOf: suspend (NewFile) -> CoverImage?) {
        val place = _state.value.place ?: return
        if (_state.value.work != null || changes.isEmpty()) return
        player.stop()
        _state.update { it.copy(work = NewMusicWork.WRITING, done = 0, total = changes.size, message = null) }
        viewModelScope.launch {
            val result = organizer.writeTags(place, changes, coverOf) { done -> _state.update { it.copy(done = done) } }
            val ids = changes.keys.mapTo(HashSet()) { it.id }
            ids.forEach(covers::remove)
            _state.update { state -> state.copy(infos = state.infos - ids, found = state.found - ids) }
            finish(result, R.plurals.missing_saved)
        }
    }

    /** Null if none of the sites answered. */
    suspend fun searchCovers(artist: String, album: String): List<CoverResult>? = coverSource.search(artist, album)

    suspend fun downloadCover(url: String, smallUrl: String?): CoverImage? = download(url, smallUrl)

    /** Null if none of the sites answered. */
    suspend fun searchSongs(artist: String, title: String, durationMs: Long): List<SongMatch>? = infoSource.search(artist, title, (durationMs / 1000).toInt())

    /** With all that the site knows of it. */
    suspend fun details(match: SongMatch): SongMatch = infoSource.details(match)

    // What the internet knows

    /** Of the chosen songs, those that lack something. */
    fun incomplete(): List<NewFile> = _state.value.let { state -> state.chosenSongs.filter { state.infos[it.id]?.missing?.isNotEmpty() == true } }

    fun search() {
        val songs = incomplete()
        if (songs.isEmpty() || _state.value.work != null) return
        _state.update { it.copy(work = NewMusicWork.SEARCHING, done = 0, total = songs.size, message = null, found = emptyMap()) }
        searchJob = viewModelScope.launch {
            songs.forEachIndexed { index, song ->
                val info = _state.value.infos[song.id]
                val result = if (info == null) InfoSearch(null) else missingInfo.search(info.asIncomplete(song))
                _state.update { it.copy(done = index + 1, found = it.found + (song.id to result)) }
            }
            _state.update { it.copy(work = null) }
        }
    }

    /** What was found until now stays. */
    fun stopSearch() {
        if (_state.value.work != NewMusicWork.SEARCHING) return
        searchJob?.cancel()
        _state.update { it.copy(work = null) }
    }

    fun forgetFound() {
        stopSearch()
        _state.update { it.copy(found = emptyMap()) }
    }

    fun writeFound(ids: Set<String>) {
        val state = _state.value
        val infos = state.content.songs.filter { it.id in ids }.mapNotNull { song -> state.found[song.id]?.info?.let { song to it } }.toMap()
        // The songs of an album share their cover, and usually go together
        var last: Pair<String, CoverImage?>? = null
        write(infos.mapValues { it.value.fields }) { song ->
            val info = infos.getValue(song)
            info.coverUrl?.let { url -> last?.takeIf { it.first == url }?.second ?: download(url, info.thumbnailUrl).also { last = url to it } }
        }
    }

    private suspend fun download(url: String, smallUrl: String?): CoverImage? {
        // The big one doesn't always exist
        val bytes = coverSource.download(url) ?: smallUrl?.let { coverSource.download(it) }
        return bytes?.let { withContext(Dispatchers.Default) { CoverImages.prepare(it) } }
    }

    // Moving

    /** Where it was moved the last time. */
    suspend fun lastDestination(): FolderPlace? = settingsRepository.newMusicDestination.first()

    fun reviewMove(destination: FolderPlace, layout: MoveLayout? = null) {
        val state = _state.value
        val place = state.place ?: return
        reviewJob?.cancel()
        reviewJob = viewModelScope.launch {
            val how = layout ?: settingsRepository.newMusicLayout.first()
            _state.update { it.copy(review = MoveReview(destination, how, choices = it.review?.choices.orEmpty())) }
            val songs = state.chosenSongs
            // Those that have not been read yet would look as if they had no tags
            if (how == MoveLayout.ARTIST_ALBUM) _state.first { now -> songs.all { it.id in now.infos } }
            val review = try {
                if (organizer.isInside(destination, place)) error(strings.get(R.string.new_music_same_place))
                val plan = withContext(Dispatchers.Default) { organizer.plan(songs, how, _state.value.infos) }
                val taken = organizer.taken(place, destination, plan.moves)
                _state.value.review?.copy(plan = plan, taken = taken)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _state.value.review?.copy(error = e.message)
            } catch (e: Exception) {
                _state.value.review?.copy(error = organizer.describe(e))
            }
            _state.update { it.copy(review = review) }
        }
    }

    fun choose(id: String, choice: TakenChoice) = _state.update { state -> state.copy(review = state.review?.let { it.copy(choices = it.choices + (id to choice)) }) }

    fun chooseAll(choice: TakenChoice) = _state.update { state -> state.copy(review = state.review?.let { review -> review.copy(choices = review.taken.associateWith { choice }) }) }

    fun closeReview() {
        reviewJob?.cancel()
        _state.update { it.copy(review = null) }
    }

    fun startMove() {
        val state = _state.value
        val review = state.review ?: return
        val plan = review.plan ?: return
        player.stop()
        organizer.startMove(state.place ?: return, review.destination, review.layout, plan.moves, review.choices)
        _state.update { it.copy(review = null, selected = emptySet(), message = null) }
    }

    fun stopMove() = organizer.stopMove()

    fun forgetMove() = organizer.forgetMove()

    private companion object {
        const val COVER_SIDE = 288
    }
}
