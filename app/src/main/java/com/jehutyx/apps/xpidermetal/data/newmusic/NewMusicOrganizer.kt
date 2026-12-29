package com.jehutyx.apps.xpidermetal.data.newmusic

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.FolderVisibility
import com.jehutyx.apps.xpidermetal.core.util.MoveLayout
import com.jehutyx.apps.xpidermetal.core.util.MovePlan
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewMusic
import com.jehutyx.apps.xpidermetal.core.util.SongMove
import com.jehutyx.apps.xpidermetal.core.util.TakenChoice
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.MediaFileIndex
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.scanner.SafTree
import com.jehutyx.apps.xpidermetal.data.tags.AudioEditException
import com.jehutyx.apps.xpidermetal.data.tags.AudioFileWriter
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import com.jehutyx.apps.xpidermetal.data.tasks.TaskStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** How the last move goes, or went. [error] has the first thing that went wrong. */
data class NewMusicMove(
    val total: Int, val moved: Int = 0, val done: Int = 0, val skipped: Int = 0, val failed: Int = 0, val error: String? = null, val isRunning: Boolean = true
)

enum class UnpackStep { WAITING, RUNNING, DONE, FAILED, STOPPED }

/** One of the archives, and how it goes. */
data class UnpackItem(val archive: NewFile, val step: UnpackStep = UnpackStep.WAITING, val error: String? = null)

/**
 * How the archives are unpacked. At the end, the [unpacked] ones wait for the user to say what to do with them.
 *
 * @property file the one that is being taken out now
 * @property error what stopped them all
 */
data class Unpacking(val items: List<UnpackItem>, val file: String = "", val error: String? = null, val isRunning: Boolean = true) {
    val total: Int get() = items.size
    val done: Int get() = items.count { it.step == UnpackStep.DONE || it.step == UnpackStep.FAILED }
    val unpacked: List<NewFile> get() = items.filter { it.step == UnpackStep.DONE }.map { it.archive }
    val errors: List<String> get() = items.mapNotNull { item -> item.error?.let { "${item.archive.name}: $it" } } + listOfNotNull(error)

    fun of(file: NewFile): UnpackItem? = items.find { it.archive.id == file.id }

    fun with(archive: NewFile, step: UnpackStep, error: String? = null): Unpacking =
        copy(items = items.map { if (it.archive.id == archive.id) it.copy(step = step, error = error) else it }, file = "")

    /** What was not reached stays as it was. */
    fun ended(): Unpacking = copy(
        items = items.map { if (it.step == UnpackStep.WAITING || it.step == UnpackStep.RUNNING) it.copy(step = UnpackStep.STOPPED) else it },
        file = "", isRunning = false
    )
}

data class ChangeResult(val done: Int, val errors: List<String> = emptyList())

