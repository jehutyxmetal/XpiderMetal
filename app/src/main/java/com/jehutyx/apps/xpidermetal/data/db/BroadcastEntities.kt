package com.jehutyx.apps.xpidermetal.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A radio station that was played, marked as favorite or added by the user. The rest are only in the directory. */
@Entity(tableName = "radio_stations")
data class RadioStationEntity(
    /** That of the directory, or one made here for those that the user adds. */
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val coverUrl: String? = null,
    /** Separated by commas. */
    val tags: String = "",
    val country: String = "",
    /** Two capital letters, or empty. */
    val countryCode: String = "",
    val codec: String = "",
    /** 0 if unknown. */
    val bitrateKbps: Int = 0,
    val isHls: Boolean = false,
    val isOwn: Boolean = false,
    val isFavorite: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "podcasts")
data class PodcastEntity(
    @PrimaryKey val feedUrl: String,
    val title: String,
    val author: String = "",
    val coverUrl: String? = null,
    val description: String = "",
    val isSubscribed: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis(),
    val refreshedAtMs: Long = 0L
)

@Entity(tableName = "podcast_episodes", indices = [Index(value = ["feedUrl"])])
data class PodcastEpisodeEntity(
    /** Always the same for an episode of a feed. */
    @PrimaryKey val id: String,
    val feedUrl: String,
    val title: String,
    val description: String = "",
    val audioUrl: String,
    val coverUrl: String? = null,
    /** 0 if unknown. */
    val publishedAtMs: Long = 0L,
    /** 0 if unknown. */
    val durationMs: Long = 0L,
    /** Where it was left. */
    val positionMs: Long = 0L,
    /** Heard until its end. */
    val isPlayed: Boolean = false,
    /** The download, if there is one. */
    val filePath: String? = null
)

/** An episode with what it takes from its podcast. */
data class EpisodeRow(
    @Embedded val episode: PodcastEpisodeEntity,
    val podcastTitle: String,
    val podcastCoverUrl: String?
) {
    val coverUrl: String? get() = episode.coverUrl ?: podcastCoverUrl
}

/** One time that a station or an episode was heard. It has nothing to do with the history of the music. */
@Entity(tableName = "broadcast_history", indices = [Index(value = ["lastAtMs"])])
data class BroadcastHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** That of the station or of the episode. */
    val itemId: String,
    val isPodcast: Boolean,
    val title: String,
    /** The country of the station, or the podcast. */
    val subtitle: String,
    val coverUrl: String?,
    val startedAtMs: Long,
    val lastAtMs: Long,
    val listenedMs: Long
)

/** A song that a station said that it was playing. */
@Entity(tableName = "broadcast_songs", indices = [Index(value = ["historyId"])])
data class BroadcastSongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val historyId: Long,
    val title: String,
    val heardAtMs: Long
)

data class BroadcastHistoryRow(
    @Embedded val entry: BroadcastHistoryEntity,
    /** Of the episode. Null for a station. */
    val positionMs: Long?,
    val durationMs: Long?,
    val isPlayed: Boolean?
)

