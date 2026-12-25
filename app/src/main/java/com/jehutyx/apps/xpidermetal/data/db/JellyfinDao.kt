package com.jehutyx.apps.xpidermetal.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.jehutyx.apps.xpidermetal.core.util.SongIdentity
import kotlinx.coroutines.flow.Flow

/** A copy of what the server has, replaced as a whole each time. */
@Entity(tableName = "jellyfin_songs")
data class JellyfinSongEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** One per line. */
    val artists: String,
    val album: String,
    val albumId: String?,
    val trackNumber: Int,
    val durationMs: Long
) {
    fun toIdentity() = SongIdentity(title, artists.split('\n'), album, trackNumber, durationMs)
}

/** Whose songs are in `jellyfin_songs`. A single row, or none before the first time. */
@Entity(tableName = "jellyfin_catalog")
data class JellyfinCatalogEntity(
    @PrimaryKey val id: Int = 0,
    val userId: String,
    val songCount: Int,
    val syncedAtMs: Long
)

@Dao
interface JellyfinDao {
    @Query("SELECT * FROM jellyfin_catalog LIMIT 1")
    fun observeCatalog(): Flow<JellyfinCatalogEntity?>

    @Query("SELECT * FROM jellyfin_songs")
    suspend fun getSongs(): List<JellyfinSongEntity>

    @Insert
    suspend fun insertSongs(songs: List<JellyfinSongEntity>)

    @Insert
    suspend fun insertCatalog(catalog: JellyfinCatalogEntity)

    @Query("DELETE FROM jellyfin_songs")
    suspend fun deleteSongs()

    @Query("DELETE FROM jellyfin_catalog")
    suspend fun deleteCatalog()

    @Query("SELECT * FROM tracks WHERE id < 0")
    suspend fun getRemoteTracks(): List<TrackEntity>

    /** Not `REPLACE`, see [TrackDao.upsertTracks]. */
    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracks(ids: List<Long>)

    @Query("DELETE FROM tracks WHERE id < 0")
    suspend fun deleteRemoteTracks()

    @Query("SELECT DISTINCT trackId FROM playlist_tracks WHERE trackId < 0")
    suspend fun getRemoteTracksInPlaylists(): List<Long>

    /** For signing out: it also takes them out of favorites and playlists. */
    @Transaction
    suspend fun clear() {
        deleteSongs()
        deleteCatalog()
        deleteRemoteTracks()
    }

    /**
     * [tracks] are the same songs, as the library shows them. A song that is no longer in the server
     * stays if the user marked it as a favorite or has it in a playlist: it may come back.
     */
    @Transaction
    suspend fun replace(catalog: JellyfinCatalogEntity, songs: List<JellyfinSongEntity>, tracks: List<TrackEntity>) {
        deleteSongs()
        deleteCatalog()
        insertSongs(songs)
        insertCatalog(catalog)

        val stored = getRemoteTracks().associateBy { it.id }
        val changed = tracks
            .map { it.copy(isFavorite = stored[it.id]?.isFavorite ?: false) }
            .filter { it != stored[it.id] }
        if (changed.isNotEmpty()) upsertTracks(changed)

        val kept = tracks.mapTo(HashSet()) { it.id }.apply { addAll(getRemoteTracksInPlaylists()) }
        stored.values.filter { it.id !in kept && !it.isFavorite }.map { it.id }
            .chunked(900) // below the SQLite bind variable limit
            .forEach { deleteTracks(it) }
    }
}
