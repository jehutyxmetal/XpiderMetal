package com.jehutyx.apps.xpidermetal.data.backup

import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.BroadcastSongEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEpisodeEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.data.db.XpiderDatabase
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

@Serializable
data class BackupStation(
    val id: String,
    val name: String,
    val url: String,
    val cover: String? = null,
    val tags: String = "",
    val country: String = "",
    val countryCode: String = "",
    val codec: String = "",
    val kbps: Int = 0,
    val isHls: Boolean = false,
    val isOwn: Boolean = false,
    val isFavorite: Boolean = false,
    val addedAtMs: Long = 0L
)

@Serializable
data class BackupPodcast(val feedUrl: String, val title: String, val author: String = "", val cover: String? = null, val addedAtMs: Long = 0L)

/** One that was begun or heard. The rest come from its feed. */
@Serializable
data class BackupEpisode(
    val id: String,
    val podcast: BackupPodcast,
    val title: String,
    val url: String,
    val cover: String? = null,
    val publishedAtMs: Long = 0L,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlayed: Boolean = false
)

@Serializable
data class BackupBroadcast(
    val item: String,
    val isPodcast: Boolean,
    val title: String,
    val subtitle: String = "",
    val cover: String? = null,
    val startedAtMs: Long,
    val lastAtMs: Long,
    val listenedMs: Long,
    val songs: List<BackupHeardSong> = emptyList()
)

@Serializable
data class BackupHeardSong(val title: String, val atMs: Long)

/** What was heard of the radio and the podcasts, with what is needed to play it again. */
@Serializable
data class BackupBroadcasts(
    val heard: List<BackupBroadcast> = emptyList(),
    val stations: List<BackupStation> = emptyList(),
    val episodes: List<BackupEpisode> = emptyList()
)

/** The part of the backup that is about the radio and the podcasts. The downloads are not in it. */
internal class BroadcastBackup(db: XpiderDatabase) {
    private val radio = db.radioDao()
    private val podcasts = db.podcastDao()
    private val history = db.broadcastHistoryDao()

    suspend fun readStations(): List<BackupStation> = radio.getAll().filter { it.isFavorite || it.isOwn }.map { it.toBackup() }

    suspend fun readPodcasts(): List<BackupPodcast> = podcasts.getSubscribed().map { it.toBackup() }

    suspend fun readHistory(): BackupBroadcasts {
        val songs = history.observeSongs().first().groupBy { it.historyId }
        val heard = history.getAll()
        val items = heard.mapTo(HashSet()) { it.itemId }
        val episodes = (heard.filter { it.isPodcast }.map { it.itemId } + podcasts.getStarted().map { it.id }).distinct()
        return BackupBroadcasts(
            heard = heard.map { row ->
                BackupBroadcast(
                    row.itemId, row.isPodcast, row.title, row.subtitle, row.coverUrl, row.startedAtMs, row.lastAtMs, row.listenedMs,
                    songs[row.id].orEmpty().map { BackupHeardSong(it.title, it.heardAtMs) }
                )
            },
            // Which ones are favorites goes with the lists
            stations = radio.getAll().filter { it.id in items }.map { it.toBackup().copy(isFavorite = false, isOwn = false) },
            episodes = episodes.mapNotNull { id ->
                val episode = podcasts.getEpisode(id)?.episode ?: return@mapNotNull null
                val podcast = podcasts.get(episode.feedUrl) ?: return@mapNotNull null
                BackupEpisode(
                    id, podcast.toBackup(), episode.title, episode.audioUrl, episode.coverUrl, episode.publishedAtMs, episode.durationMs,
                    episode.positionMs, episode.isPlayed
                )
            }
        )
    }

    suspend fun addStations(saved: List<BackupStation>) = saved.forEach { station ->
        val here = radio.get(station.id)
        radio.put(
            here?.copy(isFavorite = here.isFavorite || station.isFavorite, isOwn = here.isOwn || station.isOwn)
                ?: RadioStationEntity(
                    station.id, station.name, station.url, station.cover, station.tags, station.country, station.countryCode, station.codec,
                    station.kbps, station.isHls, station.isOwn, station.isFavorite, station.addedAtMs
                )
        )
    }

    /** Their episodes come the next time that the podcasts are opened. */
    suspend fun addPodcasts(saved: List<BackupPodcast>, isSubscribed: Boolean) = saved.forEach { podcast ->
        if (podcasts.get(podcast.feedUrl) == null) {
            podcasts.put(PodcastEntity(podcast.feedUrl, podcast.title, podcast.author, podcast.cover, addedAtMs = podcast.addedAtMs))
        }
        if (isSubscribed) podcasts.setSubscribed(podcast.feedUrl, true)
    }

    suspend fun addHistory(saved: BackupBroadcasts) {
        addStations(saved.stations)
        addPodcasts(saved.episodes.map { it.podcast }.distinctBy { it.feedUrl }, isSubscribed = false)
        podcasts.putEpisodes(
            saved.episodes.mapNotNull { episode ->
                val here = podcasts.getEpisode(episode.id)?.episode
                // Where it was left here is the last thing that is known
                if (here != null && (here.positionMs > 0L || here.isPlayed)) return@mapNotNull null
                here?.copy(positionMs = episode.positionMs, isPlayed = episode.isPlayed)
                    ?: PodcastEpisodeEntity(
                        id = episode.id, feedUrl = episode.podcast.feedUrl, title = episode.title, audioUrl = episode.url, coverUrl = episode.cover,
                        publishedAtMs = episode.publishedAtMs, durationMs = episode.durationMs, positionMs = episode.positionMs, isPlayed = episode.isPlayed
                    )
            }
        )
        val known = history.getAll().mapTo(HashSet()) { it.itemId to it.startedAtMs }
        saved.heard.filter { known.add(it.item to it.startedAtMs) }.forEach { row ->
            val id = history.add(
                BroadcastHistoryEntity(
                    itemId = row.item, isPodcast = row.isPodcast, title = row.title, subtitle = row.subtitle, coverUrl = row.cover,
                    startedAtMs = row.startedAtMs, lastAtMs = row.lastAtMs, listenedMs = row.listenedMs
                )
            )
            row.songs.forEach { history.addSong(BroadcastSongEntity(historyId = id, title = it.title, heardAtMs = it.atMs)) }
        }
    }

    private fun RadioStationEntity.toBackup() = BackupStation(
        id, name, streamUrl, coverUrl, tags, country, countryCode, codec, bitrateKbps, isHls, isOwn, isFavorite, addedAtMs
    )

    private fun PodcastEntity.toBackup() = BackupPodcast(feedUrl, title, author, coverUrl, addedAtMs)
}
