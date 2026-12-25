package com.jehutyx.apps.xpidermetal.data.scanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.FileObserver
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the library up to date while the app is alive, when songs are added, changed or deleted from outside. */
@Singleton
class LibraryWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: MediaStoreScanner,
    private val unreadFiles: UnreadFiles,
    private val safFolderManager: SafFolderManager
) {
    suspend fun watch() = merge(mediaChanges(), fileChanges()).conflate().collect {
        // Copying an album tells of each file several times
        delay(SETTLE_MS)
        while (canRead() && !scan()) delay(STILL_COPYING_MS)
    }

    /** One that fails must not be the last one. */
    private suspend fun scan(): Boolean = try {
        scanner.scanIfChanged()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        true
    }

    private fun mediaChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }

    /** The folders themselves, because Android says nothing of the songs that it leaves as pending. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun fileChanges(): Flow<Unit> = safFolderManager.hasFullAccess.flatMapLatest { canSeeFiles ->
        if (!canSeeFiles) return@flatMapLatest emptyFlow()
        channelFlow {
            while (true) {
                val newFolder = CompletableDeferred<Unit>()
                val observer = observe(unreadFiles.foldersToWatch(), onSong = { trySend(Unit) }, onFolder = { newFolder.complete(Unit) })
                try {
                    // Also for what came while they were not being watched
                    send(Unit)
                    newFolder.await()
                } finally {
                    observer?.stopWatching()
                }
                delay(SETTLE_MS)
            }
        }
    }

    private fun observe(folders: List<File>, onSong: () -> Unit, onFolder: () -> Unit): FileObserver? {
        if (folders.isEmpty()) return null
        return object : FileObserver(folders, CREATE or CLOSE_WRITE or MOVED_TO or MOVED_FROM or DELETE) {
            override fun onEvent(event: Int, path: String?) {
                when {
                    path == null -> Unit
                    event and IS_FOLDER != 0 -> if (event and (CREATE or MOVED_TO) != 0) onFolder()
                    // It is still empty when it is created
                    event and CREATE == 0 && UnreadFiles.isSong(path) -> onSong()
                }
            }
        }.apply { startWatching() }
    }

    private fun canRead(): Boolean = ContextCompat.checkSelfPermission(
        context,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val SETTLE_MS = 2_000L
        const val STILL_COPYING_MS = 5_000L

        /** IN_ISDIR, which FileObserver gives but doesn't name. */
        const val IS_FOLDER = 0x40000000
    }
}
