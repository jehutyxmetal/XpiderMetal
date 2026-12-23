package com.xpidermetal.app.player

import com.xpidermetal.app.ui.components.appLogoCover
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.xpidermetal.app.MainActivity
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AudioSettings
import com.xpidermetal.app.core.model.ReplayGainMode
import com.xpidermetal.app.core.util.FairShuffle
import com.xpidermetal.app.core.util.PlayCounter
import com.xpidermetal.app.data.jellyfin.JellyfinHttp
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class XpiderPlaybackService : MediaLibraryService() {

    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var settingsRepository: AppSettingsRepository
    @Inject lateinit var autoMediaTree: AutoMediaTree
    @Inject lateinit var equalizerController: EqualizerController
    @Inject lateinit var sleepTimerManager: SleepTimerManager
    @Inject lateinit var jellyfinHttp: JellyfinHttp
    @Inject lateinit var jellyfinStreaming: JellyfinStreaming

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val replayGainProcessor = ReplayGainAudioProcessor()

    private var player: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var latestAudioSettings: AudioSettings = AudioSettings()

    /** Running while the player is paused between two tracks because gapless playback is off. */
    private var trackGapJob: Job? = null
    private var shuffleJob: Job? = null

    /** Running while there is sound. */
    private var listeningJob: Job? = null
    private val playCounter = PlayCounter()

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(replayGainProcessor))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Files of the phone, and the server through its own client
        val dataSources = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(jellyfinHttp.client))

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(JellyfinMediaSourceFactory(DefaultMediaSourceFactory(dataSources), jellyfinStreaming))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                pauseAtEndOfMediaItems = false
            }

        player = exoPlayer
        equalizerController.attachToAudioSession(exoPlayer.audioSessionId)

        sleepTimerManager.setPauseCallback {
            player?.pause()
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizerController.attachToAudioSession(audioSessionId)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                trackGapJob?.cancel()
                trackGapJob = null
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    if (sleepTimerManager.onStoppedAtTrackEnd()) return
                    trackGapJob = serviceScope.launch {
                        delay(TRACK_GAP_MS)
                        exoPlayer.play()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                listeningJob?.cancel()
                listeningJob = if (isPlaying) serviceScope.launch { countListening(exoPlayer) } else null
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) refreshShuffleOrder(exoPlayer)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) sleepTimerManager.onQueueEnded()
            }

            override fun onPlayerError(error: PlaybackException) {
                // Some files, like ALAC, depend on the phone. The server can convert them
                val isUnplayable = error.errorCode in
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
                val trackId = exoPlayer.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
                if (!isUnplayable || trackId == null) return
                serviceScope.launch {
                    if (jellyfinStreaming.convertFromNowOn(libraryRepository.getTrackById(trackId)?.contentUri)) {
                        exoPlayer.prepare()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                playCounter.reset()
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    sleepTimerManager.onTrackFinished()
                }
                if (exoPlayer.shuffleModeEnabled &&
                    (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED || isLastBeforeRepeating(exoPlayer))
                ) {
                    refreshShuffleOrder(exoPlayer)
                }
                val trackId = mediaItem?.mediaId?.let(AutoMediaTree::extractTrackId) ?: return
                serviceScope.launch {
                    val isStreamed = libraryRepository.getTrackById(trackId)?.isStreamed == true
                    exoPlayer.setWakeMode(if (isStreamed) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
                    libraryRepository.recordPlay(trackId)
                    applyReplayGainForTrack(trackId)
                }
            }
        })

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_notification) }
        )
        val coverExecutor = DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get()

        mediaLibrarySession = MediaLibrarySession.Builder(this, exoPlayer, LibraryCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(
                DotMatrixBitmapLoader(DataSourceBitmapLoader(coverExecutor, dataSources), coverExecutor) { appLogoCover(this, 384) }
            )
            .build()

        serviceScope.launch {
            sleepTimerManager.state.map { it.stopsAfterThisTrack }.distinctUntilChanged().collect {
                updatePauseAtTrackEnd(exoPlayer)
            }
        }

        serviceScope.launch {
            settingsRepository.audioSettings.collectLatest { settings ->
                latestAudioSettings = settings
                equalizerController.applySettings(settings)
                updatePauseAtTrackEnd(exoPlayer)
                val activeTrackId = exoPlayer.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
                if (activeTrackId != null) {
                    applyReplayGainForTrack(activeTrackId)
                } else {
                    replayGainProcessor.setGainDb(0f)
                }
            }
        }
    }

    private suspend fun countListening(player: Player) {
        var last = SystemClock.elapsedRealtime()
        while (currentCoroutineContext().isActive) {
            delay(1_000L)
            val now = SystemClock.elapsedRealtime()
            if (playCounter.listen(now - last, player.duration)) {
                player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
                    // Not lost if the player is paused at that very moment
                    ?.let { trackId -> serviceScope.launch { libraryRepository.countPlay(trackId) } }
            }
            last = now
        }
    }

    /** The sleep timer also stops exactly at the end of its last song, not once the next one sounds. */
    @OptIn(UnstableApi::class)
    private fun updatePauseAtTrackEnd(player: ExoPlayer) {
        player.pauseAtEndOfMediaItems =
            !latestAudioSettings.gaplessEnabled || sleepTimerManager.state.value.stopsAfterThisTrack
    }

    /** Repeating the queue deals it again, instead of playing the same shuffled order in a loop. */
    private fun isLastBeforeRepeating(player: Player): Boolean =
        player.repeatMode == Player.REPEAT_MODE_ALL &&
            player.mediaItemCount > 1 &&
            player.currentTimeline.getLastWindowIndex(true) == player.currentMediaItemIndex

    @OptIn(UnstableApi::class)
    private fun refreshShuffleOrder(player: ExoPlayer) {
        shuffleJob?.cancel()
        shuffleJob = serviceScope.launch {
            val heard = libraryRepository.getHeardInShuffleRound()
            if (!player.shuffleModeEnabled || player.mediaItemCount == 0) return@launch
            val ids = (0 until player.mediaItemCount).map { index ->
                AutoMediaTree.extractTrackId(player.getMediaItemAt(index).mediaId) ?: -1L
            }
            player.setShuffleOrder(QueueShuffleOrder(FairShuffle.order(ids, player.currentMediaItemIndex, heard)))
        }
    }

    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // Android may not let the service return to the foreground once the gap has passed
        super.onUpdateNotification(session, startInForegroundRequired || trackGapJob?.isActive == true)
    }

    private suspend fun applyReplayGainForTrack(trackId: Long) {
        val settings = latestAudioSettings
        if (settings.replayGainMode == ReplayGainMode.OFF) {
            replayGainProcessor.setGainDb(0f)
            return
        }
        val track = libraryRepository.getTrackById(trackId)
        val tagGain = when (settings.replayGainMode) {
            ReplayGainMode.TRACK -> track?.replayGainTrackDb ?: track?.replayGainAlbumDb
            ReplayGainMode.ALBUM -> track?.replayGainAlbumDb ?: track?.replayGainTrackDb
            ReplayGainMode.OFF -> null
        }
        val effectiveGain = (tagGain ?: settings.replayGainFallbackDb) + settings.replayGainPreampDb
        replayGainProcessor.setGainDb(effectiveGain)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onDestroy() {
        sleepTimerManager.cancel()
        equalizerController.release()
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        player?.release()
        player = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TRACK_GAP_MS = 700L
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            LibraryResult.ofItem(autoMediaTree.getRootItem(), params)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val all = autoMediaTree.getChildren(parentId)
            val fromIndex = (page * pageSize).coerceAtMost(all.size)
            val toIndex = (fromIndex + pageSize).coerceAtMost(all.size)
            val slice = if (pageSize <= 0) all else all.subList(fromIndex, toIndex)
            LibraryResult.ofItemList(ImmutableList.copyOf(slice), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            val trackId = AutoMediaTree.extractTrackId(mediaId)
            val track = trackId?.let { libraryRepository.getTrackById(it) }
            if (track != null) {
                LibraryResult.ofItem(AutoMediaTree.trackToMediaItem(track), null)
            } else {
                LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = serviceScope.future {
            autoMediaTree.resolveMediaItems(mediaItems).toMutableList()
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = serviceScope.future {
            val results = autoMediaTree.search(query)
            session.notifySearchResultChanged(browser, query, results.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val results = autoMediaTree.search(query)
            LibraryResult.ofItemList(ImmutableList.copyOf(results), params)
        }
    }
}