@Dao
interface RadioDao {
    @Query("SELECT * FROM radio_stations WHERE isFavorite = 1 ORDER BY name COLLATE NOCASE")
    fun observeFavorites(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE isOwn = 1 ORDER BY addedAtMs DESC")
    fun observeOwn(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE id = :id")
    fun observe(id: String): Flow<RadioStationEntity?>

    @Query("SELECT * FROM radio_stations WHERE id = :id")
    suspend fun get(id: String): RadioStationEntity?

    @Query("SELECT * FROM radio_stations")
    suspend fun getAll(): List<RadioStationEntity>

    @Upsert
    suspend fun put(station: RadioStationEntity)

    @Query("UPDATE radio_stations SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("DELETE FROM radio_stations WHERE id = :id")
    suspend fun delete(id: String)

    /** With what the directory says now, and what the user did with it. */
    @Transaction
    suspend fun keep(station: RadioStationEntity): RadioStationEntity {
        val stored = get(station.id)
        val merged = if (stored == null) station
        else station.copy(isFavorite = stored.isFavorite, isOwn = stored.isOwn, addedAtMs = stored.addedAtMs)
        put(merged)
        return merged
    }
}

@Dao
interface PodcastDao {
    @Query("SELECT * FROM podcasts WHERE isSubscribed = 1 ORDER BY title COLLATE NOCASE")
    fun observeSubscribed(): Flow<List<PodcastEntity>>

    @Query("SELECT * FROM podcasts WHERE isSubscribed = 1")
    suspend fun getSubscribed(): List<PodcastEntity>

    @Query("SELECT * FROM podcasts WHERE feedUrl = :feedUrl")
    fun observe(feedUrl: String): Flow<PodcastEntity?>

    @Query("SELECT * FROM podcasts WHERE feedUrl = :feedUrl")
    suspend fun get(feedUrl: String): PodcastEntity?

    @Upsert
    suspend fun put(podcast: PodcastEntity)

    @Query("UPDATE podcasts SET isSubscribed = :isSubscribed WHERE feedUrl = :feedUrl")
    suspend fun setSubscribed(feedUrl: String, isSubscribed: Boolean)

    @Query("SELECT * FROM podcast_episodes WHERE feedUrl = :feedUrl ORDER BY publishedAtMs DESC")
    fun observeEpisodes(feedUrl: String): Flow<List<PodcastEpisodeEntity>>

    @Query("SELECT * FROM podcast_episodes WHERE feedUrl = :feedUrl")
    suspend fun getEpisodes(feedUrl: String): List<PodcastEpisodeEntity>

    @Query("$ROW WHERE e.id = :id")
    fun observeEpisode(id: String): Flow<EpisodeRow?>

    @Query("$ROW WHERE e.id = :id")
    suspend fun getEpisode(id: String): EpisodeRow?

    /** The last one of each podcast that the user follows. */
    @Query(
        "$ROW WHERE p.isSubscribed = 1 AND e.id = (SELECT l.id FROM podcast_episodes l WHERE l.feedUrl = p.feedUrl " +
            "ORDER BY l.publishedAtMs DESC, l.id LIMIT 1) ORDER BY e.publishedAtMs DESC"
    )
    fun observeLatest(): Flow<List<EpisodeRow>>

    @Query("$ROW WHERE e.filePath IS NOT NULL ORDER BY e.publishedAtMs DESC")
    fun observeDownloaded(): Flow<List<EpisodeRow>>

    @Query("SELECT * FROM podcast_episodes WHERE positionMs > 0 OR isPlayed = 1")
    suspend fun getStarted(): List<PodcastEpisodeEntity>

    @Upsert
    suspend fun putEpisodes(episodes: List<PodcastEpisodeEntity>)

    @Query("UPDATE podcast_episodes SET positionMs = :positionMs, isPlayed = :isPlayed WHERE id = :id")
    suspend fun setPlace(id: String, positionMs: Long, isPlayed: Boolean)

    @Query("UPDATE podcast_episodes SET durationMs = :durationMs WHERE id = :id")
    suspend fun setDuration(id: String, durationMs: Long)

    @Query("UPDATE podcast_episodes SET filePath = :filePath WHERE id = :id")
    suspend fun setFile(id: String, filePath: String?)

    /** The feed as it is now, with what the user did with it and its episodes. Those that left the feed stay. */
    @Transaction
    suspend fun saveFeed(podcast: PodcastEntity, episodes: List<PodcastEpisodeEntity>) {
        val stored = get(podcast.feedUrl)
        put(if (stored == null) podcast else podcast.copy(isSubscribed = stored.isSubscribed, addedAtMs = stored.addedAtMs))
        val known = getEpisodes(podcast.feedUrl).associateBy { it.id }
        putEpisodes(
            episodes.map { new ->
                val old = known[new.id] ?: return@map new
                new.copy(
                    positionMs = old.positionMs, isPlayed = old.isPlayed, filePath = old.filePath,
                    durationMs = new.durationMs.takeIf { it > 0L } ?: old.durationMs
                )
            }
        )
    }

    /** What was only looked at: it can be read again from its feed. */
    @Transaction
    suspend fun forgetUnused(beforeMs: Long) {
        deleteUnusedEpisodes(beforeMs)
        deleteEmptyPodcasts(beforeMs)
    }

    @Query(
        "DELETE FROM podcast_episodes WHERE positionMs = 0 AND isPlayed = 0 AND filePath IS NULL " +
            "AND id NOT IN (SELECT itemId FROM broadcast_history) " +
            "AND feedUrl IN (SELECT feedUrl FROM podcasts WHERE isSubscribed = 0 AND refreshedAtMs < :beforeMs)"
    )
    suspend fun deleteUnusedEpisodes(beforeMs: Long)

    @Query(
        "DELETE FROM podcasts WHERE isSubscribed = 0 AND refreshedAtMs < :beforeMs " +
            "AND feedUrl NOT IN (SELECT feedUrl FROM podcast_episodes)"
    )
    suspend fun deleteEmptyPodcasts(beforeMs: Long)

    private companion object {
        const val ROW = "SELECT e.*, p.title AS podcastTitle, p.coverUrl AS podcastCoverUrl " +
            "FROM podcast_episodes e INNER JOIN podcasts p ON p.feedUrl = e.feedUrl"
    }
}

@Dao
interface BroadcastHistoryDao {
    @Query(
        "SELECT h.*, e.positionMs AS positionMs, e.durationMs AS durationMs, e.isPlayed AS isPlayed FROM broadcast_history h " +
            "LEFT JOIN podcast_episodes e ON h.isPodcast = 1 AND e.id = h.itemId WHERE h.isPodcast = :isPodcast ORDER BY h.lastAtMs DESC"
    )
    fun observe(isPodcast: Boolean): Flow<List<BroadcastHistoryRow>>

    @Query("SELECT * FROM broadcast_history ORDER BY lastAtMs DESC LIMIT 1")
    fun observeLast(): Flow<BroadcastHistoryEntity?>

    @Query("SELECT * FROM broadcast_history ORDER BY lastAtMs DESC LIMIT 1")
    suspend fun getLast(): BroadcastHistoryEntity?

    @Query("SELECT * FROM broadcast_history")
    suspend fun getAll(): List<BroadcastHistoryEntity>

    @Query("SELECT * FROM broadcast_songs ORDER BY heardAtMs DESC")
    fun observeSongs(): Flow<List<BroadcastSongEntity>>

    /** The last ones that were heard on a station, each one once. */
    @Query(
        "SELECT s.id, s.historyId, s.title, MAX(s.heardAtMs) AS heardAtMs FROM broadcast_songs s INNER JOIN broadcast_history h " +
            "ON h.id = s.historyId WHERE h.itemId = :itemId AND h.isPodcast = 0 GROUP BY s.title ORDER BY heardAtMs DESC LIMIT 50"
    )
    fun observeSongsOf(itemId: String): Flow<List<BroadcastSongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(entry: BroadcastHistoryEntity): Long

    @Query("UPDATE broadcast_history SET lastAtMs = :lastAtMs, listenedMs = listenedMs + :moreMs WHERE id = :id")
    suspend fun listen(id: Long, lastAtMs: Long, moreMs: Long)

    @Query("SELECT title FROM broadcast_songs WHERE historyId = :historyId ORDER BY heardAtMs DESC LIMIT 1")
    suspend fun getLastSong(historyId: Long): String?

    @Insert
    suspend fun addSong(song: BroadcastSongEntity)

    @Transaction
    suspend fun delete(id: Long) {
        deleteSongs(id)
        deleteEntry(id)
    }

    @Transaction
    suspend fun clear(isPodcast: Boolean) {
        clearEntries(isPodcast)
        deleteLostSongs()
    }

    @Query("DELETE FROM broadcast_songs WHERE historyId = :historyId")
    suspend fun deleteSongs(historyId: Long)

    @Query("DELETE FROM broadcast_history WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM broadcast_history WHERE isPodcast = :isPodcast")
    suspend fun clearEntries(isPodcast: Boolean)

    @Query("DELETE FROM broadcast_songs WHERE historyId NOT IN (SELECT id FROM broadcast_history)")
    suspend fun deleteLostSongs()
}
