package com.jehutyx.apps.xpidermetal.data.broadcast

import android.content.Context
import android.net.Uri
import android.telephony.TelephonyManager
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryDao
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryRow
import com.jehutyx.apps.xpidermetal.data.db.BroadcastSongEntity
import com.jehutyx.apps.xpidermetal.data.db.EpisodeRow
import com.jehutyx.apps.xpidermetal.data.db.PodcastDao
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEpisodeEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioDao
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The stations and podcasts of the user, and what they heard of them. The library of music knows nothing about it. */
@Singleton
class BroadcastRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val radioDao: RadioDao,
    private val podcastDao: PodcastDao,
    private val historyDao: BroadcastHistoryDao,
    private val directory: RadioDirectory,
    private val http: BroadcastHttp,
    private val links: StationLink,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshing = Mutex()

    val favoriteStations: Flow<List<RadioStationEntity>> = radioDao.observeFavorites()
    val ownStations: Flow<List<RadioStationEntity>> = radioDao.observeOwn()
    val subscriptions: Flow<List<PodcastEntity>> = podcastDao.observeSubscribed()
    val latestEpisodes: Flow<List<EpisodeRow>> = podcastDao.observeLatest()
    val downloads: Flow<List<EpisodeRow>> = podcastDao.observeDownloaded()
    val lastHeard: Flow<BroadcastHistoryEntity?> = historyDao.observeLast()
    val songs: Flow<List<BroadcastSongEntity>> = historyDao.observeSongs()

    /** Where the phone is, by its network. It needs no permission, and nobody is told. */
    val phoneCountry: String
        get() {
            val phone = context.getSystemService(TelephonyManager::class.java)
            return listOf(phone?.networkCountryIso, phone?.simCountryIso, Locale.getDefault().country)
                .firstOrNull { it?.length == 2 }?.uppercase(Locale.ROOT) ?: "US"
        }

    // Stations

    fun observeStation(id: String): Flow<RadioStationEntity?> = radioDao.observe(id)

    suspend fun station(id: String): RadioStationEntity? = radioDao.get(id)

    /** The one whose screen was opened, which may be only in the directory. */
    @Volatile
    private var opened: RadioStationEntity? = null

    fun open(station: RadioStationEntity) {
        opened = station
    }

    fun openedStation(id: String): RadioStationEntity? = opened?.takeIf { it.id == id }

    /** Null for those of the user, which are not in the directory. */
    @Throws(IOException::class)
    suspend fun detailsOf(stationId: String): StationDetails? = if (stationId.startsWith(OWN)) null else directory.details(stationId)

    fun songsOf(stationId: String): Flow<List<BroadcastSongEntity>> = historyDao.observeSongsOf(stationId)

    /** So that it can be played and found again. */
    suspend fun keep(station: RadioStationEntity): RadioStationEntity = radioDao.keep(station)

    fun countPlay(station: RadioStationEntity) {
        if (!station.isOwn) scope.launch { directory.countPlay(station.id) }
    }

    suspend fun toggleFavorite(station: RadioStationEntity) {
        val kept = radioDao.keep(station)
        radioDao.setFavorite(kept.id, !kept.isFavorite)
    }

    /** @throws IOException if nothing sounds there */
    @Throws(IOException::class)
    suspend fun addStation(name: String, address: String): RadioStationEntity {
        val typed = address.trim()
        val stream = links.resolve(if (isWebAddress(typed)) typed else "https://$typed")
        val station = RadioStationEntity(
            id = "$OWN${UUID.randomUUID()}",
            name = name.trim().ifEmpty { stream.url.substringAfter("://").substringBefore('/') },
            streamUrl = stream.url,
            isHls = stream.isHls,
            isOwn = true
        )
        radioDao.put(station)
        return station
    }

    suspend fun deleteStation(station: RadioStationEntity) = radioDao.delete(station.id)

    // Podcasts

    fun observePodcast(feedUrl: String): Flow<PodcastEntity?> = podcastDao.observe(feedUrl)

    fun observeEpisodes(feedUrl: String): Flow<List<PodcastEpisodeEntity>> = podcastDao.observeEpisodes(feedUrl)

    fun observeEpisode(id: String): Flow<EpisodeRow?> = podcastDao.observeEpisode(id)

    suspend fun episode(id: String): EpisodeRow? = podcastDao.getEpisode(id)

    /** Reads the feed again. */
    @Throws(IOException::class)
    suspend fun refresh(feedUrl: String): PodcastFeed.Content {
        val body = http.get(feedUrl, MAX_FEED)
        val content = withContext(Dispatchers.Default) { PodcastFeed.parse(feedUrl, body, System.currentTimeMillis()) }
        podcastDao.saveFeed(content.podcast, content.episodes)
        return content
    }

    /** Looks for new episodes, unless it was done a moment ago. Returns how many podcasts didn't answer. */
    suspend fun refreshSubscriptions(isForced: Boolean): Int = refreshing.withLock {
        val now = System.currentTimeMillis()
        podcastDao.forgetUnused(now - KEEP_UNUSED_MS)
        val due = podcastDao.getSubscribed().filter { isForced || now - it.refreshedAtMs !in 0 until REFRESH_EVERY_MS }
        val turns = Semaphore(AT_ONCE)
        coroutineScope {
            due.map { podcast ->
                async {
                    turns.withPermit {
                        try {
                            refresh(podcast.feedUrl)
                            0
                        } catch (_: IOException) {
                            1
                        }
                    }
                }
            }.awaitAll().sum()
        }
    }

    suspend fun setSubscribed(podcast: PodcastEntity, isSubscribed: Boolean) {
        if (podcastDao.get(podcast.feedUrl) == null) podcastDao.put(podcast)
        podcastDao.setSubscribed(podcast.feedUrl, isSubscribed)
    }

    /** Where to go on. From the beginning if it had ended. */
    suspend fun placeOf(episodeId: String): Long = podcastDao.getEpisode(episodeId)?.episode?.takeIf { !it.isPlayed }?.positionMs ?: 0L

    suspend fun savePlace(episodeId: String, positionMs: Long, durationMs: Long) {
        val episode = podcastDao.getEpisode(episodeId)?.episode ?: return
        if (durationMs > 0L && durationMs != episode.durationMs) podcastDao.setDuration(episodeId, durationMs)
        val hasEnded = EpisodePlace.hasEnded(positionMs, durationMs.takeIf { it > 0L } ?: episode.durationMs)
        // One that was heard whole stays that way until it is played again for a while
        if (episode.isPlayed && !hasEnded && positionMs < EpisodePlace.BEGIN_MS) return
        podcastDao.setPlace(episodeId, if (hasEnded) 0L else positionMs, hasEnded)
    }

    suspend fun setPlayed(episode: PodcastEpisodeEntity, isPlayed: Boolean) = podcastDao.setPlace(episode.id, 0L, isPlayed)

    // Downloads. In the folder of the app, so that they never get into the library of music

    private val folder: File get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "podcasts")

    /** Null if there is none, or somebody deleted it. */
    fun fileOf(episode: PodcastEpisodeEntity): File? = episode.filePath?.let(::File)?.takeIf { it.isFile }

    fun download(row: EpisodeRow) {
        val episode = row.episode
        queue.start(TaskKind.EPISODE, title = episode.title, key = episode.id, maxAttempts = 3) {
            val target = File(folder, "${episode.id}.${extensionOf(episode.audioUrl)}")
            val part = File(folder, "${target.name}.part")
            try {
                folder.mkdirs()
                saveTo(part, episode.audioUrl) { show("${(it * 100).toInt()} %", it) }
                if (!part.renameTo(target)) throw IOException("Not renamed")
                podcastDao.setFile(episode.id, target.path)
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                throw TaskFailure(strings.get(R.string.episode_download_failed))
            } finally {
                part.delete()
            }
            strings.get(R.string.episode_downloaded)
        }
    }

    private suspend fun saveTo(file: File, url: String, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        http.open(url).use { response ->
            val body = response.body ?: throw IOException("Empty")
            val total = body.contentLength()
            var saved = 0L
            var shown = -1
            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        saved += count
                        // Whole percents: the screen draws each change
                        val percent = if (total > 0L) (saved * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
            if (saved == 0L || total > 0L && saved != total) throw IOException("Cut short")
        }
    }

    suspend fun deleteDownload(episode: PodcastEpisodeEntity) {
        withContext(Dispatchers.IO) { episode.filePath?.let { File(it).delete() } }
        podcastDao.setFile(episode.id, null)
    }

    private fun extensionOf(url: String): String =
        url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it in SOUND } ?: "mp3"

    // To a file and back

    /** Returns how many stations and podcasts were written. */
    @Throws(IOException::class)
    suspend fun exportTo(uri: Uri): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val content = BroadcastOpml.Content(
            stations = radioDao.getAll().filter { it.isFavorite || it.isOwn }.sortedBy { it.name.lowercase() },
            podcasts = podcastDao.getSubscribed().sortedBy { it.title.lowercase() }
        )
        // Cuts what a longer file had before
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Not opened")
        output.use { it.write(BroadcastOpml.write(content).toByteArray()) }
        content.stations.size to content.podcasts.size
    }

    /** Adds what is missing here. Returns how many stations and podcasts were new. */
    @Throws(IOException::class)
    suspend fun importFrom(uri: Uri): Pair<Int, Int> {
        val content = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Not opened")
            val output = ByteArrayOutputStream()
            input.use {
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = it.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    // Somebody chose a song or a video
                    if (output.size() > MAX_OPML) throw IOException("Too big")
                }
            }
            BroadcastOpml.read(output.toByteArray())
        }
        return add(content).also { (_, podcasts) -> if (podcasts > 0) scope.launch { refreshSubscriptions(isForced = false) } }
    }

    private suspend fun add(content: BroadcastOpml.Content): Pair<Int, Int> {
        val here = radioDao.getAll()
        val mine = here.filter { it.isFavorite || it.isOwn }
        val stations = content.stations.filter { new -> mine.none { it.id == new.id || it.streamUrl == new.streamUrl } }
        stations.forEach { new ->
            // One that was only played
            val played = here.find { it.id == new.id }
            radioDao.put(played?.copy(isFavorite = new.isFavorite, isOwn = new.isOwn) ?: new)
        }
        val podcasts = content.podcasts.filter { podcastDao.get(it.feedUrl)?.isSubscribed != true }
        podcasts.forEach { setSubscribed(it, true) }
        return stations.size to podcasts.size
    }

    // History

    fun history(isPodcast: Boolean): Flow<List<BroadcastHistoryRow>> = historyDao.observe(isPodcast)

    /** One that was left a moment ago goes on, instead of being there twice. Returns its id. */
    suspend fun beginHistory(entry: BroadcastHistoryEntity): Long {
        val last = historyDao.getLast()
        val goesOn = last != null && last.itemId == entry.itemId && last.isPodcast == entry.isPodcast && entry.startedAtMs - last.lastAtMs in 0 until SAME_TIME_MS
        if (!goesOn) return historyDao.add(entry)
        historyDao.listen(last!!.id, entry.lastAtMs, entry.listenedMs)
        return last.id
    }

    suspend fun addListening(historyId: Long, atMs: Long, moreMs: Long) = historyDao.listen(historyId, atMs, moreMs)

    /** The station says it again after a cut. */
    suspend fun addSong(historyId: Long, title: String, atMs: Long) {
        if (historyDao.getLastSong(historyId) != title) historyDao.addSong(BroadcastSongEntity(historyId = historyId, title = title, heardAtMs = atMs))
    }

    suspend fun deleteHistory(id: Long) = historyDao.delete(id)

    suspend fun clearHistory(isPodcast: Boolean) = historyDao.clear(isPodcast)

    companion object {
        /** How the ids of the stations that are not in the directory begin. */
        internal const val OWN = "own-"
        private const val MAX_FEED = 24 * 1024 * 1024
        private const val MAX_OPML = 8 * 1024 * 1024
        private const val AT_ONCE = 4
        private const val REFRESH_EVERY_MS = 30 * 60 * 1000L
        private const val KEEP_UNUSED_MS = 7 * 24 * 60 * 60 * 1000L
        private const val SAME_TIME_MS = 30 * 60 * 1000L
        private val SOUND = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "mp4")
    }
}

/** When an episode counts as heard: almost nobody stays for the last seconds. */
object EpisodePlace {
    const val BEGIN_MS = 15_000L
    private const val END_MS = 30_000L

    fun hasEnded(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0L && positionMs >= durationMs - minOf(END_MS, durationMs / 20)
}
