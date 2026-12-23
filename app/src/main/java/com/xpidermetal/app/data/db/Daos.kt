package com.xpidermetal.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.xpidermetal.app.core.model.LyricsKind
import com.xpidermetal.app.core.model.LyricsStatus
import kotlinx.coroutines.flow.Flow

data class PlaylistWithCountRow(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val trackCount: Int
)

/** Result of reading the tags inside one audio file. */
data class TagRead(
    val trackId: Long,
    val fileModifiedSec: Long,
    val embeddedLyrics: LyricsKind,
    val replayGainTrackDb: Float?,
    val replayGainAlbumDb: Float?
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE albumId = :albumId ORDER BY trackNumber ASC, title COLLATE NOCASE ASC")
    fun observeTracksByAlbum(albumId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE artist = :artist ORDER BY album COLLATE NOCASE ASC, trackNumber ASC")
    fun observeTracksByArtist(artist: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE genre = :genre ORDER BY artist COLLATE NOCASE ASC, album COLLATE NOCASE ASC, trackNumber ASC")
    fun observeTracksByGenre(genre: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE folderPath = :folderPath ORDER BY fileName COLLATE NOCASE ASC")
    fun observeTracksByFolder(folderPath: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: Long): TrackEntity?

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT id FROM tracks")
    suspend fun getAllTrackIds(): List<Long>

    /**
     * Must stay a real upsert: `INSERT OR REPLACE` deletes the old row first, and that delete
     * cascades into `playlist_tracks`, emptying every playlist.
     */
    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<Long>)

    /**
     * Makes the table match [scanned], only deleting the rows of files that no longer exist.
     *
     * An empty scan is ignored: MediaStore also returns nothing while it is being rebuilt or
     * the storage is not mounted, and deleting everything would take favorites and playlists along.
     */
    @Transaction
    suspend fun syncWithScan(scanned: List<TrackEntity>) {
        if (scanned.isEmpty()) return
        val stored = getAllTracksOnce().associateBy { it.id }
        val changed = scanned
            .map { it.keepingLocalDataOf(stored[it.id]) }
            .filter { it != stored[it.id] }
        if (changed.isNotEmpty()) upsertTracks(changed)

        val activeIds = scanned.mapTo(HashSet()) { it.id }
        stored.keys
            .filter { it !in activeIds }
            .chunked(900) // below the SQLite bind variable limit
            .forEach { deleteTracksByIds(it) }
    }

    @Query("SELECT * FROM tracks WHERE tagsReadModifiedSec != dateModifiedSec")
    suspend fun getTracksWithUnreadTags(): List<TrackEntity>

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Transaction
    suspend fun applyTagReads(reads: List<TagRead>) {
        for (read in reads) {
            val row = getTrackById(read.trackId) ?: continue
            updateTrack(
                row.copy(
                    embeddedLyrics = read.embeddedLyrics,
                    replayGainTrackDb = read.replayGainTrackDb,
                    replayGainAlbumDb = read.replayGainAlbumDb,
                    tagsReadModifiedSec = read.fileModifiedSec
                ).withDerivedStatus()
            )
        }
    }

    /** Null arguments leave that half as it was. */
    @Transaction
    suspend fun updateLyrics(trackId: Long, lrc: LyricsKind?, lrcUri: String?, embedded: LyricsKind?): LyricsStatus? {
        val row = getTrackById(trackId) ?: return null
        val updated = row.copy(
            lrcLyrics = lrc ?: row.lrcLyrics,
            lrcFileUri = lrcUri ?: row.lrcFileUri,
            embeddedLyrics = embedded ?: row.embeddedLyrics
        ).withDerivedStatus()
        updateTrack(updated)
        return LyricsStatus.valueOf(updated.lyricsStatus)
    }

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: Long, favorite: Boolean)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.createdAtMs, COUNT(pt.trackId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.createdAtMs DESC
        """
    )
    fun observePlaylists(): Flow<List<PlaylistWithCountRow>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observeTracksInPlaylist(playlistId: Long): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    suspend fun getTracksInPlaylistOnce(playlistId: Long): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(ref: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Transaction
    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val nextPos = getMaxPosition(playlistId) + 1
        insertCrossRef(PlaylistTrackCrossRef(playlistId, trackId, nextPos))
    }
}

@Dao
interface HistoryDao {
    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN (
            SELECT trackId, MAX(playedAtMs) AS lastPlayed
            FROM playback_history
            GROUP BY trackId
        ) h ON t.id = h.trackId
        ORDER BY h.lastPlayed DESC
        LIMIT :limit
        """
    )
    fun observeRecentTracks(limit: Int = 100): Flow<List<TrackEntity>>

    @Query("SELECT DISTINCT trackId FROM playback_history WHERE playedAtMs >= :sinceMs")
    suspend fun getTrackIdsPlayedSince(sinceMs: Long): List<Long>

    @Insert
    suspend fun recordPlay(entry: HistoryEntity)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()
}

@Dao
interface SafFolderDao {
    @Query("SELECT * FROM saf_folders ORDER BY addedAtMs DESC")
    fun observeFolders(): Flow<List<SafFolderEntity>>

    @Query("SELECT * FROM saf_folders")
    suspend fun getFoldersOnce(): List<SafFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: SafFolderEntity)

    @Query("DELETE FROM saf_folders WHERE treeUri = :treeUri")
    suspend fun deleteFolder(treeUri: String)
}
