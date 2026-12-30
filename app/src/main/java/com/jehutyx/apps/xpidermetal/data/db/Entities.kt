package com.jehutyx.apps.xpidermetal.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.data.tags.CoverVersions
import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.model.LyricsStatus
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import com.jehutyx.apps.xpidermetal.core.model.Track
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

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
    @ColumnInfo(defaultValue = "-1") val tagsReadModifiedSec: Long = -1L,
    /** What the file says when it is better than what Android says, see [withNamesOfTheFile]. */
    val tagTitle: String? = null,
    val tagArtist: String? = null,
    val tagAlbum: String? = null,
    val tagYear: Int? = null
) {
    fun withDerivedStatus(): TrackEntity =
        copy(lyricsStatus = LyricsStatus.of(lrcLyrics, embeddedLyrics).name)

    fun withNamesOfTheFile(): TrackEntity = copy(
        title = tagTitle ?: title,
        artist = tagArtist ?: artist,
        album = tagAlbum ?: album,
        year = tagYear ?: year
    )

    /** What a scan can't know: user data, and tags that are read separately from the scan. */
    fun keepingLocalDataOf(stored: TrackEntity?): TrackEntity {
        if (stored == null) return withDerivedStatus()
        // Of an older version of the file otherwise
        val hasNames = stored.tagsReadModifiedSec == dateModifiedSec
        return copy(
            tagTitle = stored.tagTitle.takeIf { hasNames },
            tagArtist = stored.tagArtist.takeIf { hasNames },
            tagAlbum = stored.tagAlbum.takeIf { hasNames },
            tagYear = stored.tagYear.takeIf { hasNames },
            isFavorite = stored.isFavorite,
            embeddedLyrics = stored.embeddedLyrics,
            replayGainTrackDb = stored.replayGainTrackDb,
            replayGainAlbumDb = stored.replayGainAlbumDb,
            tagsReadModifiedSec = stored.tagsReadModifiedSec
        ).withNamesOfTheFile().withDerivedStatus()
    }

    fun toDomain(): Track = Track(
        id = id,
        contentUri = contentUri,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        albumArtUri = CoverVersions.addressOf(albumArtUri, albumId),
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
) {
    companion object {
        /** The one with the songs that were played in Metal Hero. It can't be deleted. No other one gets a negative id. */
        const val GAMES_ID = -100L

        /** The same one in all phones: the backups tell the playlists apart by their moment. */
        const val GAMES_CREATED_MS = 1L

        fun ofGames() = PlaylistEntity(GAMES_ID, "Xpider Metal Hero", GAMES_CREATED_MS)
    }
}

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

/** Unlike the history, it is not emptied by the user and only has songs that were really listened to. */
@Entity(tableName = "play_stats")
data class PlayStatEntity(
    @PrimaryKey val trackId: Long,
    val playCount: Int,
    val lastPlayedAtMs: Long
)

/** Like [PlayStatEntity], for each month. */
@Entity(tableName = "monthly_plays", primaryKeys = ["month", "trackId"], indices = [Index(value = ["trackId"])])
data class MonthlyPlaysEntity(
    /** Such as 2026-12, where the phone was then. */
    val month: String,
    val trackId: Long,
    val playCount: Int
) {
    companion object {
        fun monthOf(timeMs: Long): String =
            YearMonth.from(Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault())).toString()
    }
}

/** One time that the sleep timer was used. See [com.jehutyx.apps.xpidermetal.core.model.SleepSession]. */
@Entity(tableName = "sleep_sessions")
data class SleepSessionEntity(
    @PrimaryKey val startedAtMs: Long,
    val endedAtMs: Long,
    val listenedMs: Long,
    val plannedMs: Long,
    val plannedTracks: Int,
    val finishesSong: Boolean,
    val isComplete: Boolean
)

@Entity(tableName = "sleep_songs", primaryKeys = ["sessionMs", "position"], indices = [Index(value = ["trackId"])])
data class SleepSongEntity(
    /** When its [SleepSessionEntity] started. */
    val sessionMs: Long,
    val position: Int,
    val trackId: Long
)