/** All that is done to the new music. It ends what it began even if the screen is closed. */
@Singleton
class NewMusicOrganizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: AppSettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val safFolderManager: SafFolderManager,
    private val audioFileWriter: AudioFileWriter,
    private val mediaIndex: MediaFileIndex,
    private val tags: NewMusicTags,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _move = MutableStateFlow<NewMusicMove?>(null)

    /** Null if there was none, or the user already saw how it ended. */
    val move: StateFlow<NewMusicMove?> = _move.asStateFlow()

    private val _unpacking = MutableStateFlow<Unpacking?>(null)

    /** Null if there was none, or it is already finished with. */
    val unpacking: StateFlow<Unpacking?> = _unpacking.asStateFlow()

    private var moveTask = ""
    private var unpackTask = ""

    /** A tree and the folder in it. */
    class Opened(val tree: SafTree, val rootId: String)

    /** @throws FileNotFoundException if it isn't there, or can't be read any more */
    suspend fun open(place: FolderPlace): Opened = withContext(Dispatchers.IO) {
        val tree = SafTree(context.contentResolver, SafFolder(place.treeUri, place.name, place.treePath, addedAtMs = 0L))
        Opened(tree, tree.findFolder(place.path) ?: throw FileNotFoundException(place.path))
    }

    suspend fun read(opened: Opened): NewMusicContent = withContext(Dispatchers.IO) { NewMusicFiles(opened.tree, opened.rootId).read() }

    /** Where to begin to choose a folder. */
    suspend fun places(): List<FolderPlace> = safFolderManager.getSafFoldersOnce()
        .map { SafFolderManager.normalizePath(it.relativePathHint).let { path -> FolderPlace(it.treeUri, path, path) } }
        .distinctBy { it.isOnCard to it.path.lowercase() }.sortedWith(compareBy({ it.isOnCard }, { it.path.lowercase() }))

    suspend fun foldersIn(place: FolderPlace): List<FolderPlace> = withContext(Dispatchers.IO) {
        val opened = open(place)
        opened.tree.list(opened.rootId).filter { it.isDirectory && !it.name.startsWith('.') }
            .map { place.child(it.name) }.sortedWith(compareBy(NewMusicFiles.NATURAL) { it.name })
    }

    suspend fun createFolder(place: FolderPlace, name: String): FolderPlace = withContext(Dispatchers.IO) {
        val opened = open(place)
        opened.tree.findOrCreateFolder(opened.rootId, listOf(name))
        place.child(name)
    }

    /** How many songs of the library are in that folder, and would be hidden with it. */
    suspend fun songsOfLibrary(place: FolderPlace): Int =
        libraryRepository.getLibraryFilesOnce().count { FolderVisibility.isInside(it.folderPath, place.path) }

    /** Whether [inner] is [outer], or is inside of it. */
    suspend fun isInside(inner: FolderPlace, outer: FolderPlace): Boolean {
        val paths = listOf(inner, outer).map { place -> open(place).let { it.tree.fileOf(it.rootId)?.path } }
        val (a, b) = paths
        return if (a != null && b != null) FolderVisibility.isInside(a, b) else inner.treeUri == outer.treeUri && FolderVisibility.isInside(inner.path, outer.path)
    }

    /**
     * Changes files one by one. What could not be done to one doesn't stop the others. The answer comes as soon as the files
     * are changed: Android is told afterwards.
     */
    suspend fun <T> change(place: FolderPlace, items: List<T>, action: NewMusicFiles.(T) -> Unit): ChangeResult {
        val answer = CompletableDeferred<ChangeResult>()
        scope.launch {
            try {
                libraryRepository.whileMovingFiles {
                    val opened = open(place)
                    var changes: List<ChangedPath> = emptyList()
                    val songs = songIds(listOf(place))
                    val result = audioFileWriter.exclusively { isPending ->
                        val files = NewMusicFiles(opened.tree, opened.rootId, { tree, id -> checkFree(isPending(tree.uriOf(id))) })
                        var done = 0
                        val errors = mutableListOf<String>()
                        for (item in items) {
                            try {
                                files.action(item)
                                done++
                            } catch (e: Exception) {
                                errors += describe(e)
                            }
                        }
                        changes = files.changes.toList()
                        ChangeResult(done, errors.distinct())
                    }
                    answer.complete(result)
                    announce(changes, songs)
                }
            } catch (e: Exception) {
                // Also when the folder is not there
                answer.complete(ChangeResult(0, listOf(describe(e))))
            }
        }
        return answer.await()
    }

    /** One after another. The one that fails, or is being unpacked when it is stopped, leaves nothing. */
    fun startUnpacking(place: FolderPlace, archives: List<NewFile>) {
        if (_unpacking.value?.isRunning == true || archives.isEmpty()) return
        _unpacking.value = Unpacking(archives.map { UnpackItem(it) })
        unpackTask = queue.start(TaskKind.ORGANIZE, title = strings.get(R.string.new_music_unpack), key = "new_music_unpack", maxAttempts = 1) {
            var changes: List<ChangedPath> = emptyList()
            try {
                libraryRepository.whileMovingFiles {
                    val opened = open(place)
                    val files = NewMusicFiles(opened.tree, opened.rootId)
                    val job = currentCoroutineContext()
                    try {
                        for (archive in archives) {
                            job.ensureActive()
                            _unpacking.update { it?.with(archive, UnpackStep.RUNNING) }
                            show("${archive.name} (${(_unpacking.value?.done ?: 0) + 1}/${archives.size})")
                            try {
                                unpack(files, opened.tree, archive, job::ensureActive)
                                _unpacking.update { it?.with(archive, UnpackStep.DONE) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                _unpacking.update { it?.with(archive, UnpackStep.FAILED, describe(e)) }
                            }
                        }
                    } finally {
                        changes = files.changes.toList()
                        withContext(NonCancellable) { announce(changes, emptyMap()) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _unpacking.update { it?.copy(error = describe(e)) }
            } finally {
                _unpacking.update { it?.ended() }
            }
            val end = _unpacking.value
            if (end != null && end.errors.isNotEmpty()) throw TaskFailure(end.errors.joinToString("\n"), canRetry = false)
            strings.plural(R.plurals.new_music_unpacked, archives.size)
        }
    }

    private fun unpack(files: NewMusicFiles, tree: SafTree, archive: NewFile, checkActive: () -> Unit) {
        val copies = mutableListOf<File>()
        var descriptor: ParcelFileDescriptor? = null
        try {
            files.unpack(
                file = archive,
                open = { volumes ->
                    val paths = volumes.map { tree.fileOf(it.id) }
                    when {
                        paths.all { it != null && it.canRead() } -> LibArchiveFiles(paths.map { it!!.path })
                        volumes.size == 1 -> {
                            val opened = context.contentResolver.openFileDescriptor(tree.uriOf(volumes.single().id), "r") ?: throw FileNotFoundException(archive.name)
                            descriptor = opened
                            LibArchiveFiles(opened.fd)
                        }
                        // The parts are only read together by their paths
                        else -> {
                            for (volume in volumes) {
                                val copy = File.createTempFile("part", null, context.cacheDir).also(copies::add)
                                checkActive()
                                tree.openInput(volume.id).use { input -> copy.outputStream().use { input.copyTo(it) } }
                            }
                            LibArchiveFiles(copies.map { it.path })
                        }
                    }
                },
                checkActive = checkActive,
                onFile = { name -> _unpacking.update { it?.copy(file = name) } }
            )
        } finally {
            descriptor?.close()
            copies.forEach { it.delete() }
        }
    }

    fun stopUnpacking() {
        val isWaiting = queue.tasks.value.any { it.id == unpackTask && it.status == TaskStatus.WAITING }
        queue.cancel(unpackTask)
        if (isWaiting) _unpacking.update { it?.ended() }
    }

    fun forgetUnpacking() = _unpacking.update { it?.takeIf { now -> now.isRunning } }

    suspend fun trashed(place: FolderPlace): List<TrashItem> = withContext(Dispatchers.IO) {
        open(place).let { NewMusicFiles(it.tree, it.rootId).trashed() }
    }

    /** What changes in each song. A cover that is not found doesn't stop the rest. */
    suspend fun writeTags(
        place: FolderPlace, changes: Map<NewFile, Map<SongField, String>>, coverOf: suspend (NewFile) -> CoverImage?, onProgress: (Int) -> Unit = {}
    ): ChangeResult {
        val answer = CompletableDeferred<ChangeResult>()
        // It can't be stopped: a file would be left half written
        queue.start(TaskKind.TAGS, title = place.name, canCancel = false) {
            val written = mutableListOf<File>()
            val errors = mutableListOf<String>()
            var done = 0
            try {
                val opened = open(place)
                changes.entries.forEachIndexed { index, (file, fields) ->
                    show(strings.get(R.string.task_of, index, changes.size), index.toFloat() / changes.size)
                    onProgress(index)
                    try {
                        val cover = coverOf(file)
                        if (fields.isEmpty() && cover == null) throw AudioEditException(strings.get(R.string.cover_failed))
                        tags.write(opened.tree, file, fields, cover)
                        done++
                        opened.tree.fileOf(file.id)?.let(written::add)
                    } catch (e: Exception) {
                        errors += describe(e)
                    }
                }
            } catch (e: Exception) {
                errors += describe(e)
            }
            answer.complete(ChangeResult(done, errors.distinct()))
            mediaIndex.filesChanged(written.map { it.path })
            libraryRepository.scanLibrary()
            if (errors.isNotEmpty()) throw TaskFailure(errors.distinct().joinToString("\n"), canRetry = false)
            strings.plural(R.plurals.songs, done)
        }
        return answer.await()
    }

    fun plan(songs: List<NewFile>, layout: MoveLayout, infos: Map<String, NewSongInfo>): MovePlan = NewMusic.plan(
        songs = songs,
        layout = layout,
        tracks = songs.mapNotNull { song -> infos[song.id]?.let { song.id to it.asTrack(song) } }.toMap(),
        albumArtists = infos.mapValues { it.value.text(SongField.ALBUM_ARTIST) },
        unknown = setOf(R.string.unknown_artist, R.string.unknown_album).mapTo(HashSet()) { strings.get(it) },
        various = strings.get(R.string.organize_various_artists)
    )

    /** The ones of the [moves] whose name is taken there, by their id. */
    suspend fun taken(place: FolderPlace, destination: FolderPlace, moves: List<SongMove>): Set<String> = withContext(Dispatchers.IO) {
        val from = open(place)
        val to = open(destination)
        val taken = NewMusicFiles(from.tree, from.rootId).takenIn(to.tree, to.rootId, moves.map { it.folder to it.file.name })
        moves.filter { NewMusic.join(it.folder, it.file.name) in taken }.mapTo(HashSet()) { it.file.id }
    }

    /** One after another, each one whole, so that it can be stopped at any moment. */
    fun startMove(place: FolderPlace, destination: FolderPlace, layout: MoveLayout, moves: List<SongMove>, choices: Map<String, TakenChoice>) {
        if (_move.value?.isRunning == true || moves.isEmpty()) return
        _move.value = NewMusicMove(moves.size)
        moveTask = queue.start(TaskKind.ORGANIZE, title = strings.get(R.string.new_music_title), key = "new_music") {
            _move.value = NewMusicMove(moves.size)
            try {
                settingsRepository.setNewMusicMove(destination, layout)
                libraryRepository.whileMovingFiles {
                    move(place, destination, layout, moves, choices) { show(strings.get(R.string.task_of, it, moves.size), it.toFloat() / moves.size) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _move.value = _move.value?.copy(failed = moves.size, error = describe(e))
            } finally {
                _move.value = _move.value?.copy(isRunning = false)
            }
            val end = _move.value
            val summary = strings.get(R.string.organize_done, end?.moved ?: 0, moves.size)
            end?.error?.let { throw TaskFailure("$summary\n$it", canRetry = false) }
            summary
        }
    }

    private suspend fun move(
        place: FolderPlace, destination: FolderPlace, layout: MoveLayout, moves: List<SongMove>, choices: Map<String, TakenChoice>, onProgress: (Int) -> Unit
    ) {
        val from = open(place)
        // The same tree lets the storage move the files instead of copying them
        val to = open(destination).let { if (place.treeUri == destination.treeUri) Opened(from.tree, it.rootId) else it }
        val songs = songIds(listOf(place, destination))
        var changes: List<ChangedPath> = emptyList()
        try {
            audioFileWriter.exclusively { isPending ->
                val files = NewMusicFiles(from.tree, from.rootId, { tree, id -> checkFree(isPending(tree.uriOf(id))) })
                val job = currentCoroutineContext()
                val before = files.read()
                val moved = HashMap<String, String>()
                try {
                    val there = before.files.mapTo(HashSet()) { it.id }
                    // On a second try, some have already gone
                    for (move in moves.filter { it.file.id in there }) {
                        job.ensureActive()
                        var state = _move.value ?: return@exclusively
                        try {
                            if (files.moveOut(move.file, to.tree, to.rootId, move.folder, choices[move.file.id] ?: TakenChoice.SKIP, job::ensureActive)) {
                                moved[move.file.id] = move.folder
                                state = state.copy(moved = state.moved + 1)
                            } else {
                                state = state.copy(skipped = state.skipped + 1)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            state = state.copy(failed = state.failed + 1, error = state.error ?: "${move.file.name}: ${describe(e)}")
                        }
                        _move.value = state.copy(done = state.done + 1)
                        onProgress(state.done + 1)
                    }
                    val companions = NewMusic.companions(before.files, moved, layout)
                    for (companion in companions) {
                        job.ensureActive()
                        // The songs are already in place: a cover is not worth an error
                        try {
                            files.moveCompanion(companion.file, to.tree, to.rootId, companion.folder, job::ensureActive)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                    val left = before.files.filter { it.id in moved }.map { it.folder } + companions.map { it.file.folder }
                    runCatching { files.removeEmpty(left) }
                } finally {
                    changes = files.changes.toList()
                }
            }
        } finally {
            withContext(NonCancellable) { announce(changes, songs) }
        }
    }

    fun stopMove() {
        val isWaiting = queue.tasks.value.any { it.id == moveTask && it.status == TaskStatus.WAITING }
        queue.cancel(moveTask)
        if (isWaiting) _move.value = _move.value?.copy(isRunning = false)
    }

    fun forgetMove() {
        if (_move.value?.isRunning != true) _move.value = null
    }

    /** The songs that the library already knows in these places, by the path of their file in lower case. */
    private suspend fun songIds(places: List<FolderPlace>): Map<String, Long> {
        val ids = libraryRepository.getLocalTracksOnce().filter { track -> places.any { FolderVisibility.isInside(track.folderPath, it.path) } }.map { it.id }
        return mediaIndex.paths(ids).entries.associate { (id, path) -> path.lowercase() to id }
    }

    /** So that Android, and with it the library, know where each one is now. */
    private suspend fun announce(changes: List<ChangedPath>, songs: Map<String, Long>) {
        if (changes.isEmpty()) return
        runCatching {
            val known = changes.flatMap { change ->
                val new = change.new?.path ?: return@flatMap emptyList()
                // Also the one that was there and was replaced: its favorites are for the new one
                listOfNotNull(songs[new.lowercase()]?.let { MediaFileIndex.MovedFile(it, new, new) }, change.old?.path?.let { old -> songs[old.lowercase()]?.let { MediaFileIndex.MovedFile(it, old, new) } })
            }
            mediaIndex.filesMoved(known)
            // Android tells the albums apart by their folder too, and one that was moved keeps that of its old folder until
            // its file is read again, which only happens if it looks newer
            val moved = known.filter { File(it.oldPath).parent != File(it.newPath).parent }.map { it.newPath }
            moved.forEach { File(it).setLastModified(System.currentTimeMillis()) }
            mediaIndex.filesChanged(moved)
            mediaIndex.filesChanged(changes.flatMap { listOfNotNull(it.old?.path, it.new?.path) } - known.flatMap { listOf(it.oldPath, it.newPath) }.toSet())
            libraryRepository.scanLibrary()
        }
    }

    private fun checkFree(isPending: Boolean) {
        if (isPending) throw AudioEditException(strings.get(R.string.write_failure_restore_pending))
    }

    fun describe(e: Exception): String = when (e) {
        is PasswordException -> strings.get(R.string.new_music_locked)
        is DamagedException -> strings.get(R.string.new_music_damaged)
        is NameTakenException -> strings.get(R.string.organize_name_taken)
        is FileNotFoundException, is SecurityException -> strings.get(R.string.new_music_unreachable)
        else -> if ("ENOSPC" in e.message.orEmpty()) strings.get(R.string.new_music_no_space) else e.localizedMessage?.takeIf { it.isNotBlank() } ?: strings.get(R.string.task_unknown_error)
    }

    fun uriOf(opened: Opened, file: NewFile): Uri = opened.tree.uriOf(file.id)
}
