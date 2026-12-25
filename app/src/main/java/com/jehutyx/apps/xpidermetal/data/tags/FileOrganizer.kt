package com.jehutyx.apps.xpidermetal.data.tags

import android.content.Context
import android.net.Uri
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.FileMove
import com.jehutyx.apps.xpidermetal.core.util.FileMovePlanner
import com.jehutyx.apps.xpidermetal.core.util.FileNamePattern
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.MediaFileIndex
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.scanner.SafTree
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

enum class OrganizeStep { PREPARING, REVIEW, RUNNING, DONE }

data class OrganizeState(
    /** Null when it is about folders instead of names. */
    val pattern: String?,
    /** With the tags of the files. */
    val tracks: List<Track>,
    /** By the id of the song. */
    val albumArtists: Map<Long, String> = emptyMap(),
    val step: OrganizeStep = OrganizeStep.PREPARING,
    val moves: List<FileMove> = emptyList(),
    /** Where the folders of the artists go: the first one covers the others. */
    val roots: List<String> = emptyList(),
    val root: String = "",
    /** A folder that has to be authorized to change what is in it. */
    val missingPermission: String? = null,
    val finished: Int = 0,
    /** By the id of the song. */
    val errors: Map<Long, String> = emptyMap(),
    /** It goes on without the dialog, among the tasks. */
    val isHidden: Boolean = false
) {
    val isRename: Boolean get() = pattern != null
    val pending: List<FileMove> get() = moves.filter { it.problem == null }
}

/**
 * Renames files, or puts them in `artist/year album` folders, after showing what is going to happen.
 * Outlives the screen. Each file is changed at once, so stopping in the middle leaves none halfway.
 */
