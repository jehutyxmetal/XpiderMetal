package com.jehutyx.apps.xpidermetal.data.scanner

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Songs that are in the storage but not among what Android tells of them. When another app copies them, Android can leave
 * them as pending forever: it hides those from the rest of apps, and only [SafFolderManager.hasFullAccess] lets them be seen.
 */
@Singleton
class UnreadFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaIndex: MediaFileIndex,
    private val safFolderManager: SafFolderManager
) {
    /** Those that Android was already asked to read, so as not to insist in each scan if it can't. */
    private val tried = HashSet<FileState>()

    /**
     * Makes Android read them. [isThorough] tries all of them again, and looks in the whole storage instead of [musicFolders].
     * @return false if some of them are still being copied, and it has to be done again later.
     */
    suspend fun read(isThorough: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!canSeeFiles()) return@withContext true
        if (isThorough) tried.clear()
        val known = knownSizes()
        val before = (if (isThorough) storages() else musicFolders(known.keys)).flatMap(::songsIn)
            .map(::stateOf)
            .filter { known[it.path.lowercase()] != it.size && it !in tried }
        if (before.isEmpty()) return@withContext true
        delay(COPY_CHECK_MS)
        val (ready, growing) = before.partition { stateOf(it.path) == it }
        mediaIndex.filesChanged(ready.filter { it.size > 0L }.map { it.path })
        tried += ready
        growing.isEmpty()
    }

    /** Each folder where a song can appear, to be watched. */
    suspend fun foldersToWatch(): List<File> = withContext(Dispatchers.IO) {
        if (canSeeFiles()) musicFolders(knownSizes().keys).flatMap { foldersIn(it).toList() } else emptyList()
    }

    private fun canSeeFiles() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && safFolderManager.hasFullAccess.value

    private fun storages(): List<File> =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) emptyList()
        else context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory }

    /** Music, and any other at the beginning of a storage that already has songs. */
    private fun musicFolders(knownSongs: Set<String>): List<File> = storages().flatMap { storage ->
        storage.listFiles().orEmpty().filter { folder ->
            val start = folder.path.lowercase() + "/"
            folder.isDirectory && folder.name != "Android" && (folder.name == "Music" || knownSongs.any { it.startsWith(start) })
        }
    }

    /** By path in lower case, as the storage doesn't tell the case apart. */
    private fun knownSizes(): Map<String, Long> {
        @Suppress("DEPRECATION")
        val columns = arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.SIZE)
        // One without a length was never read
        val selection = "${MediaStore.Audio.Media.DURATION} IS NOT NULL"
        return context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns, selection, null, null)
            ?.use { cursor ->
                buildMap { while (cursor.moveToNext()) cursor.getString(0)?.let { put(it.lowercase(), cursor.getLong(1)) } }
            }.orEmpty()
    }

    private fun stateOf(path: String) = File(path).let { FileState(path, it.length(), it.lastModified()) }

    private data class FileState(val path: String, val size: Long, val modifiedMs: Long)

    internal companion object {
        private const val COPY_CHECK_MS = 1_000L

        fun isSong(name: String) = !name.startsWith('.') && JellyfinMedia.formatOf(name.substringAfterLast('.', "")).isKnown

        fun songsIn(root: File): List<String> = walk(root).filter { it.isFile && isSong(it.name) }.map { it.path }.toList()

        fun foldersIn(root: File): Sequence<File> = walk(root).filter { it.isDirectory }

        /** Without the folders that Android leaves out of the music on purpose. */
        private fun walk(root: File) = root.walkTopDown().onEnter { folder ->
            !File(folder, ".nomedia").exists() &&
                (folder == root || !folder.name.startsWith('.') && !(folder.name == "Android" && folder.parentFile == root))
        }
    }
}
