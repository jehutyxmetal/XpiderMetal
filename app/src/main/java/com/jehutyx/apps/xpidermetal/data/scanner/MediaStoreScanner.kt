package com.jehutyx.apps.xpidermetal.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.core.util.AudioFormatDetector
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.util.AppLocale
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val safFolderManager: SafFolderManager,
    private val tagIndexer: EmbeddedTagIndexer,
    private val unreadFiles: UnreadFiles,
    private val strings: AppStrings
) {
    private val scanMutex = Mutex()

    /** Only while the app is alive: a new start always scans. */
    private var scannedState: Any? = null
    private val movingMutex = Mutex()

    /**
     * Updates the library from MediaStore. Tags inside the files are slower to read, so they are
     * left to [EmbeddedTagIndexer], which carries on in the background.
     */
    suspend fun scanLibrary(isThorough: Boolean = false): ScanResult =
        scanMutex.withLock {
            unreadFiles.read(isThorough)
            scanAndRemember()
        }.also { tagIndexer.start() }

    /**
     * For what can happen at any moment: nothing is read again if Android knows of no other file since the last time.
     * @return false if some songs are still being copied, and it has to be called again later.
     */
    suspend fun scanIfChanged(): Boolean = movingMutex.withLock {
        scanMutex.withLock {
            // First, because Android doesn't count those as a change
            val areAllRead = unreadFiles.read(isThorough = false)
            val state = mediaState()
            if (state == null || state != scannedState) {
                scanAndRemember()
                tagIndexer.start()
            }
            areAllRead
        }
    }

    /** While [block] moves files, no scan begins by itself: it would take them for deleted songs, and forget their favorites. */
    suspend fun <T> whileMovingFiles(block: suspend () -> T): T = movingMutex.withLock { block() }

    /** The state is read before the scan, so that a change in the middle of it isn't missed. */
    private suspend fun scanAndRemember(): ScanResult {
        val state = mediaState()
        val result = scan()
        // MediaStore also gives nothing while it is not ready
        scannedState = state.takeIf { result.totalTracks > 0 }
        return result
    }

    /** Null before Android 11, which doesn't tell. The language counts because unknown names are written in it. */
    private fun mediaState(): Any? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else runCatching {
        Triple(
            MediaStore.getVersion(context, MediaStore.VOLUME_EXTERNAL),
            MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL),
            AppLocale.tag(context)
        )
    }.getOrNull()

    private suspend fun scan(): ScanResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val existingById = trackDao.getLocalTracksOnce().associateBy { it.id }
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
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
                add(MediaStore.Audio.Media.BITRATE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf("5000")
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val scanned = mutableListOf<TrackEntity>()
        val lrcIndex = safFolderManager.createLrcIndex()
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
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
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
                    ?: strings.get(R.string.unknown_artist)
                val rawAlbum = cursor.getString(albumCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: strings.get(R.string.unknown_album)

                val genre = when {
                    genreCol >= 0 -> cursor.getString(genreCol)?.takeIf { it.isNotBlank() }
                    else -> genreFallbackMap[id]
                } ?: strings.get(R.string.unknown_genre)

                val bitrateKbps = if (bitrateCol >= 0) {
                    (cursor.getInt(bitrateCol) / 1000).coerceAtLeast(0)
                } else {
                    0
                }

                val folderPath = SafFolderManager.normalizePath(
                    cursor.getString(relPathCol).orEmpty()
                )
                val existing = existingById[id]

                // A sibling .lrc, if the folder is authorized; otherwise keep what was known
                var lrcKind = existing?.lrcLyrics ?: LyricsKind.NONE
                var lrcUri = existing?.lrcFileUri
                var lrcModifiedMs = existing?.lrcModifiedMs ?: 0L
                when (val lookup = lrcIndex.find(folderPath, fileName)) {
                    SafFolderManager.LrcLookup.Unknown -> Unit
                    SafFolderManager.LrcLookup.Missing -> {
                        lrcKind = LyricsKind.NONE
                        lrcUri = null
                        lrcModifiedMs = 0L
                    }
                    is SafFolderManager.LrcLookup.Found -> {
                        lrcFoundCount++
                        val foundUri = lookup.entry.uri.toString()
                        val unchanged = foundUri == lrcUri && lrcKind != LyricsKind.NONE &&
                            lookup.entry.modifiedMs > 0L && lookup.entry.modifiedMs == lrcModifiedMs
                        if (!unchanged) {
                            val text = safFolderManager.readLrcText(lookup.entry.uri)
                            lrcKind = if (text != null && SafFolderManager.isSyncedLrcContent(text)) {
                                LyricsKind.SYNCED
                            } else {
                                LyricsKind.PLAIN
                            }
                            // Not remembered when it could not be read, so the next scan tries again
                            lrcModifiedMs = if (text != null) lookup.entry.modifiedMs else 0L
                        }
                        lrcUri = foundUri
                    }
                }

                scanned += TrackEntity(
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
                    lrcLyrics = lrcKind,
                    lrcFileUri = lrcUri,
                    lrcModifiedMs = lrcModifiedMs,
                    dateModifiedSec = cursor.getLong(dateModifiedCol)
                )
            }
        }

        trackDao.syncWithScan(scanned)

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
