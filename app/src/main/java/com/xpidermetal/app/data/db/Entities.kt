package com.xpidermetal.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.xpidermetal.app.core.model.AudioFormat
import com.xpidermetal.app.core.model.LyricsKind
import com.xpidermetal.app.core.model.LyricsStatus
import com.xpidermetal.app.core.model.SafFolder
import com.xpidermetal.app.core.model.Track

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["artist"]),
        Index(value = ["genre"]),
        Index(value = ["folderPath"]),
        Index(value = ["lyricsStatus"])
    ]
)
data class TrackEntity(
    @PrimaryKey val id: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: String?,
    val genre: String,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val folderPath: String,
    val fileName: String,
    val format: String,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val lyricsStatus: String = LyricsStatus.NONE.name,
    val lrcFileUri: String? = null,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val isFavorite: Boolean = false,
    /** [lyricsStatus] is always derived from these two, see [withDerivedStatus]. */
    @ColumnInfo(defaultValue = "NONE") val lrcLyrics: LyricsKind = LyricsKind.NONE,
    @ColumnInfo(defaultValue = "NONE") val embeddedLyrics: LyricsKind = LyricsKind.NONE,
    @ColumnInfo(defaultValue = "0") val lrcModifiedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val dateModifiedSec: Long = 0L,
    /** Value of [dateModifiedSec] when the embedded tags were last read; they differ when a read is due. */
    @ColumnInfo(defaultValue = "-1") val tagsReadModifiedSec: Long = -1L
) {
    fun withDerivedStatus(): TrackEntity =
        copy(lyricsStatus = LyricsStatus.of(lrcLyrics, embeddedLyrics).name)

    /** What a scan can't know: user data, and tags that are read separately from the scan. */
    fun keepingLocalDataOf(stored: TrackEntity?): TrackEntity {
        if (stored == null) return withDerivedStatus()
        return copy(
            isFavorite = stored.isFavorite,
            embeddedLyrics = stored.embeddedLyrics,
            replayGainTrackDb = stored.replayGainTrackDb,
            replayGainAlbumDb = stored.replayGainAlbumDb,
            tagsReadModifiedSec = stored.tagsReadModifiedSec
        ).withDerivedStatus()
    }

    fun toDomain(): Track = Track(
        id = id,
        contentUri = contentUri,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        albumArtUri = albumArtUri,
        genre = genre,
        durationMs = durationMs,
        trackNumber = trackNumber,
        year = year,
        folderPath = folderPath,
        fileName = fileName,
        format = runCatching { AudioFormat.valueOf(format) }.getOrDefault(AudioFormat.UNKNOWN),
        bitrateKbps = bitrateKbps,
        sizeBytes = sizeBytes,
        dateAddedSec = dateAddedSec,
        lyricsStatus = runCatching { LyricsStatus.valueOf(lyricsStatus) }.getOrDefault(LyricsStatus.NONE),
        lrcFileUri = lrcFileUri,
        replayGainTrackDb = replayGainTrackDb,
        replayGainAlbumDb = replayGainAlbumDb,
        isFavorite = isFavorite
    )
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["trackId"])]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int
)

@Entity(
    tableName = "playback_history",
    indices = [Index(value = ["playedAtMs"]), Index(value = ["trackId"])]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: Long,
    val playedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "saf_folders")
data class SafFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val relativePathHint: String,
    val addedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): SafFolder = SafFolder(
        treeUri = treeUri,
        displayName = displayName,
        relativePathHint = relativePathHint,
        addedAtMs = addedAtMs
    )
}
