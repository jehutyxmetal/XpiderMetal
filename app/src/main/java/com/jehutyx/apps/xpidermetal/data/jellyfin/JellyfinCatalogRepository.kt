package com.jehutyx.apps.xpidermetal.data.jellyfin

import android.content.Context
import android.net.ConnectivityManager
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMatcher
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.core.util.SongIdentity
import com.jehutyx.apps.xpidermetal.data.db.JellyfinCatalogEntity
import com.jehutyx.apps.xpidermetal.data.db.JellyfinDao
import com.jehutyx.apps.xpidermetal.data.db.JellyfinSongEntity
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class JellyfinSyncProgress(val done: Int, val total: Int)

data class JellyfinLinks(
    /** By track id, without the songs that are not in Jellyfin. */
    val matches: Map<Long, JellyfinMatch> = emptyMap(),
    /** The track ids of the same songs in Jellyfin, by the id of the one on the phone. */
    val copies: Map<Long, List<Long>> = emptyMap()
) {
    /** The other way around: the song on the phone, by the one in Jellyfin. */
    val localIds: Map<Long, Long> = buildMap {
        copies.forEach { (local, remote) -> remote.forEach { putIfAbsent(it, local) } }
    }
}

/** Knows which songs of this phone are also in Jellyfin, without asking the server each time. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class JellyfinCatalogRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jellyfinRepository: JellyfinRepository,
    private val client: JellyfinClient,
    private val dao: JellyfinDao,
    private val strings: AppStrings,
    private val queue: TaskQueue,
    trackDao: TrackDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _progress = MutableStateFlow<JellyfinSyncProgress?>(null)

    /** Null while nothing is being read. */
    val progress: StateFlow<JellyfinSyncProgress?> = _progress.asStateFlow()

    /** What was read for the current user, null if nothing yet. */
    val catalog: Flow<JellyfinCatalogEntity?> = combine(
        jellyfinRepository.account.map { it?.userId }.distinctUntilChanged(),
        dao.observeCatalog()
    ) { userId, catalog -> catalog?.takeIf { it.userId == userId } }.distinctUntilChanged()

    /** Whether the songs of the server can be offered. */
    val canPlay: Flow<Boolean> = jellyfinRepository.account.map { it?.permissions?.canPlay == true }.distinctUntilChanged()

    val isConnected: Flow<Boolean> = jellyfinRepository.account.map { it != null }.distinctUntilChanged()

    val links: StateFlow<JellyfinLinks> = combine(
        catalog.mapLatest { catalog ->
            if (catalog == null) return@mapLatest null
            val songs = dao.getSongs()
            JellyfinMatcher(songs.map { it.toIdentity() }) to songs.map { JellyfinMedia.trackId(it.id) }
        },
        // Favorites and lyrics also change this table, and don't matter here
        trackDao.observeAllTracks().map { tracks ->
            tracks.filter { it.id >= 0 }.map {
                it.id to SongIdentity(it.title, listOf(it.artist), it.album, it.trackNumber, it.durationMs)
            }
        }.distinctUntilChanged(),
        ::Pair
    ).mapLatest { (library, tracks) ->
        if (library == null) return@mapLatest JellyfinLinks()
        val (matcher, ids) = library
        val results = tracks.associate { (id, identity) -> id to matcher.match(identity) }
            .filterValues { it.match != JellyfinMatch.NONE }
        JellyfinLinks(
            matches = results.mapValues { it.value.match },
            copies = results.filterValues { it.same.isNotEmpty() }.mapValues { (_, result) -> result.same.map(ids::get) }
        )
    }.stateIn(scope, SharingStarted.Lazily, JellyfinLinks())

    /** In the background: whoever asks for it doesn't have to wait. */
    fun startSync(isAutomatic: Boolean = false) {
        queue.start(
            kind = TaskKind.JELLYFIN_SYNC,
            title = strings.get(R.string.jellyfin_catalog),
            key = "catalog",
            isAutomatic = isAutomatic
        ) {
            try {
                val count = read { done, total ->
                    show(strings.get(R.string.jellyfin_catalog_reading, done, total), if (total > 0) done.toFloat() / total else null)
                }
                strings.plural(R.plurals.songs, count)
            } catch (e: JellyfinException) {
                throw TaskFailure(JellyfinMessages.describe(strings, e))
            }
        }
    }

    /** If it fails, it is tried again the next time the app opens. */
    fun syncIfStale() {
        scope.launch {
            if (jellyfinRepository.account.first()?.isSignedIn != true) return@launch
            val age = System.currentTimeMillis() - (catalog.first()?.syncedAtMs ?: 0L)
            // Negative if the clock was changed
            if (age in 0 until STALE_AFTER_MS) return@launch
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            if (connectivity.isActiveNetworkMetered) return@launch
            startSync(isAutomatic = true)
        }
    }

    /** @return how many songs there are. */
    private suspend fun read(onProgress: (done: Int, total: Int) -> Unit): Int {
        try {
            _progress.value = JellyfinSyncProgress(0, 0)
            val userId = jellyfinRepository.account.first()?.userId ?: throw JellyfinException(JellyfinFailure.SIGNED_OUT)
            val songs = jellyfinRepository.withSession { session -> readSongs(session, onProgress) }
            // The user may have signed out meanwhile
            if (jellyfinRepository.account.first()?.userId != userId) throw JellyfinException(JellyfinFailure.SIGNED_OUT)
            dao.replace(
                JellyfinCatalogEntity(
                    userId = userId,
                    songCount = songs.size,
                    syncedAtMs = System.currentTimeMillis()
                ),
                songs.map { it.toEntity() },
                songs.map { it.toTrack() }
            )
            return songs.size
        } finally {
            _progress.value = null
        }
    }

    private suspend fun readSongs(session: JellyfinSession, onProgress: (Int, Int) -> Unit): List<JellyfinSong> {
        val songs = LinkedHashMap<String, JellyfinSong>()
        // Songs added or removed while reading move the pages; a second round finds what was skipped
        repeat(2) {
            var start = 0
            var total: Int
            do {
                val page = client.songs(session, start, PAGE_SIZE)
                val items = page.items.orEmpty()
                items.forEach { songs[it.id] = it }
                start += items.size
                total = page.total
                _progress.value = JellyfinSyncProgress(songs.size.coerceAtMost(total), total)
                onProgress(songs.size.coerceAtMost(total), total)
            } while (items.isNotEmpty() && start < total)
            if (songs.size >= total) return songs.values.toList()
        }
        return songs.values.toList()
    }

    private fun JellyfinSong.toEntity() = JellyfinSongEntity(
        id = id,
        title = name.orEmpty(),
        artists = (artists.orEmpty() + listOfNotNull(albumArtist)).distinct().joinToString("\n"),
        album = album.orEmpty(),
        albumId = albumId,
        trackNumber = trackNumber ?: 0,
        durationMs = (durationTicks ?: 0L) / TICKS_PER_MS
    )

    private fun JellyfinSong.toTrack(): TrackEntity {
        val file = files?.firstOrNull()
        val fileContainer = file?.container ?: container
        val bitrateKbps = (file?.bitrate ?: 0) / 1000
        val albumKey = albumId ?: "${albumArtist.orEmpty()}/${album.orEmpty()}"
        return TrackEntity(
            id = JellyfinMedia.trackId(id),
            contentUri = JellyfinMedia.songUri(id, fileContainer, bitrateKbps),
            title = name.orEmpty(),
            artist = artists.orEmpty().filter { it.isNotBlank() }.joinToString(", ")
                .ifEmpty { albumArtist.orEmpty().ifBlank { strings.get(R.string.unknown_artist) } },
            album = album.orEmpty().ifBlank { strings.get(R.string.unknown_album) },
            albumId = albumId?.let(JellyfinMedia::trackId) ?: (albumKey.hashCode().toLong() or Long.MIN_VALUE),
            albumArtUri = albumId?.let { album -> albumImageTag?.let { JellyfinMedia.imageUri(album, it) } },
            genre = genres?.firstOrNull { it.isNotBlank() } ?: strings.get(R.string.unknown_genre),
            durationMs = (durationTicks ?: 0L) / TICKS_PER_MS,
            // The disc goes first, so that an album with several plays in order
            trackNumber = (trackNumber ?: 0) + (disc ?: 1).let { if (it > 1) it * 1000 else 0 },
            year = year ?: 0,
            folderPath = "",
            fileName = "",
            format = JellyfinMedia.formatOf(fileContainer).name,
            bitrateKbps = bitrateKbps,
            sizeBytes = file?.sizeBytes ?: 0L,
            dateAddedSec = dateCreated?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() } ?: 0L,
            replayGainTrackDb = gainDb,
            replayGainAlbumDb = albumGainDb,
            // There is no file whose tags could be read
            tagsReadModifiedSec = 0L
        )
    }

    private companion object {
        const val PAGE_SIZE = 500
        const val TICKS_PER_MS = 10_000L
        const val STALE_AFTER_MS = 6 * 60 * 60 * 1000L
    }
}
