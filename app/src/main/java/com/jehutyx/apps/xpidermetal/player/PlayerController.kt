package com.jehutyx.apps.xpidermetal.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.StreamQuality
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinFailure
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Indices of [queue] in the order they play, which differs from it when shuffling. */
    val playOrder: List<Int> = emptyList(),
    /** Whether there is another song to skip to, also counting the repetition of the queue. */
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false
)

@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val streaming: JellyfinStreaming,
    private val lastQueueStore: LastQueueStore,
    private val mixMode: MixMode,
    private val shuffler: QueueShuffler,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null

    /** Follows the database, so favorites and lyrics badges stay current in the queue. */
    private var tracksById: Map<Long, Track> = emptyMap()

    /** The queue as it was read from the player, and for which [Timeline] and shuffle mode. */
    private class LoadedQueue(val timeline: Timeline, val isShuffled: Boolean, val songs: QueueSongs, val playOrder: List<Int>)

    private var loadedQueue: LoadedQueue? = null
    private var queueJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /** Apart from [state] because it changes many times a second: collect it as deep in the UI as possible. */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    /** What to do once the user has chosen the quality. Null while there is nothing to ask. */
    private val pendingPlay = MutableStateFlow<(() -> Unit)?>(null)
    val mustChooseQuality: StateFlow<Boolean> =
        pendingPlay.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false)

    private val _messages = Channel<String>(Channel.CONFLATED)

    /** Why something doesn't play. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** Exact position, not limited to the ticker's resolution. */
    fun currentPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L

    /** False until the player says what it has. Before that, an empty [state] means nothing. */
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()
    private var retryJob: Job? = null
    private var failures = 0

    // Before the init, which already uses it
    private val connectionListener = object : MediaController.Listener {
        /** Android ended the service, or it failed. What was on screen stays there until the new one answers. */
        override fun onDisconnected(controller: MediaController) {
            if (this@PlayerController.controller !== controller) return
            this@PlayerController.controller = null
            positionTickerJob?.cancel()
            queueJob?.cancel()
            loadedQueue = null
            _isReady.value = false
            _state.update { it.copy(isPlaying = false) }
            retryLater()
        }
    }

    init {
        connect()
        scope.launch {
            libraryRepository.knownTracks.map { tracks -> tracks.associateBy { it.id } }.flowOn(Dispatchers.Default).collect { byId ->
                tracksById = byId
                val loaded = loadedQueue ?: return@collect
                loadedQueue = LoadedQueue(loaded.timeline, loaded.isShuffled, loaded.songs.updatedWith(byId), loaded.playOrder)
                syncStateFromController()
            }
        }
    }

    private fun connect() {
        val token = SessionToken(context, ComponentName(context, XpiderPlaybackService::class.java))
        val future = MediaController.Builder(context, token).setListener(connectionListener).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mc = future.get()
                    controller = mc
                    failures = 0
                    mc.addListener(playerListener)
                    syncStateFromController()
                    startPositionTicker()
                } catch (e: ExecutionException) {
                    Log.w("PlayerController", "The player did not answer", e)
                    retryLater()
                } catch (_: CancellationException) {
                    retryLater()
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    /** Each time later, and not forever: [ensureConnected] tries again when the user comes back. */
    private fun retryLater() {
        if (failures >= MAX_RETRIES) return
        failures++
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(RETRY_MS * failures)
            connect()
        }
    }

    /** Without this, an app that lost the player would show that there is no song until it was opened anew. */
    fun ensureConnected() {
        if (controller?.isConnected == true || controllerFuture?.isDone == false) return
        failures = 0
        retryJob?.cancel()
        connect()
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncStateFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            // Their own player tells it, once it has given up
            if (controller?.currentMediaItem.isBroadcast) return
            scope.launch {
                // The service may be trying again in another way
                delay(1_500L)
                if (controller?.playerError == null) return@launch
                val isNetwork = error.errorCode in 2000..2999
                val isStreamed = state.value.currentTrack?.isStreamed == true
                _messages.trySend(
                    strings.get(if (isNetwork && isStreamed) R.string.play_error_network else R.string.play_error)
                )
            }
        }
    }

    /** Only while it moves and somebody looks at it: otherwise it would keep the phone busy with the screen off. */
    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            combine(
                state.map { it.isPlaying }.distinctUntilChanged(),
                _positionMs.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
                ::Pair
            ).collectLatest { (isPlaying, isWatched) ->
                if (!isWatched) return@collectLatest
                _positionMs.value = currentPositionMs()
                while (isPlaying && currentCoroutineContext().isActive) {
                    delay(100L)
                    _positionMs.value = currentPositionMs()
                }
            }
        }
    }

    /** The queue is only read again when it is another one, since it can have thousands of songs. */
    private fun syncStateFromController() {
        val mc = controller ?: return
        val timeline = mc.currentTimeline
        val isShuffled = mc.shuffleModeEnabled
        loadedQueue?.takeIf { it.timeline === timeline && it.isShuffled == isShuffled }?.let { return showState(mc, it) }

        queueJob?.cancel()
        queueJob = scope.launch {
            val ids = (0 until mc.mediaItemCount).map { AutoMediaTree.extractTrackId(mc.getMediaItemAt(it).mediaId) }
            val order = playOrder(mc)
            val unknown = ids.filterNotNull().filter { it !in tracksById }.distinct()
            val found = if (unknown.isEmpty()) emptyMap() else libraryRepository.getTracksByIds(unknown).associateBy { it.id }
            val loaded = LoadedQueue(timeline, isShuffled, QueueSongs.of(ids) { tracksById[it] ?: found[it] }, order)
            loadedQueue = loaded
            showState(mc, loaded)
        }
    }

    private fun showState(mc: MediaController, loaded: LoadedQueue) {
        val songs = loaded.songs
        val currentIndex = songs.indexOf(mc.currentMediaItemIndex)
        val currentTrack = songs.tracks.getOrNull(currentIndex)
        _positionMs.value = currentPositionMs()
        _state.value = PlaybackUiState(
            currentTrack = currentTrack,
            queue = songs.tracks,
            currentIndex = currentIndex,
            isPlaying = mc.isPlaying,
            durationMs = mc.duration.takeIf { it > 0L } ?: (currentTrack?.durationMs ?: 0L),
            shuffleEnabled = mc.shuffleModeEnabled,
            repeatMode = mc.repeatMode,
            playOrder = songs.orderOf(loaded.playOrder),
            // Repeating a queue of one song would only lead to itself
            hasNext = mc.mediaItemCount > 1 && mc.hasNextMediaItem(),
            hasPrevious = mc.mediaItemCount > 1 && mc.hasPreviousMediaItem()
        )
        _isReady.value = true
    }

    /** Where the song at [index] of the queue on screen is in the player. */
    private fun playerIndexOf(index: Int): Int? = loadedQueue?.songs?.playerIndexOf(index)

    private fun playOrder(player: Player): List<Int> {
        val timeline = player.currentTimeline
        val shuffled = player.shuffleModeEnabled
        return generateSequence(timeline.getFirstWindowIndex(shuffled).takeIf { it != C.INDEX_UNSET }) { index ->
            timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffled).takeIf { it != C.INDEX_UNSET }
        }.take(timeline.windowCount).toList()
    }

    /** Turns the shuffle on and plays all of [tracks], beginning with one that the chosen method puts first. */
    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        scope.launch {
            val start = shuffler.firstIndex(tracks, avoid = state.value.currentTrack?.id)
            controller?.shuffleModeEnabled = true
            playTracks(tracks, start)
        }
    }

    /** Turns the shuffle off and plays all of [tracks] from the first one. */
    fun playInOrder(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        controller?.shuffleModeEnabled = false
        playTracks(tracks)
    }

    fun chooseQuality(quality: StreamQuality, remember: Boolean) {
        val play = pendingPlay.value ?: return
        pendingPlay.value = null
        scope.launch {
            streaming.choose(quality, remember)
            play()
        }
    }

    fun dismissQuality() {
        pendingPlay.value = null
    }

    /** Runs [play] once the server is found and the quality is known, if [tracks] need them. */
    private fun whenReady(tracks: List<Track>, first: Track, play: () -> Unit) {
        if (tracks.none { it.isStreamed }) return play()
        scope.launch {
            if (first.isStreamed) {
                try {
                    streaming.connect()
                } catch (e: JellyfinException) {
                    val isSignedOut = e.failure == JellyfinFailure.SIGNED_OUT
                    _messages.trySend(
                        strings.get(if (isSignedOut) R.string.jellyfin_error_signed_out else R.string.play_error_network)
                    )
                    return@launch
                }
            }
            if (streaming.mustAsk(tracks)) pendingPlay.value = play else play()
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        whenReady(tracks, tracks[startIndex.coerceIn(tracks.indices)]) { play(tracks, startIndex) }
    }

    /** In order, each song going into the next one. */
    fun playMix(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        controller?.shuffleModeEnabled = false
        whenReady(tracks, tracks.first()) { play(tracks, 0, isMix = true) }
    }

    private fun play(tracks: List<Track>, startIndex: Int, isMix: Boolean = false) {
        val mc = controller ?: return
        if (isMix) mixMode.requestForNextQueue()
        val items = tracks.map(AutoMediaTree::trackToMediaItem)
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        mc.setMediaItems(items, safeIndex, 0L)
        mc.prepare()
        mc.play()
        syncStateFromController()
    }

    fun addToQueue(track: Track) = whenReady(listOf(track), track) {
        val mc = controller ?: return@whenReady
        // The queue waits for the radio to end, and a station has no end
        if (mc.currentMediaItem.isBroadcast && lastQueueStore.add(track.id, isNext = false)) return@whenReady
        mc.addMediaItem(AutoMediaTree.trackToMediaItem(track))
        if (mc.mediaItemCount == 1) {
            mc.prepare()
            mc.play()
        }
        syncStateFromController()
    }

    fun playNext(track: Track) = whenReady(listOf(track), track) {
        val mc = controller ?: return@whenReady
        if (mc.currentMediaItem.isBroadcast && lastQueueStore.add(track.id, isNext = true)) return@whenReady
        val insertIndex = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
        mc.addMediaItem(insertIndex, AutoMediaTree.trackToMediaItem(track))
        syncStateFromController()
    }

    /**
     * Plays [track] without losing the queue. If the player was closed, the last queue comes back first. A song that is not
     * in the queue is put after the current one.
     */
    fun goOnWith(track: Track) {
        scope.launch {
            val mc = controller ?: return@launch
            if (mc.mediaItemCount == 0 || mc.currentMediaItem.isBroadcast) {
                lastQueueStore.requestLast(replacesBroadcast = true)
                withTimeoutOrNull(RESTORE_MS) { state.first { it.queue.isNotEmpty() } }
            }
            val playback = state.value
            // The same song can be there several times
            val index = playback.queue.indices.filter { playback.queue[it].id == track.id }.minByOrNull { abs(it - playback.currentIndex) }
            when {
                playback.queue.isEmpty() -> playTracks(listOf(track))
                index == playback.currentIndex -> if (!playback.isPlaying) playPause()
                index != null -> playQueueIndex(index)
                else -> whenReady(listOf(track), track) {
                    val next = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
                    mc.addMediaItem(next, AutoMediaTree.trackToMediaItem(track))
                    mc.seekTo(next, 0L)
                    mc.prepare()
                    mc.play()
                    syncStateFromController()
                }
            }
        }
    }

    fun playPause() {
        val mc = controller ?: return
        if (mc.isPlaying) return mc.pause()
        if (mc.playbackState != Player.STATE_IDLE) return mc.play()
        // After an error, or with the queue of the last time
        val first = state.value.currentTrack ?: return
        whenReady(state.value.queue, first) {
            mc.prepare()
            mc.play()
        }
    }

    fun pause() {
        controller?.pause()
    }

    /** Puts back what was playing the last time, without starting it. */
    fun showLast() {
        ensureConnected()
        lastQueueStore.requestLast()
    }

    /** From the radio or a podcast to the music that was playing before. */
    fun goBackToMusic() {
        scope.launch {
            lastQueueStore.requestLast(replacesBroadcast = true)
            withTimeoutOrNull(RESTORE_MS) { state.first { it.queue.isNotEmpty() } } ?: return@launch
            if (!state.value.isPlaying) playPause()
        }
    }

    /** Stops and empties the queue, so there is no current song anymore. */
    fun close() {
        val mc = controller ?: return
        mc.clearMediaItems()
        mc.stop()
    }

    fun seekTo(positionMs: Long) {
        // With the index, because without it a song that is not prepared yet ignores it
        controller?.let { it.seekTo(it.currentMediaItemIndex, positionMs.coerceAtLeast(0L)) }
        _positionMs.value = positionMs.coerceAtLeast(0L)
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3500L) {
            seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            seekTo(0L)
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
        val playerIndex = playerIndexOf(index) ?: return
        if (playerIndex in 0 until mc.mediaItemCount) {
            mc.seekToDefaultPosition(playerIndex)
            if (mc.playbackState != Player.STATE_IDLE) return mc.play()
            val first = state.value.queue.getOrNull(index) ?: return
            whenReady(state.value.queue, first) {
                mc.prepare()
                mc.play()
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        val from = playerIndexOf(fromIndex) ?: return
        val to = playerIndexOf(toIndex) ?: return
        if (from in 0 until mc.mediaItemCount && to in 0 until mc.mediaItemCount && from != to) {
            mc.moveMediaItem(from, to)
            syncStateFromController()
        }
    }

    /** For songs that no longer exist. If one of them is playing, the next one goes on. */
    fun removeFromQueue(ids: Set<Long>) {
        val mc = controller ?: return
        for (index in mc.mediaItemCount - 1 downTo 0) {
            if (AutoMediaTree.extractTrackId(mc.getMediaItemAt(index).mediaId) in ids) mc.removeMediaItem(index)
        }
        syncStateFromController()
    }

    fun removeQueueItem(index: Int) {
        val mc = controller ?: return
        val playerIndex = playerIndexOf(index) ?: return
        if (playerIndex in 0 until mc.mediaItemCount) {
            mc.removeMediaItem(playerIndex)
            syncStateFromController()
        }
    }

    private companion object {
        /** For the service to read the last queue. */
        const val RESTORE_MS = 3_000L
        const val RETRY_MS = 1_000L
        const val MAX_RETRIES = 5
    }
}
