package com.xpidermetal.app.data.repository

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.db.TrackDao
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.scanner.SafFolderManager
import com.xpidermetal.app.data.tags.AudioFileWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SongDeleteResult {
    /** [ids] are all those by which the queue may know the song. */
    data class Deleted(val ids: Set<Long>) : SongDeleteResult

    /** Android has to ask the user, and then [SongDeleter.afterConsent] goes on. */
    data class NeedsConsent(val request: IntentSender) : SongDeleteResult
    data class Failed(val message: String) : SongDeleteResult
}

/** Deletes the file of a song from the phone, never anything of the server. */
@Singleton
class SongDeleter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val jellyfinCatalog: JellyfinCatalogRepository,
    private val safFolderManager: SafFolderManager,
    private val audioFileWriter: AudioFileWriter,
    private val strings: AppStrings
) {
    suspend fun delete(track: Track): SongDeleteResult = onFile(track) { local, isPending ->
        val document = safFolderManager.resolveTrackDirectory(local)?.findFile(local.fileName)
        if (document != null) {
            if (isPending(document.uri)) return@onFile failure()
            // Without asking again: the user already gave the folder to the app
            if (runCatching { document.delete() }.getOrDefault(false)) return@onFile forget(local)
        }
        deleteFromMediaStore(local, mayAsk = true)
    }

    suspend fun afterConsent(track: Track): SongDeleteResult = onFile(track) { local, _ ->
        // Before Android 11 the user only allows it, and from then on Android itself deletes the file
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) forget(local) else deleteFromMediaStore(local, mayAsk = false)
    }

    private suspend fun onFile(
        track: Track,
        block: suspend (local: Track, isPending: (Uri) -> Boolean) -> SongDeleteResult
    ): SongDeleteResult {
        val localId = if (track.isRemote) jellyfinCatalog.links.value.localIds[track.id] else track.id
        val local = localId?.let { trackDao.getTrackById(it) }?.toDomain() ?: return failure()
        // Not in the middle of a tag that is being written
        return audioFileWriter.exclusively { isPending -> block(local, isPending) }
    }

    private suspend fun deleteFromMediaStore(local: Track, mayAsk: Boolean): SongDeleteResult {
        val uri = Uri.parse(local.contentUri)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                SongDeleteResult.NeedsConsent(MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender)
            } else if (context.contentResolver.delete(uri, null, null) > 0) {
                forget(local)
            } else {
                failure()
            }
        } catch (e: SecurityException) {
            val request = (e as? RecoverableSecurityException)?.userAction?.actionIntent?.intentSender
            if (mayAsk && request != null) SongDeleteResult.NeedsConsent(request) else failure()
        } catch (_: IllegalArgumentException) {
            // Android no longer knows the file
            failure()
        }
    }

    /** The lyrics file goes along, unless another song has the same name, such as the same one in FLAC. */
    private suspend fun forget(local: Track): SongDeleteResult {
        val name = local.fileName.substringBeforeLast('.')
        val isShared = trackDao.getLocalTracksOnce().any {
            it.id != local.id && it.folderPath == local.folderPath &&
                it.fileName.substringBeforeLast('.').equals(name, ignoreCase = true)
        }
        if (!isShared) runCatching { safFolderManager.findSiblingLrcFile(local)?.delete() }
        val remoteIds = jellyfinCatalog.links.value.copies[local.id].orEmpty()
        trackDao.deleteTracksByIds(listOf(local.id))
        return SongDeleteResult.Deleted(remoteIds.toSet() + local.id)
    }

    private fun failure() = SongDeleteResult.Failed(strings.get(R.string.delete_song_error))
}
