package com.xpidermetal.app.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.xpidermetal.app.core.model.LyricsStatus
import com.xpidermetal.app.core.util.AudioFormatDetector
import com.xpidermetal.app.data.db.TrackDao
import com.xpidermetal.app.data.db.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ScanResult(
    val totalTracks: Int,
    val withLrcFiles: Int,
    val durationMs: Long
)

@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val safFolderManager: SafFolderManager
) {
    suspend fun scanLibrary(): ScanResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val existingById = trackDao.getAllTracksOnce().associateBy { it.id }
        val genreFallbackMap = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            loadGenreMapApi29()
        } else {
            emptyMap()
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.RELATIVE_PATH)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
                add(MediaStore.Audio.Media.BITRATE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf("5000")
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val scanned = mutableListOf<TrackEntity>()
        val grantedSafFolders = safFolderManager.getSafFoldersOnce()
        var lrcFoundCount = 0

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val relPathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else {
                -1
            }
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val fileName = cursor.getString(displayNameCol).orEmpty()
                val mimeType = cursor.getString(mimeCol)
                val format = AudioFormatDetector.detect(fileName, mimeType)
                if (!AudioFormatDetector.isSupported(format)) continue

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                ).toString()

                val albumId = cursor.getLong(albumIdCol)
                val albumArtUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId
                ).toString()

                val rawTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: fileName.substringBeforeLast('.')
                val rawArtist = cursor.getString(artistCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Artista desconocido"
                val rawAlbum = cursor.getString(albumCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Álbum desconocido"

                val genre = when {
                    genreCol >= 0 -> cursor.getString(genreCol)?.takeIf { it.isNotBlank() }
                    else -> genreFallbackMap[id]
                } ?: "Sin género"

                val bitrateKbps = if (bitrateCol >= 0) {
                    (cursor.getInt(bitrateCol) / 1000).coerceAtLeast(0)
                } else {
                    0
                }

                val folderPath = SafFolderManager.normalizePath(
                    cursor.getString(relPathCol).orEmpty()
                )
                val existing = existingById[id]

                // Detect sibling .lrc if the track's folder is covered by an authorized SAF tree
                var lyricsStatus = existing?.lyricsStatus
                    ?.let { runCatching { LyricsStatus.valueOf(it) }.getOrNull() }
                    ?: LyricsStatus.NONE
                var lrcUri = existing?.lrcFileUri

                val tempTrack = TrackEntity(
                    id = id,
                    contentUri = contentUri,
                    title = rawTitle,
                    artist = rawArtist,
                    album = rawAlbum,
                    albumId = albumId,
                    albumArtUri = albumArtUri,
                    genre = genre,
                    durationMs = cursor.getLong(durationCol),
                    trackNumber = normalizeTrackNumber(cursor.getInt(trackCol)),
                    year = cursor.getInt(yearCol),
                    folderPath = folderPath,
                    fileName = fileName,
                    format = format.name,
                    bitrateKbps = bitrateKbps,
                    sizeBytes = cursor.getLong(sizeCol),
                    dateAddedSec = cursor.getLong(dateAddedCol),
                    lyricsStatus = lyricsStatus.name,
                    lrcFileUri = lrcUri,
                    replayGainTrackDb = existing?.replayGainTrackDb,
                    replayGainAlbumDb = existing?.replayGainAlbumDb,
                    isFavorite = existing?.isFavorite ?: false
                )

                if (grantedSafFolders.isNotEmpty() &&
                    safFolderManager.hasWriteAccessForFolder(folderPath, grantedSafFolders)
                ) {
                    val siblingLrc = safFolderManager.findSiblingLrcFile(tempTrack.toDomain())
                    if (siblingLrc != null) {
                        lrcFoundCount++
                        lrcUri = siblingLrc.uri.toString()
                        val lrcText = safFolderManager.readLrcText(siblingLrc.uri).orEmpty()
                        val isSynced = SafFolderManager.isSyncedLrcContent(lrcText)
                        lyricsStatus = when {
                            isSynced && lyricsStatus == LyricsStatus.SYNCED_EMBEDDED -> LyricsStatus.BOTH_SYNCED
                            isSynced -> LyricsStatus.SYNCED_LRC
                            lyricsStatus == LyricsStatus.SYNCED_EMBEDDED -> LyricsStatus.SYNCED_EMBEDDED
                            else -> LyricsStatus.PLAIN_LRC
                        }
                    } else if (lrcUri != null) {
                        lrcUri = null
                        if (lyricsStatus == LyricsStatus.SYNCED_LRC || lyricsStatus == LyricsStatus.PLAIN_LRC) {
                            lyricsStatus = LyricsStatus.NONE
                        } else if (lyricsStatus == LyricsStatus.BOTH_SYNCED) {
                            lyricsStatus = LyricsStatus.SYNCED_EMBEDDED
                        }
                    }
                }

                scanned.add(
                    tempTrack.copy(
                        lyricsStatus = lyricsStatus.name,
                        lrcFileUri = lrcUri
                    )
                )
            }
        }

        if (scanned.isEmpty()) {
            trackDao.clearAllTracks()
        } else {
            trackDao.upsertTracks(scanned)
            // Keep Room in sync with deleted files in chunks below SQLite variable limit
            val activeIds = scanned.map { it.id }
            if (activeIds.size <= 900) {
                trackDao.deleteTracksNotIn(activeIds)
            } else {
                val activeSet = activeIds.toHashSet()
                val staleIds = existingById.keys.filter { it !in activeSet }
                if (staleIds.isNotEmpty()) {
                    // Replace full table safely if massive deletion occurred
                    trackDao.clearAllTracks()
                    trackDao.upsertTracks(scanned)
                }
            }
        }

        ScanResult(
            totalTracks = scanned.size,
            withLrcFiles = lrcFoundCount,
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    private fun normalizeTrackNumber(raw: Int): Int {
        // MediaStore encodes disc*1000 + track (e.g., 1004 -> track 4)
        return if (raw >= 1000) raw % 1000 else raw
    }

    @Suppress("DEPRECATION")
    private fun loadGenreMapApi29(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
        context.contentResolver.query(
            genresUri,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
            null,
            null,
            null
        )?.use { gCursor ->
            val gIdCol = gCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
            val gNameCol = gCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
            while (gCursor.moveToNext()) {
                val genreId = gCursor.getLong(gIdCol)
                val genreName = gCursor.getString(gNameCol)?.takeIf { it.isNotBlank() } ?: continue
                val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                context.contentResolver.query(
                    membersUri,
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null,
                    null,
                    null
                )?.use { mCursor ->
                    val audioIdCol = mCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (mCursor.moveToNext()) {
                        result[mCursor.getLong(audioIdCol)] = genreName
                    }
                }
            }
        }
        return result
    }
}
