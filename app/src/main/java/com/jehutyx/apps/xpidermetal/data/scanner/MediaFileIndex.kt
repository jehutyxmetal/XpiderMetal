package com.jehutyx.apps.xpidermetal.data.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** What Android knows about the audio files, and telling it when the app changes them. */
@Singleton
class MediaFileIndex @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao
) {
    data class MovedFile(val trackId: Long, val oldPath: String, val newPath: String)

    suspend fun paths(ids: List<Long>): Map<Long, String> = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        val column = MediaStore.Audio.Media.DATA
        buildMap {
            ids.chunked(500).forEach { chunk ->
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID, column),
                    "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})",
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) cursor.getString(1)?.let { put(cursor.getLong(0), it) }
                }
            }
        }
    }

    /** Reads their tags again. Without this it can take a while, or not happen until a restart. */
    suspend fun filesChanged(paths: List<String>): Map<String, Uri> {
        if (paths.isEmpty()) return emptyMap()
        val found = java.util.Collections.synchronizedMap(HashMap<String, Uri>())
        val left = AtomicInteger(paths.size)
        // It doesn't promise to answer about all of them
        withTimeoutOrNull(5_000L + paths.size * 500L) {
            suspendCancellableCoroutine { continuation ->
                MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { path, uri ->
                    if (path != null && uri != null) found[path] = uri
                    if (left.decrementAndGet() == 0 && continuation.isActive) continuation.resume(Unit)
                }
            }
        }
        return HashMap(found)
    }

    /**
     * Android can take a moved file for a new one. Favorites, playlists and statistics are by id, so they
     * follow the song before the next scan removes the old one.
     */
    suspend fun filesMoved(files: List<MovedFile>) {
        val uris = filesChanged(files.map { it.newPath })
        filesChanged(files.map { it.oldPath })
        for (file in files) {
            val newId = uris[file.newPath]?.let { runCatching { ContentUris.parseId(it) }.getOrNull() } ?: continue
            if (newId == file.trackId) continue
            val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, newId).toString()
            trackDao.changeId(file.trackId, newId, contentUri)
        }
    }
}
