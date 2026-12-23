package com.xpidermetal.app.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.FairShuffle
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
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Indices of [queue] in the order they play, which differs from it when shuffling. */
    val playOrder: List<Int> = emptyList()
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

    /** Follows the database, so favorites and lyrics badges stay current in the queue. */
    private var tracksById: Map<Long, Track> = emptyMap()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /** Apart from [state] because it changes many times a second: collect it as deep in the UI as possible. */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    /** Exact position, not limited to the ticker's resolution. */
    fun currentPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L

    init {
        connect()
        scope.launch {
            libraryRepository.allTracksOnDevice.collect { tracks ->
                tracksById = tracks.associateBy { it.id }
                _state.update { state ->
                    state.copy(
                        currentTrack = state.currentTrack?.let { tracksById[it.id] ?: it },
                        queue = state.queue.map { tracksById[it.id] ?: it }
                    )
                }
            }
        }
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
                if (mc != null && mc.isPlaying) _positionMs.value = currentPositionMs()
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
                val track = tracksById[id] ?: libraryRepository.getTrackById(id)
                if (track != null) queueTracks.add(track)
            }

            val currentIndex = mc.currentMediaItemIndex.takeIf { it in queueTracks.indices } ?: -1
            val currentTrack = if (currentIndex >= 0) queueTracks[currentIndex] else null

            _positionMs.value = currentPositionMs()
            _state.value = PlaybackUiState(
                currentTrack = currentTrack,
                queue = queueTracks,
                currentIndex = currentIndex,
                isPlaying = mc.isPlaying,
                durationMs = mc.duration.takeIf { it > 0L } ?: (currentTrack?.durationMs ?: 0L),
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mc.repeatMode,
                playOrder = playOrder(mc).filter { it in queueTracks.indices }
            )
        }
    }

    private fun playOrder(player: Player): List<Int> {
        val timeline = player.currentTimeline
        val shuffled = player.shuffleModeEnabled
        return generateSequence(timeline.getFirstWindowIndex(shuffled).takeIf { it != C.INDEX_UNSET }) { index ->
            timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffled).takeIf { it != C.INDEX_UNSET }
        }.take(timeline.windowCount).toList()
    }

    /** Turns the shuffle on and plays all of [tracks], beginning with one that is due in this round. */
    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        scope.launch {
            val heard = libraryRepository.getHeardInShuffleRound()
            val start = FairShuffle.firstIndex(tracks.map { it.id }, state.value.currentTrack?.id, heard)
            controller?.shuffleModeEnabled = true
            playTracks(tracks, start)
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val mc = controller ?: return
        val items = tracks.map(AutoMediaTree::trackToMediaItem)
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        mc.setMediaItems(items, safeIndex, 0L)
        mc.prepare()
        mc.play()
        syncStateFromController()
    }

    fun addToQueue(track: Track) {
        val mc = controller ?: return
        mc.addMediaItem(AutoMediaTree.trackToMediaItem(track))
        if (mc.mediaItemCount == 1) {
            mc.prepare()
            mc.play()
        }
        syncStateFromController()
    }

    fun playNext(track: Track) {
        val mc = controller ?: return
        val insertIndex = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
        mc.addMediaItem(insertIndex, AutoMediaTree.trackToMediaItem(track))
        syncStateFromController()
    }

    fun playPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    /** Stops and empties the queue, so there is no current song anymore. */
    fun close() {
        val mc = controller ?: return
        mc.clearMediaItems()
        mc.stop()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _positionMs.value = positionMs.coerceAtLeast(0L)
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
