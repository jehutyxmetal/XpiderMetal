package com.jehutyx.apps.xpidermetal.data.scanner

import android.content.Context
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.TagRead
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import com.jehutyx.apps.xpidermetal.core.util.TagText
import com.jehutyx.apps.xpidermetal.data.lyrics.AudioTagLyricsHandler
import com.jehutyx.apps.xpidermetal.data.lyrics.TagNames
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads what MediaStore doesn't expose, embedded lyrics and ReplayGain, once per file version.
 * An interrupted run continues on the next scan.
 */
@Singleton
class EmbeddedTagIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val tagHandler: AudioTagLyricsHandler
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun start() {
        scope.launch { runCatching { indexPending() } }
    }

    suspend fun indexPending() = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Every write refreshes the whole library on screen, so save in batches
            trackDao.getTracksWithUnreadTags().chunked(BATCH_SIZE).forEach { batch ->
                val paths = queryPaths(batch.map { it.id })
                trackDao.applyTagReads(batch.mapNotNull { row -> paths[row.id]?.let { read(row, it) } })
            }
        }
    }

    /** The track with its tags up to date, for callers that can't wait for the whole library. */
    suspend fun getIndexedTrack(trackId: Long): Track? = withContext(Dispatchers.IO) {
        val row = trackDao.getTrackById(trackId) ?: return@withContext null
        if (row.tagsReadModifiedSec == row.dateModifiedSec) return@withContext row.toDomain()
        val read = queryPaths(listOf(trackId))[trackId]?.let { read(row, it) }
            ?: return@withContext row.toDomain()
        trackDao.applyTagReads(listOf(read))
        trackDao.getTrackById(trackId)?.toDomain()
    }

    private fun read(row: TrackEntity, path: String): TagRead? {
        val file = File(path)
        if (!file.canRead()) return null // stays pending
        val format = runCatching { AudioFormat.valueOf(row.format) }.getOrDefault(AudioFormat.UNKNOWN)
        val info = tagHandler.readTagInfo(file, format)
        return TagRead(
            trackId = row.id,
            fileModifiedSec = row.dateModifiedSec,
            embeddedLyrics = info.lyrics,
            replayGainTrackDb = info.replayGainTrackDb,
            replayGainAlbumDb = info.replayGainAlbumDb,
            // The row still has the names that Android gave
            names = TagNames(
                title = info.names.title?.let { TagText.better(it, row.title) },
                artist = info.names.artist?.let { TagText.better(it, row.artist) },
                album = info.names.album?.let { TagText.better(it, row.album) },
                year = info.names.year
            )
        )
    }

    private fun queryPaths(ids: List<Long>): Map<Long, String> = buildMap {
        @Suppress("DEPRECATION")
        val pathColumn = MediaStore.Audio.Media.DATA
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, pathColumn),
            "${MediaStore.Audio.Media._ID} IN (${ids.joinToString(",")})",
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(1)?.let { put(cursor.getLong(0), it) }
            }
        }
    }

    private companion object {
        const val BATCH_SIZE = 50
    }
}
