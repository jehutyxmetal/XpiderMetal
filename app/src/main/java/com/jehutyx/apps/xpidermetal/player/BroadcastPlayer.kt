package com.jehutyx.apps.xpidermetal.player

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.db.EpisodeRow
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The station or the episode that is in the player. */
data class OnAir(
    val mediaId: String,
    /** The name of the station, or the title of the episode. */
    val title: String,
    /** The country of the station, or the podcast. */
    val subtitle: String,
    val coverUrl: String?,
    /** It sounds, or it will as soon as it can. */
    val isOn: Boolean,
    val isWaiting: Boolean,
    /** 0 if unknown, as it always is for a station. */
    val durationMs: Long,
    val speed: Float,
    val status: BroadcastStatus = BroadcastStatus()
) {
    val stationId: String? get() = BroadcastId.stationId(mediaId)
    val episodeId: String? get() = BroadcastId.episodeId(mediaId)
}

/** What the screens of the radio and the podcasts ask of the player. The music has its own, [PlayerController]. */
@Singleton
class BroadcastPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: BroadcastRepository,
    private val items: BroadcastItems,
    private val settingsRepository: AppSettingsRepository,
    session: BroadcastSession
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private val current = MutableStateFlow<OnAir?>(null)

    /** Null while there is music in the player, or nothing. */
    val onAir: StateFlow<OnAir?> = combine(current, session.status) { onAir, status -> onAir?.copy(status = status) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** What waits for the user to allow mobile data. */
    private val pending = MutableStateFlow<(() -> Unit)?>(null)
    val mustAllowData: StateFlow<Boolean> = pending.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        val token = SessionToken(context, ComponentName(context, XpiderPlaybackService::class.java))
        val connecting = MediaController.Builder(context, token).buildAsync()
        future = connecting
        connecting.addListener({
            runCatching {
                controller = connecting.get().also { mc ->
                    mc.addListener(object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) = show(player)
                    })
                    show(mc)
                }
            }
        }, MoreExecutors.directExecutor())
    }

    private fun show(player: Player) {
        val item = player.currentMediaItem?.takeIf { it.isBroadcast }
        current.value = item?.let {
            val metadata = it.mediaMetadata
            OnAir(
                mediaId = it.mediaId,
                title = (metadata.station ?: metadata.title)?.toString().orEmpty(),
                // While it plays a song, the artist is the station
                subtitle = metadata.artist?.toString().orEmpty().takeIf { artist -> artist != metadata.station?.toString() }.orEmpty(),
                coverUrl = metadata.artworkUri?.let(CarCovers::originalOf)?.toString()?.takeIf(String::isNotEmpty),
                isOn = player.playWhenReady && player.playbackState != Player.STATE_ENDED,
                isWaiting = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
                durationMs = player.duration.takeIf { ms -> ms != C.TIME_UNSET && !it.isStation } ?: 0L,
                speed = player.playbackParameters.speed
            )
        }
    }

    fun positionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L

    fun play(station: RadioStationEntity) {
        if (goesOn(BroadcastId.ofStation(station.id))) return
        whenAllowed(isLocal = false) {
            scope.launch {
                val kept = repository.keep(station)
                start(items.of(kept))
                repository.countPlay(kept)
            }
        }
    }

    fun play(row: EpisodeRow) {
        if (goesOn(BroadcastId.ofEpisode(row.episode.id))) return
        whenAllowed(isLocal = repository.fileOf(row.episode) != null) { start(items.of(row)) }
    }

    /** Whether it was already there. Then it only has to sound. */
    private fun goesOn(mediaId: String): Boolean {
        val onAir = onAir.value?.takeIf { it.mediaId == mediaId } ?: return false
        if (!onAir.isOn || onAir.status.hasFailed) resume()
        return true
    }

    private fun start(item: MediaItem) {
        val mc = controller ?: return
        // Without a position: the service knows where the episode was left
        mc.setMediaItem(item)
        mc.prepare()
        mc.play()
    }

    fun toggle() {
        if (onAir.value?.isOn == true) controller?.pause() else resume()
    }

    private fun resume() {
        val onAir = onAir.value ?: return
        scope.launch {
            val isLocal = onAir.episodeId?.let { repository.episode(it) }?.let { repository.fileOf(it.episode) } != null
            whenAllowed(isLocal) {
                val mc = controller ?: return@whenAllowed
                if (mc.playbackState == Player.STATE_ENDED) mc.seekTo(0L)
                if (mc.playbackState == Player.STATE_IDLE) mc.prepare()
                mc.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.let { it.seekTo(it.currentMediaItemIndex, positionMs.coerceAtLeast(0L)) }
    }

    fun seekBy(offsetMs: Long) {
        val end = onAir.value?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
        seekTo((positionMs() + offsetMs).coerceIn(0L, end))
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        scope.launch { settingsRepository.setPodcastSpeed(speed) }
    }

    fun close() {
        val mc = controller ?: return
        mc.clearMediaItems()
        mc.stop()
    }

    fun allowData() {
        val play = pending.value ?: return
        pending.value = null
        scope.launch { settingsRepository.setBroadcastDataAccepted() }
        play()
    }

    fun dismissData() {
        pending.value = null
    }

    /** The first time without Wi-Fi the user is asked. */
    private fun whenAllowed(isLocal: Boolean, play: () -> Unit) {
        if (isLocal || connectivity?.isActiveNetworkMetered != true) return play()
        scope.launch { if (settingsRepository.isBroadcastDataAccepted.first()) play() else pending.value = play }
    }
}