@Singleton
class FileOrganizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val safFolderManager: SafFolderManager,
    private val audioFileWriter: AudioFileWriter,
    private val tagRepository: SongTagRepository,
    private val mediaIndex: MediaFileIndex,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var taskId = ""

    private val _state = MutableStateFlow<OrganizeState?>(null)

    /** Null while there is nothing to show. */
    val state: StateFlow<OrganizeState?> = _state.asStateFlow()

    fun openRename(tracks: List<Track>) = open(tracks) { local ->
        OrganizeState(pattern = settingsRepository.fileNamePattern.first(), tracks = local)
    }

    fun openRestructure(tracks: List<Track>) = open(tracks) { local -> OrganizeState(pattern = null, tracks = local) }

    private fun open(tracks: List<Track>, initial: suspend (List<Track>) -> OrganizeState) {
        if (_state.value?.step == OrganizeStep.RUNNING) return show()
        val local = tracks.filterNot { it.isRemote }
        if (local.isEmpty()) return
        job?.cancel()
        job = scope.launch {
            // On screen while the files are read
            val state = initial(local)
            _state.value = state
            val tagged = tagRepository.withFileTags(local)
            ensureActive()
            _state.value = state.copy(
                tracks = tagged.map { it.track },
                albumArtists = tagged.associate { it.track.id to it.albumArtist }
            )
            plan()
        }
    }

    fun setPattern(pattern: String) {
        if (_state.value?.step == OrganizeStep.RUNNING) return
        _state.update { it?.copy(pattern = pattern) }
        planAgain()
    }

    fun setRoot(root: String) {
        if (_state.value?.step == OrganizeStep.RUNNING) return
        _state.update { it?.copy(root = root) }
        planAgain()
    }

    /** Also after authorizing a folder. */
    fun planAgain() {
        val step = _state.value?.step ?: return
        if (step == OrganizeStep.RUNNING || step == OrganizeStep.DONE) return
        job?.cancel()
        job = scope.launch { plan() }
    }

    private suspend fun plan() {
        val current = _state.value ?: return
        val granted = safFolderManager.getSafFoldersOnce()
        val missing = current.tracks.firstOrNull { !safFolderManager.hasWriteAccessForFolder(it.folderPath, granted) }
        if (missing != null) {
            _state.update { it?.copy(step = OrganizeStep.REVIEW, missingPermission = missing.folderPath, moves = emptyList()) }
            return
        }
        val library = libraryRepository.getLocalTracksOnce()
        val unknown = setOf(R.string.unknown_artist, R.string.unknown_album, R.string.unknown_genre).mapTo(HashSet()) { strings.get(it) }
        if (current.pattern != null) {
            val moves = if (FileNamePattern.isValid(current.pattern)) {
                FileMovePlanner.rename(current.tracks, current.pattern, library, unknown)
            } else {
                emptyList()
            }
            show { it.copy(step = OrganizeStep.REVIEW, missingPermission = null, moves = moves) }
            return
        }
        // Only those from where all the songs can be reached: files can't go from one to another
        val roots = granted.filter { folder ->
            current.tracks.all { safFolderManager.hasWriteAccessForFolder(it.folderPath, listOf(folder)) }
        }.map { SafFolderManager.normalizePath(it.relativePathHint) }.distinct().sortedBy { it.length }
        val root = current.root.takeIf { it in roots } ?: roots.firstOrNull()
        if (root == null) {
            val shared = current.tracks.map { it.folderPath }.reduce { a, b -> a.commonPrefixWith(b).substringBeforeLast('/', "") }
            show { it.copy(step = OrganizeStep.REVIEW, missingPermission = shared.ifEmpty { "Music" }, moves = emptyList()) }
            return
        }
        val moves = FileMovePlanner.restructure(
            tracks = current.tracks,
            root = root,
            albumArtists = current.albumArtists,
            unknown = unknown,
            variousArtists = strings.get(R.string.organize_various_artists),
            library = library
        )
        show { it.copy(step = OrganizeStep.REVIEW, missingPermission = null, roots = roots, root = root, moves = moves) }
    }

    /** Unless something else was asked for meanwhile. */
    private suspend fun show(change: (OrganizeState) -> OrganizeState) {
        if (currentCoroutineContext().isActive) _state.update { it?.let(change) }
    }

    fun start() {
        val current = _state.value ?: return
        if (current.step != OrganizeStep.REVIEW || current.pending.isEmpty()) return
        _state.value = current.copy(step = OrganizeStep.RUNNING, finished = 0, isHidden = true)
        taskId = queue.start(
            kind = TaskKind.ORGANIZE,
            title = strings.get(if (current.isRename) R.string.rename_files else R.string.restructure_folders),
            open = ::show
        ) {
            current.pattern?.let { settingsRepository.setFileNamePattern(it) }
            libraryRepository.whileMovingFiles {
                run(current) { done -> show(strings.get(R.string.task_of, done, current.pending.size), done.toFloat() / current.pending.size) }
            }
            val end = _state.value
            val summary = strings.get(R.string.organize_done, end?.finished ?: 0, current.pending.size)
            if (!end?.errors.isNullOrEmpty()) throw TaskFailure(summary)
            summary
        }
    }

    fun hide() = _state.update { it?.copy(isHidden = true) }

    fun show() = _state.update { it?.copy(isHidden = false) }

    /** Between two songs. What was already done stays done. */
    fun stop() {
        if (_state.value?.step == OrganizeStep.RUNNING) queue.cancel(taskId)
    }

    fun close() {
        if (_state.value?.step == OrganizeStep.RUNNING) return
        job?.cancel()
        _state.value = null
    }

    private suspend fun run(plan: OrganizeState, onProgress: (Int) -> Unit) {
        val pending = plan.pending
        val paths = mediaIndex.paths(pending.map { it.track.id })
        val done = mutableListOf<FileMove>()
        val errors = mutableMapOf<Long, String>()
        try {
            // Not in the middle of a tag that is being written, neither here nor from another screen
            audioFileWriter.exclusively { isPending ->
                val trees = HashMap<SafFolder, SafTree>()
                val granted = safFolderManager.getSafFoldersOnce()
                for (move in pending) {
                    if (!currentCoroutineContext().isActive) break
                    try {
                        val folder = granted
                            .filter { SafFolderManager.normalizePath(it.relativePathHint) == plan.root || plan.isRename }
                            .first { safFolderManager.hasWriteAccessForFolder(move.track.folderPath, listOf(it)) }
                        val tree = trees.getOrPut(folder) { SafTree(context.contentResolver, folder) }
                        if (move.isFolderChange) moveSong(tree, move, isPending) else renameSong(tree, move, isPending)
                        done += move
                    } catch (e: Exception) {
                        errors[move.track.id] = e.localizedMessage ?: e.javaClass.simpleName
                    }
                    _state.update { it?.copy(finished = done.size + errors.size, errors = errors.toMap()) }
                    onProgress(done.size + errors.size)
                }
                if (!plan.isRename) {
                    for (folder in done.map { it.track.folderPath }.distinct()) {
                        // The songs are already in place: covers and empty folders are not worth an error
                        runCatching { tidyUp(trees.values.first(), folder, plan, done) }
                    }
                }
            }
        } finally {
            withContext(NonCancellable) {
                runCatching {
                    mediaIndex.filesMoved(
                        done.mapNotNull { move ->
                            val old = paths[move.track.id] ?: return@mapNotNull null
                            val volume = old.removeSuffix("${move.track.folderPath}/${move.track.fileName}".removePrefix("/"))
                            MediaFileIndex.MovedFile(
                                move.track.id, old, volume + "${move.folderPath}/${move.fileName}".removePrefix("/")
                            )
                        }
                    )
                    libraryRepository.scanLibrary()
                }
                _state.update { it?.copy(step = OrganizeStep.DONE, finished = done.size) }
            }
        }
    }

    private fun renameSong(tree: SafTree, move: FileMove, isPending: (Uri) -> Boolean) {
        val folderId = tree.findFolder(move.track.folderPath) ?: notFound(move)
        val file = tree.findFile(folderId, move.track.fileName) ?: notFound(move)
        checkNotPending(isPending(tree.uriOf(file.id)))
        checkFree(tree, folderId, move.fileName, except = file.id)
        val lyrics = lyricsOf(tree, folderId, move)
        renameTo(tree, file, move.fileName)
        lyrics?.let { (entry, name) ->
            if (tree.findFile(folderId, name).let { it == null || it.id == entry.id }) renameTo(tree, entry, name)
        }
    }

    private fun renameTo(tree: SafTree, file: SafTree.Entry, name: String) {
        if (file.name == name) return
        // Storage ignores case, so it would find its own old name taken and add a number
        val id = if (file.name.equals(name, ignoreCase = true)) tree.rename(file.id, "$name.tmp") else file.id
        tree.rename(id, name)
    }

    private fun moveSong(tree: SafTree, move: FileMove, isPending: (Uri) -> Boolean) {
        val fromId = tree.findFolder(move.track.folderPath) ?: notFound(move)
        val file = tree.findFile(fromId, move.track.fileName) ?: notFound(move)
        checkNotPending(isPending(tree.uriOf(file.id)))
        val toId = tree.findOrCreateFolder(move.folderPath)
        // The same one written differently, such as "ACDC" and "AcDc"
        if (toId == fromId) return
        checkFree(tree, toId, move.fileName, except = null)
        val lyrics = lyricsOf(tree, fromId, move)
        tree.move(file.id, fromId, toId)
        lyrics?.let { (entry, name) -> if (tree.findFile(toId, name) == null) tree.move(entry.id, fromId, toId) }
    }

    /** The .lrc of the song, with the name that it has to have. */
    private fun lyricsOf(tree: SafTree, folderId: String, move: FileMove): Pair<SafTree.Entry, String>? =
        tree.findFile(folderId, move.track.fileName.substringBeforeLast('.') + ".lrc")
            ?.let { it to move.fileName.substringBeforeLast('.') + ".lrc" }

    /** The covers and other files of an album that was moved whole go along with it. */
    private fun tidyUp(tree: SafTree, folder: String, plan: OrganizeState, done: List<FileMove>) {
        val fromId = tree.findFolder(folder) ?: return
        val destination = done.filter { it.track.folderPath == folder }.map { it.folderPath }.distinct().singleOrNull()
        val stayed = plan.moves.any { it.track.folderPath == folder && it !in done }
        val rest = tree.list(fromId)
        if (destination != null && !stayed && rest.none { it.isDirectory || isAudio(it.name) }) {
            val toId = tree.findFolder(destination) ?: return
            if (toId == fromId) return
            rest.filter { tree.findFile(toId, it.name) == null }.forEach { tree.move(it.id, fromId, toId) }
        }
        tree.removeEmptyFolders(folder)
    }

    /** One that stays, for example because the library doesn't show it. */
    private fun isAudio(name: String) = JellyfinMedia.formatOf(name.substringAfterLast('.', "")).isKnown

    private fun checkFree(tree: SafTree, folderId: String, name: String, except: String?) {
        val existing = tree.findFile(folderId, name)
        if (existing != null && existing.id != except) throw AudioEditException(strings.get(R.string.organize_name_taken))
    }

    private fun checkNotPending(isPending: Boolean) {
        if (isPending) throw AudioEditException(strings.get(R.string.write_failure_restore_pending))
    }

    private fun notFound(move: FileMove): Nothing =
        throw AudioEditException(strings.get(R.string.save_error_audio_not_found, move.track.fileName))
}
