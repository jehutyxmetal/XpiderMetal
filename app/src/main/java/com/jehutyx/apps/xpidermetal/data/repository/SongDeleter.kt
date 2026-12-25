package com.jehutyx.apps.xpidermetal.data.repository

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinCatalogRepository
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.tags.AudioFileWriter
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

/**
 * How far it got with several songs. With a [request], Android has to ask about [asked], and
 * [SongDeleter.afterConsentOfAll] goes on.
 */
class SongsDeletion(
    val deleted: List<Track>,
    /** All those by which the queue may know them. */
    val queueIds: Set<Long>,
    val failed: Int,
    val request: IntentSender? = null,
    val asked: List<Track> = emptyList(),
    /** Not even tried yet. */
    val left: List<Track> = emptyList()
)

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
        val document = safFolderManager.resolveTrackDirectory(local)?.find(local.fileName)
        if (document != null) {
            if (isPending(document)) return@onFile failure()
            // Without asking again: the user already gave the folder to the app
            if (safFolderManager.deleteDocument(document)) return@onFile forget(local)
        }
        deleteFromMediaStore(local, mayAsk = true)
    }

    suspend fun afterConsent(track: Track): SongDeleteResult = onFile(track) { local, _ ->
        // Before Android 11 the user only allows it, and from then on Android itself deletes the file
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) forget(local) else deleteFromMediaStore(local, mayAsk = false)
    }

    /** Songs of the phone. From Android 11 on it asks only once, for all those that the app can't delete by itself. */
    suspend fun deleteAll(tracks: List<Track>): SongsDeletion {
        val deleted = ArrayList<Track>()
        val queueIds = HashSet<Long>()
        val asked = ArrayList<Track>()
        var failed = 0
        tracks.forEachIndexed { index, track ->
            when (val result = delete(track)) {
                is SongDeleteResult.Deleted -> {
                    deleted += track
                    queueIds += result.ids
                }
                is SongDeleteResult.Failed -> failed++
                is SongDeleteResult.NeedsConsent -> {
                    asked += track
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                        return SongsDeletion(deleted, queueIds, failed, result.request, asked, left = tracks.drop(index + 1))
                    }
                }
            }
        }
        val request = if (asked.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else {
            MediaStore.createDeleteRequest(context.contentResolver, asked.map { Uri.parse(it.contentUri) }).intentSender
        }
        return SongsDeletion(deleted, queueIds, failed, request, asked)
    }

    suspend fun afterConsentOfAll(before: SongsDeletion): SongsDeletion {
        val results = before.asked.map { it to afterConsent(it) }
        val done = results.mapNotNull { (track, result) -> (result as? SongDeleteResult.Deleted)?.let { track to it.ids } }
        val rest = deleteAll(before.left)
        return SongsDeletion(
            deleted = done.map { it.first } + rest.deleted,
            queueIds = done.flatMapTo(HashSet()) { it.second } + rest.queueIds,
            failed = results.size - done.size + rest.failed,
            request = rest.request,
            asked = rest.asked,
            left = rest.left
        )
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
        if (!isShared) safFolderManager.findSiblingLrcFile(local)?.let(safFolderManager::deleteDocument)
        val remoteIds = jellyfinCatalog.links.value.copies[local.id].orEmpty()
        trackDao.deleteTracksByIds(listOf(local.id))
        return SongDeleteResult.Deleted(remoteIds.toSet() + local.id)
    }

    private fun failure() = SongDeleteResult.Failed(strings.get(R.string.delete_song_error))
}
