package com.xpidermetal.app.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF
)

@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null

    private val trackCache = mutableMapOf<Long, Track>()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    init {
        connect()
    }

    private fun connect() {
        val token = SessionToken(context, ComponentName(context, XpiderPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val mc = future.get()
                    controller = mc
                    mc.addListener(playerListener)
                    syncStateFromController()
                    startPositionTicker()
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncStateFromController()
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.coerceAtLeast(it.currentTrack?.durationMs ?: 0L)
                        )
                    }
                }
                delay(100L)
            }
        }
    }

    private fun syncStateFromController() {
        val mc = controller ?: return
        scope.launch {
            val count = mc.mediaItemCount
            val queueTracks = mutableListOf<Track>()
            for (i in 0 until count) {
                val item = mc.getMediaItemAt(i)
                val id = AutoMediaTree.extractTrackId(item.mediaId) ?: continue
                val cached = trackCache[id] ?: libraryRepository.getTrackById(id)?.also {
                    trackCache[id] = it
                }
                if (cached != null) queueTracks.add(cached)
            }

            val currentIndex = mc.currentMediaItemIndex.takeIf { it in queueTracks.indices } ?: -1
            val currentTrack = if (currentIndex >= 0) queueTracks[currentIndex] else null

            _state.value = PlaybackUiState(
                currentTrack = currentTrack,
                queue = queueTracks,
                currentIndex = currentIndex,
                isPlaying = mc.isPlaying,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = mc.duration.takeIf { it > 0L } ?: (currentTrack?.durationMs ?: 0L),
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mc.repeatMode
            )
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        tracks.forEach { trackCache[it.id] = it }
        val mc = controller ?: return
        val items = tracks.map(AutoMediaTree::trackToMediaItem)
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        mc.setMediaItems(items, safeIndex, 0L)
        mc.prepare()
        mc.play()
        syncStateFromController()
    }

    fun addToQueue(track: Track) {
        trackCache[track.id] = track
        val mc = controller ?: return
        mc.addMediaItem(AutoMediaTree.trackToMediaItem(track))
        if (mc.mediaItemCount == 1) {
            mc.prepare()
            mc.play()
        }
        syncStateFromController()
    }

    fun playNext(track: Track) {
        trackCache[track.id] = track
        val mc = controller ?: return
        val insertIndex = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
        mc.addMediaItem(insertIndex, AutoMediaTree.trackToMediaItem(track))
        syncStateFromController()
    }

    fun playPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekToDefaultPosition(index)
            mc.play()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex in 0 until mc.mediaItemCount && toIndex in 0 until mc.mediaItemCount && fromIndex != toIndex) {
            mc.moveMediaItem(fromIndex, toIndex)
            syncStateFromController()
        }
    }

    fun removeQueueItem(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.removeMediaItem(index)
            syncStateFromController()
        }
    }
}