/** One of the Very Important Songs: those that mean something to the user, beyond liking them. */
@Entity(tableName = "vis_songs")
data class VisSongEntity(
    @PrimaryKey val trackId: Long,
    val addedAtMs: Long = System.currentTimeMillis()
)

/** What a song means to the user, in their words. It stays if the song is no longer a Very Important one, in case it is again. */
@Entity(tableName = "vis_comments")
data class VisCommentEntity(
    @PrimaryKey val trackId: Long,
    val text: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * How many times a song was skipped at its beginning, and how many of them in a row since it was last heard. With [isKept] the user already decided that it stays.
 */
@Entity(tableName = "song_skips")
data class SongSkipEntity(
    @PrimaryKey val trackId: Long,
    val skipCount: Int,
    val streak: Int,
    val lastSkippedAtMs: Long,
    val isKept: Boolean = false
)

/** Something that was saved from YouTube. The file may no longer be there. */
@Entity(tableName = "youtube_downloads", primaryKeys = ["videoId", "isVideo", "downloadedAtMs"])
data class YouTubeDownloadEntity(
    val videoId: String,
    val isVideo: Boolean,
    val downloadedAtMs: Long,
    val title: String,
    val channel: String,
    /** The lines of the picture for a video, and the kbps for a sound. 0 if unknown. */
    val quality: Int,
    val sizeBytes: Long
)

/** What was measured of a song, see [com.jehutyx.apps.xpidermetal.core.audio.SongFeatures]. Without [energy] it could not be read. */
@Entity(tableName = "track_analysis")
data class TrackAnalysisEntity(
    @PrimaryKey val trackId: Long,
    /** Of the song that was measured: with another one it is no longer the same file. */
    val durationMs: Long,
    val bpm: Float?,
    val energy: Float?,
    val brightness: Float,
    val audibleStartMs: Long,
    val audibleEndMs: Long,
    val introBpm: Float?,
    val introBeatMs: Float,
    val introConfidence: Float,
    val outroBpm: Float?,
    val outroBeatMs: Float,
    val outroConfidence: Float
)

/** The id of an album can change when its files move, so its name also identifies it. */
@Entity(tableName = "favorite_albums")
data class FavoriteAlbumEntity(
    @PrimaryKey val albumId: Long,
    val name: String,
    val artist: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorite_artists")
data class FavoriteArtistEntity(
    @PrimaryKey val name: String,
    val addedAtMs: Long = System.currentTimeMillis()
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

/** The best of a song in each level of the game. Each number can be of another time that it was played. */
@Entity(tableName = "game_records", primaryKeys = ["trackId", "level"])
data class GameRecordEntity(
    val trackId: Long,
    /** The name of its GameLevel, and of its GameInstrument if it is not the whole song. */
    val level: String,
    val score: Long,
    /** From 0 to 1. */
    val accuracy: Float,
    val bestCombo: Int,
    val playedAtMs: Long
) {
    fun bestWith(other: GameRecordEntity?): GameRecordEntity = if (other == null) this else copy(
        score = maxOf(score, other.score),
        accuracy = maxOf(accuracy, other.accuracy),
        bestCombo = maxOf(bestCombo, other.bestCombo),
        playedAtMs = maxOf(playedAtMs, other.playedAtMs)
    )
}

/** The best of a cover in each size of the puzzle. The names tell which album it was, because its id is another one in another phone. */
@Entity(tableName = "puzzle_records", primaryKeys = ["albumId", "size"])
data class PuzzleRecordEntity(
    val albumId: Long,
    val size: Int,
    val album: String,
    val artist: String,
    val timeMs: Long,
    val moves: Int,
    val playedAtMs: Long
) {
    fun bestWith(other: PuzzleRecordEntity?): PuzzleRecordEntity = if (other == null) this else copy(
        timeMs = minOf(timeMs, other.timeMs),
        moves = minOf(moves, other.moves),
        playedAtMs = maxOf(playedAtMs, other.playedAtMs)
    )
}
