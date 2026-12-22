package com.xpidermetal.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.xpidermetal.app.core.model.AudioFormat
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
    val isFavorite: Boolean = false
) {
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

    companion object {
        fun fromDomain(track: Track): TrackEntity = TrackEntity(
            id = track.id,
            contentUri = track.contentUri,
            title = track.title,
            artist = track.artist,
            album = track.album,
            albumId = track.albumId,
            albumArtUri = track.albumArtUri,
            genre = track.genre,
            durationMs = track.durationMs,
            trackNumber = track.trackNumber,
            year = track.year,
            folderPath = track.folderPath,
            fileName = track.fileName,
            format = track.format.name,
            bitrateKbps = track.bitrateKbps,
            sizeBytes = track.sizeBytes,
            dateAddedSec = track.dateAddedSec,
            lyricsStatus = track.lyricsStatus.name,
            lrcFileUri = track.lrcFileUri,
            replayGainTrackDb = track.replayGainTrackDb,
            replayGainAlbumDb = track.replayGainAlbumDb,
            isFavorite = track.isFavorite
        )
    }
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
