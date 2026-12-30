package com.jehutyx.apps.xpidermetal.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.model.LyricsStatus
import com.jehutyx.apps.xpidermetal.data.lyrics.TagNames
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
    val replayGainAlbumDb: Float?,
    val names: TagNames = TagNames()
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<Long>): List<TrackEntity>

    /** Without the songs of Jellyfin, whose ids are negative: a scan must not touch them. */
    @Query("SELECT * FROM tracks WHERE id >= 0")
    suspend fun getLocalTracksOnce(): List<TrackEntity>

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
        val stored = getLocalTracksOnce().associateBy { it.id }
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
        val renamedArtists = HashMap<String, String>()
        for (read in reads) {
            val row = getTrackById(read.trackId) ?: continue
            updateTrack(
                row.copy(
                    embeddedLyrics = read.embeddedLyrics,
                    replayGainTrackDb = read.replayGainTrackDb,
                    replayGainAlbumDb = read.replayGainAlbumDb,
                    tagsReadModifiedSec = read.fileModifiedSec,
                    tagTitle = read.names.title,
                    tagArtist = read.names.artist,
                    tagAlbum = read.names.album,
                    tagYear = read.names.year
                ).withNamesOfTheFile().withDerivedStatus()
            )
            val artist = read.names.artist
            if (artist != null && artist != row.artist) renamedArtists[row.artist] = artist
        }
        // Favorite artists are known by their name
        renamedArtists.forEach { (old, new) -> renameFavoriteArtist(old, new) }
    }

    /** Only when no song has the [oldName] any more. */
    @Query(
        "UPDATE OR IGNORE favorite_artists SET name = :newName " +
            "WHERE name = :oldName AND NOT EXISTS (SELECT 1 FROM tracks WHERE artist = :oldName)"
    )
    suspend fun renameFavoriteArtist(oldName: String, newName: String)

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

    /** The .lrc file is gone, and also the lyrics inside the song if [alsoEmbedded]. */
    @Transaction
    suspend fun forgetLyrics(trackId: Long, alsoEmbedded: Boolean) {
        val row = getTrackById(trackId) ?: return
        updateTrack(
            row.copy(
                lrcLyrics = LyricsKind.NONE,
                lrcFileUri = null,
                lrcModifiedMs = 0L,
                embeddedLyrics = if (alsoEmbedded) LyricsKind.NONE else row.embeddedLyrics
            ).withDerivedStatus()
        )
    }

    /** For a file that Android gave another id. All that is known about the song goes along. */
    @Transaction
    suspend fun changeId(oldId: Long, newId: Long, contentUri: String) {
        val row = getTrackById(oldId) ?: return
        if (getTrackById(newId) == null) {
            upsertTracks(listOf(row.copy(id = newId, contentUri = contentUri)))
        } else if (row.isFavorite) {
            setFavorite(newId, true)
        }
        movePlaylistEntries(oldId, newId)
        moveHistory(oldId, newId)
        moveStats(oldId, newId)
        moveAnalysis(oldId, newId)
        moveMonthlyPlays(oldId, newId)
        moveSleepSongs(oldId, newId)
        moveVis(oldId, newId)
        moveVisComment(oldId, newId)
        moveSkips(oldId, newId)
        deleteTracksByIds(listOf(oldId))
    }

    @Query("UPDATE OR IGNORE playlist_tracks SET trackId = :newId WHERE trackId = :oldId")
    suspend fun movePlaylistEntries(oldId: Long, newId: Long)

    @Query("UPDATE playback_history SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveHistory(oldId: Long, newId: Long)

    @Query("UPDATE OR IGNORE play_stats SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveStats(oldId: Long, newId: Long)

    @Query("UPDATE OR IGNORE track_analysis SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveAnalysis(oldId: Long, newId: Long)

    @Query("UPDATE OR IGNORE monthly_plays SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveMonthlyPlays(oldId: Long, newId: Long)

    @Query("UPDATE sleep_songs SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveSleepSongs(oldId: Long, newId: Long)

    @Query("UPDATE OR IGNORE vis_songs SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveVis(oldId: Long, newId: Long)

    @Query("UPDATE OR IGNORE vis_comments SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveVisComment(oldId: Long, newId: Long)

    @Query("UPDATE OR IGNORE song_skips SET trackId = :newId WHERE trackId = :oldId")
    suspend fun moveSkips(oldId: Long, newId: Long)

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
        ORDER BY p.id = ${PlaylistEntity.GAMES_ID} DESC, p.createdAtMs DESC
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

    @Query("DELETE FROM playlists WHERE id = :playlistId AND id != ${PlaylistEntity.GAMES_ID}")
    suspend fun deletePlaylist(playlistId: Long)

    /** Returns -1 if it was there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(playlist: PlaylistEntity): Long

    @Query("SELECT trackId FROM game_records GROUP BY trackId ORDER BY MIN(playedAtMs)")
    suspend fun getFinishedInGame(): List<Long>

    @Query("SELECT id FROM tracks WHERE id IN (:ids)")
    suspend fun getKnown(ids: List<Long>): List<Long>

    /**
     * Puts a song that is played in Metal Hero in its playlist, once. The first time, also those that were finished
     * or begun before, which are [earlier]. What the user takes out only comes back when it is played again.
     */
    @Transaction
    suspend fun addPlayedInGame(trackId: Long, earlier: List<Long>) {
        val isNew = insertIfMissing(PlaylistEntity.ofGames()) != -1L
        val songs = if (isNew) (getFinishedInGame() + earlier + trackId).distinct() else listOf(trackId)
        // Some may have been deleted since then
        val known = getKnown(songs).toSet()
        songs.filter { it in known }.forEach { addTrackToPlaylist(PlaylistEntity.GAMES_ID, it) }
    }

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

    @Transaction
    suspend fun createPlaylist(name: String, trackIds: List<Long>): Long {
        val playlistId = insertPlaylist(PlaylistEntity(name = name))
        trackIds.distinct().forEachIndexed { index, trackId -> insertCrossRef(PlaylistTrackCrossRef(playlistId, trackId, index)) }
        return playlistId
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

    @Query("SELECT * FROM playback_history")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Insert
    suspend fun addPlays(entries: List<HistoryEntity>)

    @Query("SELECT DISTINCT trackId FROM playback_history WHERE playedAtMs >= :sinceMs")
    suspend fun getTrackIdsPlayedSince(sinceMs: Long): List<Long>

    @Insert
    suspend fun recordPlay(entry: HistoryEntity)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()
}

@Dao
interface PlayStatsDao {
    @Query("SELECT * FROM play_stats")
    fun observeAll(): Flow<List<PlayStatEntity>>

    @Query("UPDATE play_stats SET playCount = playCount + 1, lastPlayedAtMs = :nowMs WHERE trackId = :trackId")
    suspend fun increment(trackId: Long, nowMs: Long): Int

    @Insert
    suspend fun insert(stat: PlayStatEntity)

    @Transaction
    suspend fun countPlay(trackId: Long, nowMs: Long) {
        if (increment(trackId, nowMs) == 0) insert(PlayStatEntity(trackId, 1, nowMs))
        val month = MonthlyPlaysEntity.monthOf(nowMs)
        if (incrementMonth(month, trackId) == 0) saveMonths(listOf(MonthlyPlaysEntity(month, trackId, 1)))
    }

    @Upsert
    suspend fun saveStats(stats: List<PlayStatEntity>)

    @Query("UPDATE monthly_plays SET playCount = playCount + 1 WHERE month = :month AND trackId = :trackId")
    suspend fun incrementMonth(month: String, trackId: Long): Int

    @Upsert
    suspend fun saveMonths(plays: List<MonthlyPlaysEntity>)

    @Query("SELECT * FROM monthly_plays WHERE month = :month")
    fun observeMonth(month: String): Flow<List<MonthlyPlaysEntity>>

    /** Those with something in them. */
    @Query("SELECT DISTINCT month FROM monthly_plays ORDER BY month")
    fun observeMonths(): Flow<List<String>>

    @Query("SELECT * FROM monthly_plays")
    suspend fun getAllMonths(): List<MonthlyPlaysEntity>
}

@Dao
interface SleepDao {
    @Query("SELECT * FROM sleep_sessions ORDER BY startedAtMs DESC")
    fun observeSessions(): Flow<List<SleepSessionEntity>>

    @Query("SELECT * FROM sleep_songs")
    fun observeSongs(): Flow<List<SleepSongEntity>>

    @Upsert
    suspend fun saveSession(session: SleepSessionEntity)

    @Upsert
    suspend fun addSong(song: SleepSongEntity)

    @Upsert
    suspend fun addSongs(songs: List<SleepSongEntity>)

    @Transaction
    suspend fun clear() {
        clearSessions()
        clearSongs()
    }

    @Query("DELETE FROM sleep_sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM sleep_songs")
    suspend fun clearSongs()
}

@Dao
interface TrackAnalysisDao {
    @Query("SELECT * FROM track_analysis")
    fun observeAll(): Flow<List<TrackAnalysisEntity>>

    @Query("SELECT * FROM track_analysis WHERE trackId = :trackId")
    suspend fun get(trackId: Long): TrackAnalysisEntity?

    @Upsert
    suspend fun save(analysis: TrackAnalysisEntity)
}

/** Favorite songs are in `tracks`; albums and artists have no table of their own. */
@Dao
interface CollectionFavoritesDao {
    @Query("SELECT * FROM favorite_albums")
    fun observeAlbums(): Flow<List<FavoriteAlbumEntity>>

    @Query("SELECT * FROM favorite_artists")
    fun observeArtists(): Flow<List<FavoriteArtistEntity>>

    @Upsert
    suspend fun addAlbum(album: FavoriteAlbumEntity)

    @Query("DELETE FROM favorite_albums WHERE albumId = :albumId OR (name = :name COLLATE NOCASE AND artist = :artist COLLATE NOCASE)")
    suspend fun removeAlbum(albumId: Long, name: String, artist: String)

    @Upsert
    suspend fun addArtist(artist: FavoriteArtistEntity)

    @Query("DELETE FROM favorite_artists WHERE name = :name")
    suspend fun removeArtist(name: String)
}

@Dao
interface VisDao {
    @Query("SELECT * FROM vis_songs ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<VisSongEntity>>

    /** One that is already there keeps its date. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(songs: List<VisSongEntity>)

    @Query("DELETE FROM vis_songs WHERE trackId IN (:trackIds)")
    suspend fun remove(trackIds: List<Long>)

    @Query("SELECT * FROM vis_comments")
    fun observeComments(): Flow<List<VisCommentEntity>>

    @Upsert
    suspend fun saveComments(comments: List<VisCommentEntity>)

    @Query("DELETE FROM vis_comments WHERE trackId = :trackId")
    suspend fun removeComment(trackId: Long)
}

@Dao
interface SongSkipDao {
    @Query("SELECT * FROM song_skips ORDER BY skipCount DESC, lastSkippedAtMs DESC")
    fun observeAll(): Flow<List<SongSkipEntity>>

    @Transaction
    suspend fun count(trackId: Long, nowMs: Long) {
        addIfNew(SongSkipEntity(trackId, skipCount = 0, streak = 0, lastSkippedAtMs = nowMs))
        addOne(trackId, nowMs)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addIfNew(song: SongSkipEntity)

    @Query("UPDATE song_skips SET skipCount = skipCount + 1, streak = streak + 1, lastSkippedAtMs = :nowMs WHERE trackId = :trackId")
    suspend fun addOne(trackId: Long, nowMs: Long)

    /** Not of those that are kept, so that they can still be decided about again. */
    @Query("UPDATE song_skips SET streak = 0 WHERE trackId = :trackId AND isKept = 0")
    suspend fun endStreak(trackId: Long)

    @Query("UPDATE song_skips SET isKept = :isKept WHERE trackId IN (:trackIds)")
    suspend fun setKept(trackIds: List<Long>, isKept: Boolean)

    @Query("DELETE FROM song_skips WHERE trackId IN (:trackIds)")
    suspend fun remove(trackIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(songs: List<SongSkipEntity>)
}

@Dao
interface YouTubeDownloadDao {
    @Query("SELECT * FROM youtube_downloads ORDER BY downloadedAtMs DESC")
    fun observeAll(): Flow<List<YouTubeDownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(downloads: List<YouTubeDownloadEntity>)

    @Query("DELETE FROM youtube_downloads")
    suspend fun clear()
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

@Dao
interface GameRecordDao {
    @Query("SELECT * FROM game_records ORDER BY playedAtMs DESC")
    fun observeGames(): Flow<List<GameRecordEntity>>

    @Query("SELECT * FROM game_records WHERE trackId = :trackId AND level = :level")
    suspend fun getGame(trackId: Long, level: String): GameRecordEntity?

    @Upsert
    suspend fun putGame(record: GameRecordEntity)

    @Query("SELECT * FROM puzzle_records ORDER BY playedAtMs DESC")
    fun observePuzzles(): Flow<List<PuzzleRecordEntity>>

    @Query("SELECT * FROM puzzle_records WHERE albumId = :albumId AND size = :size")
    suspend fun getPuzzle(albumId: Long, size: Int): PuzzleRecordEntity?

    @Upsert
    suspend fun putPuzzle(record: PuzzleRecordEntity)

    /** Keeps the best of [record] and of what was there, which is returned. */
    @Transaction
    suspend fun saveGame(record: GameRecordEntity): GameRecordEntity? {
        val before = getGame(record.trackId, record.level)
        putGame(record.bestWith(before))
        return before
    }

    /** As [saveGame]. */
    @Transaction
    suspend fun savePuzzle(record: PuzzleRecordEntity): PuzzleRecordEntity? {
        val before = getPuzzle(record.albumId, record.size)
        putPuzzle(record.bestWith(before))
        return before
    }
}
