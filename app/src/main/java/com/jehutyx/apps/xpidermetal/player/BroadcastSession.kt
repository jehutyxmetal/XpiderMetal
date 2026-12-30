package com.jehutyx.apps.xpidermetal.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.icy.IcyInfo
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.broadcast.IcyTitle
import com.jehutyx.apps.xpidermetal.data.broadcast.countryText
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** What only the service knows about what is on the air. */
data class BroadcastStatus(
    /** What the station says that it is playing. */
    val song: String? = null,
    /** It was cut, and it is being tried again. */
    val isReconnecting: Boolean = false,
    /** It could not be played. */
    val hasFailed: Boolean = false
)

/**
 * The part of the player that is about the radio and the podcasts: it connects again when the sound is cut, asks the station
 * for its songs, writes the history and remembers the place of each episode. Used from the main thread, by the service.
 */
@OptIn(UnstableApi::class)
@Singleton
class BroadcastSession @Inject constructor(
    private val repository: BroadcastRepository,
    private val settingsRepository: AppSettingsRepository
) {
    private val _status = MutableStateFlow(BroadcastStatus())
    val status: StateFlow<BroadcastStatus> = _status.asStateFlow()

    private var retryJob: Job? = null
    private var attempts = 0

    /** What was playing before, which music likes to repeat and the radio doesn't. */
    private var repeatModeOfMusic: Int? = null

    /** What has been heard of the current one and is not written yet. */
    private var heardMs = 0L
    private var historyId: Long? = null
    private var heardId: String? = null
    private val writing = Mutex()

    /** @param onSong each time that the station goes to another song */
    fun attach(player: ExoPlayer, scope: CoroutineScope, onSong: () -> Unit) {
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = onItem(player, mediaItem, scope)

            override fun onMetadata(metadata: Metadata) {
                if (!player.currentMediaItem.isStation) return
                (0 until metadata.length()).map(metadata::get).filterIsInstance<IcyInfo>().lastOrNull()?.let { showSong(player, it.title, scope, onSong) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!player.currentMediaItem.isBroadcast) return
                if (isPlaying) {
                    _status.value = _status.value.copy(isReconnecting = false, hasFailed = false)
                } else {
                    writePlace(player, scope)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!player.currentMediaItem.isBroadcast) return
                if (playWhenReady) {
                    attempts = 0
                    _status.value = _status.value.copy(hasFailed = false)
                    return
                }
                retryJob?.cancel()
                _status.value = _status.value.copy(isReconnecting = false)
                // What is live can't wait: later it begins again from what is on the air by then
                if (player.currentMediaItem.isStation && player.playbackState != Player.STATE_IDLE) {
                    // By then it will be another song
                    showSong(player, null, scope, onSong)
                    player.stop()
                    player.seekToDefaultPosition()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) return
                val item = player.currentMediaItem
                // A station has no end: the server hung up
                if (item.isStation && player.playWhenReady) tryAgain(player, scope)
                BroadcastId.episodeId(item?.mediaId)?.let { id ->
                    val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 1L
                    scope.launch { repository.savePlace(id, duration, duration) }
                }
            }

            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                val id = BroadcastId.episodeId(old.mediaItem?.mediaId) ?: return
                // The new item doesn't know how long the old one was
                if (old.mediaItem?.mediaId != new.mediaItem?.mediaId) scope.launch { repository.savePlace(id, old.positionMs, 0L) }
                else writePlace(player, scope)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!player.currentMediaItem.isBroadcast) return
                if (canTryAgain(error)) tryAgain(player, scope) else fail(player)
            }
        })
    }

    private fun onItem(player: ExoPlayer, item: MediaItem?, scope: CoroutineScope) {
        if (item != null && item.mediaId == heardId) {
            // Asked for again. It comes with its own name, until the station says its song
            _status.value = BroadcastStatus()
            return
        }
        val wasBroadcast = BroadcastId.isBroadcast(heardId)
        retryJob?.cancel()
        attempts = 0
        heardMs = 0L
        historyId = null
        heardId = item?.mediaId
        _status.value = BroadcastStatus()
        if (item.isBroadcast) {
            if (repeatModeOfMusic == null) repeatModeOfMusic = player.repeatMode
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.setWakeMode(C.WAKE_MODE_NETWORK)
        } else if (item != null) {
            repeatModeOfMusic?.let { player.repeatMode = it }
            repeatModeOfMusic = null
        }
        // Between two songs it may be a mix that changes it
        if (wasBroadcast || item.isBroadcast) player.playbackParameters = PlaybackParameters.DEFAULT
        if (item.isEpisode) scope.launch {
            val speed = settingsRepository.podcastSpeed.first()
            if (player.currentMediaItem.isEpisode) player.setPlaybackSpeed(speed)
        }
    }

    private fun showSong(player: ExoPlayer, raw: String?, scope: CoroutineScope, onSong: () -> Unit) {
        val item = player.currentMediaItem ?: return
        val station = item.mediaMetadata.station?.toString().orEmpty()
        val song = IcyTitle.clean(raw, station)
        if (song == _status.value.song) return
        val isFirst = _status.value.song == null
        _status.value = _status.value.copy(song = song)
        // Also for the notification and the car. The player goes on without a cut, since the sound is the same
        val metadata = item.mediaMetadata.buildUpon().setTitle(song ?: station).setArtist(station.takeIf { song != null }).build()
        player.replaceMediaItem(player.currentMediaItemIndex, item.buildUpon().setMediaMetadata(metadata).build())
        if (song == null) return
        val mediaId = item.mediaId
        scope.launch { writing.withLock { historyId.takeIf { heardId == mediaId }?.let { repository.addSong(it, song, System.currentTimeMillis()) } } }
        if (!isFirst) onSong()
    }

    /** Each second that there is sound. */
    fun onListening(player: ExoPlayer, elapsedMs: Long, scope: CoroutineScope) {
        val item = player.currentMediaItem?.takeIf { it.isBroadcast } ?: return
        heardMs += elapsedMs
        if (heardMs < WRITE_EVERY_MS) return
        // It holds: the next cut is another one
        attempts = 0
        val more = heardMs
        heardMs = 0L
        val now = System.currentTimeMillis()
        val song = _status.value.song
        scope.launch {
            writing.withLock {
                // Another one may have begun meanwhile
                if (heardId != item.mediaId) return@withLock
                val known = historyId
                if (known != null) return@withLock repository.addListening(known, now, more)
                val entry = entryOf(item, now, more) ?: return@withLock
                val id = repository.beginHistory(entry)
                if (heardId == item.mediaId) historyId = id
                if (song != null) repository.addSong(id, song, now)
            }
        }
        writePlace(player, scope)
    }

    private suspend fun entryOf(item: MediaItem, now: Long, listenedMs: Long): BroadcastHistoryEntity? {
        val station = BroadcastId.stationId(item.mediaId)?.let { repository.station(it) }
        val episode = BroadcastId.episodeId(item.mediaId)?.let { repository.episode(it) }
        return when {
            station != null -> BroadcastHistoryEntity(
                itemId = station.id, isPodcast = false, title = station.name, subtitle = station.countryText, coverUrl = station.coverUrl,
                startedAtMs = now - listenedMs, lastAtMs = now, listenedMs = listenedMs
            )
            episode != null -> BroadcastHistoryEntity(
                itemId = episode.episode.id, isPodcast = true, title = episode.episode.title, subtitle = episode.podcastTitle,
                coverUrl = episode.coverUrl, startedAtMs = now - listenedMs, lastAtMs = now, listenedMs = listenedMs
            )
            else -> null
        }
    }

    private fun writePlace(player: Player, scope: CoroutineScope) {
        val id = BroadcastId.episodeId(player.currentMediaItem?.mediaId) ?: return
        if (player.playbackState == Player.STATE_ENDED) return
        val position = player.currentPosition
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        scope.launch { repository.savePlace(id, position, duration) }
    }

    /** A wrong address or a sound that this phone can't play will be the same the next time. */
    private fun canTryAgain(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE, PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> false
        else -> error.errorCode < PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
    }

    private fun tryAgain(player: ExoPlayer, scope: CoroutineScope) {
        if (attempts >= WAITS_MS.size) return fail(player)
        val wait = WAITS_MS[attempts++]
        val mediaId = player.currentMediaItem?.mediaId
        _status.value = _status.value.copy(isReconnecting = true)
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(wait)
            if (player.currentMediaItem?.mediaId != mediaId || !player.playWhenReady) return@launch
            if (player.currentMediaItem.isStation) {
                player.stop()
                player.seekToDefaultPosition()
            }
            player.prepare()
        }
    }

    private fun fail(player: ExoPlayer) {
        player.pause()
        _status.value = _status.value.copy(isReconnecting = false, hasFailed = true)
    }

    private companion object {
        /** Those that are heard for less are only the user looking for something. */
        const val WRITE_EVERY_MS = 10_000L
        val WAITS_MS = longArrayOf(1_000, 2_000, 4_000, 8_000, 15_000, 30_000, 30_000, 30_000, 30_000, 30_000)
    }
}
