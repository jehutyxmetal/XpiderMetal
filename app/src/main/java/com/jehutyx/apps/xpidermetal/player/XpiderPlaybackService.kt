package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.widget.SurpriseWidgets
import com.jehutyx.apps.xpidermetal.widget.LyricsWidgets
import com.jehutyx.apps.xpidermetal.widget.WidgetSong
import com.jehutyx.apps.xpidermetal.widget.WidgetCommand
import com.jehutyx.apps.xpidermetal.widget.PlayerWidgets
import com.jehutyx.apps.xpidermetal.data.tags.CoverVersions
import com.jehutyx.apps.xpidermetal.core.util.SongSkip
import com.jehutyx.apps.xpidermetal.data.audio.PlayingSongs
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastHttp
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.repository.SkipRepository
import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import com.jehutyx.apps.xpidermetal.ui.components.appLogoCover
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import android.app.ActivityManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AudioSettings
import com.jehutyx.apps.xpidermetal.core.model.HeadsetAction
import com.jehutyx.apps.xpidermetal.core.model.HeadsetKind
import com.jehutyx.apps.xpidermetal.core.model.HeadsetSettings
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.PlayCounter
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinHttp
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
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
    @Inject lateinit var autoEqualizer: AutoEqualizerMode
    @Inject lateinit var sleepTimerManager: SleepTimerManager
    @Inject lateinit var sleepVolume: SleepVolume
    @Inject lateinit var sleepHistory: SleepHistoryRecorder
    @Inject lateinit var jellyfinHttp: JellyfinHttp
    @Inject lateinit var jellyfinStreaming: JellyfinStreaming
    @Inject lateinit var audioSpectrum: AudioSpectrum
    @Inject lateinit var lastQueueStore: LastQueueStore
    @Inject lateinit var visRepository: VisRepository
    @Inject lateinit var skipRepository: SkipRepository
    @Inject lateinit var mixMode: MixMode
    @Inject lateinit var songAnalysis: SongAnalysisRepository
    @Inject lateinit var playingSongs: PlayingSongs
    @Inject lateinit var strings: AppStrings
    @Inject lateinit var playerWidgets: PlayerWidgets
    @Inject lateinit var sleepStarter: SleepStarter
    @Inject lateinit var lyricsWidgets: LyricsWidgets
    @Inject lateinit var surpriseWidgets: SurpriseWidgets
    @Inject lateinit var lyricsRepository: LyricsRepository
    @Inject lateinit var queueShuffler: QueueShuffler
    @Inject lateinit var broadcastSession: BroadcastSession
    @Inject lateinit var broadcastHttp: BroadcastHttp
    @Inject lateinit var broadcastRepository: BroadcastRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val trackGains = TrackGains()
    private val replayGainProcessor = ReplayGainAudioProcessor(trackGains::dbOf)

    private var player: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private val queueNotification = QueueNotification(
        this,
        isFavorite = { isCurrentFavorite },
        favoriteIntent = { Intent(this, XpiderPlaybackService::class.java).setAction(ACTION_FAVORITE) },
        closeIntent = { Intent(this, XpiderPlaybackService::class.java).setAction(ACTION_CLOSE) }
    )
    private var latestAudioSettings: AudioSettings = AudioSettings()

    /** Running while the player is paused between two tracks because gapless playback is off. */
    private var trackGapJob: Job? = null
    private var shuffleJob: Job? = null
    private var widgetJob: Job? = null
    private var lyricsJob: Job? = null

    /** Running while there is sound. */
    private var listeningJob: Job? = null
    private val playCounter = PlayCounter(PlayCounter.ENOUGH_MS)

    /** For the history, which only has the songs that were heard for at least half of their length. */
    private val historyCounter = PlayCounter()

    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private var headsetMonitor: HeadsetMonitor? = null
    private var headsetSettings = HeadsetSettings()
    private var headsetConnectedAt: Long? = null
    private var resumeJob: Job? = null

    /** The service is in the foreground only to resume, and must leave it otherwise. */
    private var resumeStartedService = false

    /** For the buttons of the notification and of the car. */
    private val currentTrackId = MutableStateFlow<Long?>(null)

    /** The station or the episode, if that is what plays. */
    private val currentBroadcast = MutableStateFlow<String?>(null)
    private val isShuffled = MutableStateFlow(false)
    private var isCurrentVis = false
    private var isCurrentFavorite = false

    /** While the last queue is put back, which is not the user choosing something. */
    private var isRestoring = false

    private var songMixer: SongMixer? = null

    /** While a mix goes to the next song: the one before it was heard until its end. */
    private var isMixing = false

    private val headsetButton = HeadsetButton(serviceScope, ::onHeadsetPresses) { player?.let { seekBy(it, SEEK_STEP_MS) } }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val sink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(replayGainProcessor))
                    .build()
                return SpectrumAudioSink(sink, audioSpectrum)
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>
            ) {
                out += SongAudioRenderer(
                    context, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink, replayGainProcessor
                )
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Files of the phone, and the server through its own client
        val dataSources = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(jellyfinHttp.client))
        val songSources = JellyfinMediaSourceFactory(DefaultMediaSourceFactory(SongDataSource.Factory(dataSources, playingSongs)), jellyfinStreaming)
        val broadcastData = OkHttpDataSource.Factory(broadcastHttp.client).setUserAgent(HttpHeaders.APP_USER_AGENT)
        val mediaSources = BroadcastSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, broadcastData)), songSources)

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSources)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                pauseAtEndOfMediaItems = false
            }

        player = exoPlayer
        equalizerController.attachToAudioSession(exoPlayer.audioSessionId)

        val mixer = SongMixer(
            main = exoPlayer,
            scope = serviceScope,
            buildTail = { buildMixTail(exoPlayer, mediaSources, audioAttributes) },
            featuresOf = { mediaId ->
                AutoMediaTree.extractTrackId(mediaId)?.let { libraryRepository.getTrackById(it) }?.let { songAnalysis.featuresOf(it) }
            },
            canMix = { !sleepTimerManager.state.value.stopsAfterThisTrack },
            goTo = { index, positionMs ->
                isMixing = true
                exoPlayer.seekTo(index, positionMs)
                isMixing = false
            }
        )
        songMixer = mixer
        serviceScope.launch {
            combine(mixMode.isOn, settingsRepository.mixSettings) { isOn, settings ->
                settings.takeIf { isOn }
            }
                .distinctUntilChanged()
                .collect {
                    mixer.setSettings(it)
                    updatePauseAtTrackEnd(exoPlayer)
                }
        }

        // A station has no end to wait for
        sleepTimerManager.setPauseCallback(isPlaying = { exoPlayer.isPlaying && !exoPlayer.currentMediaItem.isStation }) {
            // Between two songs it is already paused, about to go on
            trackGapJob?.cancel()
            exoPlayer.pause()
        }
        sleepTimerManager.addEndListener(onSleepEnded)
        sleepVolume.restoreIfForgotten()

        broadcastSession.attach(exoPlayer, serviceScope, onSong = sleepTimerManager::onTrackFinished)
        exoPlayer.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(*WIDGET_EVENTS)) refreshWidgets()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizerController.attachToAudioSession(audioSessionId)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                onHeadsetPause(!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
                savePlace(exoPlayer)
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
                isShuffled.value = shuffleModeEnabled
                savePlace(exoPlayer)
                if (shuffleModeEnabled && !isRestoring) refreshShuffleOrder(exoPlayer)
            }

            override fun onRepeatModeChanged(repeatMode: Int) = savePlace(exoPlayer)

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
                if (isRestoring) return
                saveQueue(exoPlayer)
                // Closed by the user: there is nothing left to fall asleep to
                if (exoPlayer.mediaItemCount == 0) sleepTimerManager.cancel()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason != Player.DISCONTINUITY_REASON_SEEK) return
                savePlace(exoPlayer)
                // Before the transition, which begins to count the next song
                val isSkip = SongSkip.isSkip(
                    positionMs = oldPosition.positionMs,
                    isHeard = playCounter.isCounted,
                    isPlaying = exoPlayer.playWhenReady,
                    isNext = !isMixing && isNextSong(exoPlayer, oldPosition.mediaItemIndex, newPosition.mediaItemIndex)
                )
                val skippedId = oldPosition.mediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
                if (isSkip && skippedId != null) serviceScope.launch { skipRepository.count(skippedId) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !exoPlayer.currentMediaItem.isStation) sleepTimerManager.onQueueEnded()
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
                historyCounter.reset()
                sleepHistory.onNewSong()
                currentTrackId.value = mediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
                currentBroadcast.value = mediaItem?.mediaId?.takeIf(BroadcastId::isBroadcast)
                if (mediaItem.isBroadcast) return
                if (isRestoring) return
                savePlace(exoPlayer)
                if (isMixing || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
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
                    adaptTo(trackId, exoPlayer)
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
            FixedNotificationProvider(DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_notification) })
        )
        val coverExecutor = DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get()

        mediaLibrarySession = MediaLibrarySession.Builder(this, exoPlayer, LibraryCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(
                DotMatrixBitmapLoader(
                    CoilBitmapLoader(this, serviceScope, DataSourceBitmapLoader(coverExecutor, dataSources), COVER_SIZE), coverExecutor
                ) { appLogoCover(this, COVER_SIZE) }
            )
            .build()

        serviceScope.launch {
            // The favorites tell when it changes, also from the app
            val isFavorite = combine(currentTrackId, libraryRepository.favorites) { trackId, _ -> trackId }
                .mapLatest { trackId -> trackId?.let { libraryRepository.getTrackById(it) }?.isFavorite == true }
            val isVis = combine(currentTrackId, visRepository.ids) { trackId, ids -> trackId in ids }
            val station = currentBroadcast.flatMapLatest { id -> BroadcastId.stationId(id)?.let(broadcastRepository::observeStation) ?: flowOf(null) }
            val ofSong = combine(isVis, isFavorite, isShuffled, ::Triple)
            val ofBroadcast = combine(currentBroadcast, station.map { it?.isFavorite == true }, ::Pair)
            combine(ofSong, ofBroadcast, ::Pair).distinctUntilChanged().collect { (song, broadcast) ->
                val (isVis, isFavorite, isShuffled) = song
                val (broadcastId, isFavoriteStation) = broadcast
                isCurrentVis = isVis
                isCurrentFavorite = if (broadcastId == null) isFavorite else isFavoriteStation
                refreshWidgets()
                mediaLibrarySession?.setCustomLayout(
                    when {
                        broadcastId == null -> PlayerButtons.of(isVis, isFavorite, isShuffled, strings)
                        BroadcastId.stationId(broadcastId) != null -> PlayerButtons.ofStation(isFavoriteStation, strings)
                        else -> PlayerButtons.ofEpisode(strings)
                    }
                )
                // Media3 only looks after its own notification
                if (exoPlayer.playbackState == Player.STATE_IDLE && exoPlayer.mediaItemCount > 0) updateNotification()
            }
        }
        serviceScope.launch {
            // Another way of shuffling is for the songs that are already in the queue too
            settingsRepository.shuffleMethod.drop(1).collect { refreshShuffleOrder(exoPlayer) }
        }
        serviceScope.launch {
            settingsRepository.headsetSettings.collect { settings ->
                headsetSettings = settings
                exoPlayer.setHandleAudioBecomingNoisy(settings.pauseOnDisconnect)
            }
        }
        serviceScope.launch {
            // Android also starts the service by itself, and a closed player must not come back because of that
            if (!lastQueueStore.isClosed) showLastQueue(exoPlayer)
            lastQueueStore.requests.collectLatest { replacesBroadcast ->
                if (replacesBroadcast) leaveBroadcast(exoPlayer)
                showLastQueue(exoPlayer)
                if (exoPlayer.mediaItemCount > 0) return@collectLatest
                // The first scan of the library may not have ended yet
                libraryRepository.allTracks.first { it.isNotEmpty() }
                showLastQueue(exoPlayer)
            }
        }
        serviceScope.launch {
            CoverVersions.versions.drop(1).collectLatest { refreshCovers(exoPlayer) }
        }
        serviceScope.launch {
            lyricsRepository.changed.collect {
                lyricsWidgets.forget()
                refreshWidgets()
            }
        }
        playerWidgets.onAsked = { serviceScope.launch { refreshWidgets() } }
        headsetMonitor = HeadsetMonitor(audioManager) { kind ->
            headsetConnectedAt = SystemClock.elapsedRealtime()
            resumeOnConnect(kind)
        }.also { it.start() }

        serviceScope.launch {
            sleepTimerManager.state.map { it.stopsAfterThisTrack }.distinctUntilChanged().collect {
                updatePauseAtTrackEnd(exoPlayer)
            }
        }

        serviceScope.launch {
            autoEqualizer.follow(currentTrackId) {
                exoPlayer.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }
                    ?.let { AutoMediaTree.extractTrackId(exoPlayer.getMediaItemAt(it).mediaId) }
            }
        }
        serviceScope.launch { autoEqualizer.levels.collect(equalizerController::setAutoLevels) }

        serviceScope.launch {
            settingsRepository.audioSettings.collectLatest { settings ->
                latestAudioSettings = settings
                equalizerController.applySettings(settings)
                updatePauseAtTrackEnd(exoPlayer)
            }
        }
        serviceScope.launch {
            combine(libraryRepository.knownTracks, settingsRepository.audioSettings.distinctUntilChanged()) { tracks, settings ->
                tracks.associate { it.id to TrackGains.of(it, settings) }
            }.distinctUntilChanged().flowOn(Dispatchers.Default).collect(trackGains::setAll)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            closePlayer()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_FAVORITE) {
            player?.let { serviceScope.launch { toggleFavorite(it) } }
            return START_NOT_STICKY
        }
        WidgetCommand.of(intent)?.let { command ->
            onWidgetCommand(command)
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_RESUME) return super.onStartCommand(intent, flags, startId)
        // Whatever happens next, Android demands it soon. The player replaces it with its own
        ServiceCompat.startForeground(
            this, DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, resumingNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        mediaLibrarySession?.let(::addSession)
        if (headsetConnectedAt == null) headsetConnectedAt = SystemClock.elapsedRealtime()
        resumeOnConnect(HeadsetKind.BLUETOOTH, wasStartedForIt = true)
        return START_NOT_STICKY
    }

    /** It shares the audio session, so the equalizer is also the same. The focus is the business of the other one. */
    @OptIn(UnstableApi::class)
    private fun buildMixTail(main: ExoPlayer, mediaSources: MediaSource.Factory, attributes: AudioAttributes): ExoPlayer {
        val gain = ReplayGainAudioProcessor(trackGains::dbOf).apply { trackId = replayGainProcessor.trackId }
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(gain)).build()
        }
        return ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSources)
            .setAudioAttributes(attributes, /* handleAudioFocus = */ false)
            .build()
            .also { it.audioSessionId = main.audioSessionId }
    }

    @OptIn(UnstableApi::class)
    private fun resumingNotification(): Notification {
        return NotificationCompat.Builder(this, QueueNotification.createChannel(this))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .build()
    }

    private fun resumeOnConnect(kind: HeadsetKind, wasStartedForIt: Boolean = false) {
        val mustRelease = wasStartedForIt || resumeStartedService
        resumeStartedService = mustRelease
        resumeJob?.cancel()
        resumeJob = serviceScope.launch {
            // The sound takes a moment to move to what has just been connected
            delay(CONNECT_SETTLE_MS)
            val player = player ?: return@launch
            val isWanted = settingsRepository.headsetSettings.first()
                .shouldResume(kind, lastQueueStore.wasPausedByDisconnect)
            if (isWanted && !player.playWhenReady && audioManager.isFree() && restoreQueue(player)) {
                Util.handlePlayButtonAction(player)
            }
            resumeStartedService = false
            if (mustRelease && !player.playWhenReady) {
                // In place of the one that says that it is resuming
                if (player.mediaItemCount > 0) return@launch updateNotification()
                ServiceCompat.stopForeground(this@XpiderPlaybackService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** The player may be closed, or not even running: then it goes on with the last queue. */
    @OptIn(UnstableApi::class)
    private fun onWidgetCommand(command: WidgetCommand) {
        // Android demands it soon, unless it already is
        if (foregroundServiceType == ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE) {
            ServiceCompat.startForeground(
                this, DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, resumingNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        }
        mediaLibrarySession?.let(::addSession)
        serviceScope.launch {
            val player = player ?: return@launch
            val songs = when (command) {
                WidgetCommand.SURPRISE -> libraryRepository.allTracks.first().filter(surpriseWidgets.era::matches)
                WidgetCommand.PLAY_VIS -> visRepository.songs.first()
                else -> emptyList()
            }
            if (songs.isNotEmpty()) return@launch playShuffled(songs, player)
            val canPlay = restoreQueue(player, evenIfClosed = true)
            if (player.mediaItemCount == 0) {
                ServiceCompat.stopForeground(this@XpiderPlaybackService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }
            when (command) {
                WidgetCommand.PLAY_PAUSE -> if (canPlay || player.playWhenReady) Util.handlePlayPauseButtonAction(player)
                WidgetCommand.NEXT -> player.seekToNextMediaItem()
                WidgetCommand.PREVIOUS -> player.seekToPrevious()
                WidgetCommand.SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                WidgetCommand.FAVORITE -> toggleFavorite(player)
                WidgetCommand.VIS -> toggleVis(player)
                // There are no such songs
                WidgetCommand.SURPRISE, WidgetCommand.PLAY_VIS -> Unit
                WidgetCommand.SLEEP -> if (canPlay) {
                    // Without music there would be nothing to fall asleep to
                    sleepStarter.start(settingsRepository.sleepSettings.first())
                    if (!player.isPlaying) Util.handlePlayButtonAction(player)
                }
            }
            updateNotification()
        }
    }

    /** Like the app does it, but without anybody to ask: what the server would have to send waits for the app if it can't be had. */
    private suspend fun playShuffled(songs: List<Track>, player: Player) {
        val streamed = songs.any { it.isStreamed }
        val canStream = streamed && !jellyfinStreaming.mustAsk(songs) && try {
            jellyfinStreaming.connect()
            true
        } catch (_: JellyfinException) {
            false
        }
        val playable = if (streamed && !canStream) songs.filterNot { it.isStreamed } else songs
        if (playable.isEmpty()) {
            if (player.mediaItemCount == 0) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }
        val current = player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
        val start = queueShuffler.firstIndex(playable, avoid = current).coerceIn(playable.indices)
        player.shuffleModeEnabled = true
        player.setMediaItems(playable.map(AutoMediaTree::trackToMediaItem), start, 0L)
        player.prepare()
        player.play()
    }

    /** The songs of the queue whose cover has just changed get its new address, which also reaches the notification. */
    private suspend fun refreshCovers(player: ExoPlayer) {
        fun idAt(index: Int) = AutoMediaTree.extractTrackId(player.getMediaItemAt(index).mediaId)
        val ids = (0 until player.mediaItemCount).mapNotNull(::idAt).distinct()
        val covers = libraryRepository.getTracksByIds(ids).associate { it.id to CarCovers.uriOf(it.albumArtUri) }
        // It is the same queue: there is nothing to save
        isRestoring = true
        try {
            for (index in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(index)
                val cover = covers[idAt(index)] ?: continue
                if (item.mediaMetadata.artworkUri == cover) continue
                val metadata = item.mediaMetadata.buildUpon().setArtworkUri(cover).build()
                player.replaceMediaItem(index, item.buildUpon().setMediaMetadata(metadata).build())
            }
        } finally {
            isRestoring = false
        }
        // Media3 only looks after its own
        if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) updateNotification()
        refreshWidgets()
    }

    /** Several things change at once, and it is drawn only once. */
    private fun refreshWidgets() {
        widgetJob?.cancel()
        widgetJob = serviceScope.launch {
            delay(WIDGET_SETTLE_MS)
            val player = player ?: return@launch
            val track = player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)?.let { libraryRepository.getTrackById(it) }
            lyricsJob?.cancel()
            player.currentMediaItem?.takeIf { it.isBroadcast }?.let { item ->
                lyricsWidgets.redraw()
                return@launch playerWidgets.show(broadcastForWidget(item, player))
            }
            // Once closed, the last song stays: the widget can go on with it
            if (track == null) {
                playerWidgets.showStopped()
                lyricsWidgets.redraw()
                return@launch
            }
            val isPlaying = player.isPlaying
            lyricsJob = serviceScope.launch { lyricsWidgets.follow(track.id, isPlaying) { player.currentPosition } }
            playerWidgets.show(
                WidgetSong(
                    title = track.title,
                    artist = track.artist,
                    coverUri = track.albumArtUri,
                    durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: track.durationMs,
                    positionMs = player.currentPosition,
                    isPlaying = player.isPlaying,
                    isShuffled = player.shuffleModeEnabled,
                    isFavorite = track.isFavorite,
                    isVis = isCurrentVis
                )
            )
        }
    }

    private fun broadcastForWidget(item: MediaItem, player: Player) = WidgetSong(
        title = item.mediaMetadata.title?.toString().orEmpty(),
        artist = item.mediaMetadata.artist?.toString().orEmpty(),
        coverUri = item.mediaMetadata.artworkUri?.let(CarCovers::originalOf)?.toString()?.takeIf { it.isNotEmpty() },
        durationMs = player.duration.takeIf { it != C.TIME_UNSET && !item.isStation } ?: 0L,
        positionMs = if (item.isStation) 0L else player.currentPosition,
        isPlaying = player.isPlaying,
        isShuffled = player.shuffleModeEnabled,
        isFavorite = isCurrentFavorite,
        isVis = false
    )

    /** Empties the player without counting it as closed by the user, because the music comes back right away. */
    private fun leaveBroadcast(player: ExoPlayer) {
        if (!player.currentMediaItem.isBroadcast) return
        isRestoring = true
        try {
            player.pause()
            player.stop()
            player.clearMediaItems()
        } finally {
            isRestoring = false
        }
    }

    /** False if there is nothing to play. */
    private suspend fun restoreQueue(player: ExoPlayer, evenIfClosed: Boolean = false): Boolean {
        if (player.mediaItemCount == 0 && (evenIfClosed || !lastQueueStore.isClosed)) showLastQueue(player)
        if (player.currentMediaItem.isBroadcast) return true
        val trackId = player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId) ?: return false
        if (libraryRepository.getTrackById(trackId)?.isStreamed != true) return true
        return try {
            jellyfinStreaming.connect()
            true
        } catch (_: JellyfinException) {
            false
        }
    }

    /**
     * Paused, in the same song and at the same moment, or with the last song that was heard if there is no queue.
     * It is not prepared: that would use the network for a song of the server.
     */
    @OptIn(UnstableApi::class)
    private suspend fun showLastQueue(player: ExoPlayer) {
        if (player.mediaItemCount > 0) return
        val stored = lastQueueStore.load()
        var tracks = libraryRepository.getTracksByIds(stored?.trackIds.orEmpty())
        var queue = stored?.keeping(tracks.mapTo(HashSet()) { it.id })
        if (queue == null) {
            tracks = listOfNotNull(libraryRepository.getLastPlayed())
            queue = LastQueue(tracks.map { it.id }, 0, 0L, isShuffled = false, repeatMode = Player.REPEAT_MODE_OFF)
        }
        // Something may have been played in the meantime
        if (tracks.isEmpty() || player.mediaItemCount > 0) return
        val current = tracks[queue.index]
        // One that had finished begins again
        val position = queue.positionMs.takeIf { current.durationMs <= 0L || it < current.durationMs - 1_000L } ?: 0L
        isRestoring = true
        try {
            player.pause()
            player.repeatMode = queue.repeatMode
            player.shuffleModeEnabled = queue.isShuffled
            player.setMediaItems(tracks.map(AutoMediaTree::trackToMediaItem), queue.index, position)
            if (queue.shuffleOrder.isNotEmpty()) player.setShuffleOrder(QueueShuffleOrder(queue.shuffleOrder.toIntArray()))
        } finally {
            isRestoring = false
        }
        if (queue.isShuffled && queue.shuffleOrder.isEmpty()) refreshShuffleOrder(player)
        saveQueue(player)
        updateNotification()
        adaptTo(current.id, player)
    }

    private suspend fun adaptTo(trackId: Long, player: ExoPlayer) {
        val track = libraryRepository.getTrackById(trackId)
        player.setWakeMode(if (track?.isStreamed == true) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
        track?.let { trackGains.addIfMissing(it.id, TrackGains.of(it, latestAudioSettings)) }
    }

    private fun saveQueue(player: Player) {
        // Once closed, the last one is kept to show it another time
        lastQueueStore.isClosed = player.mediaItemCount == 0
        // The music that was playing stays there for later
        if (player.mediaItemCount == 0 || player.currentMediaItem.isBroadcast) return
        val timeline = player.currentTimeline
        val order = generateSequence(timeline.getFirstWindowIndex(true)) { timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true) }
            .takeWhile { it != C.INDEX_UNSET }
            .toList()
        lastQueueStore.saveTracks(
            (0 until player.mediaItemCount).mapNotNull { AutoMediaTree.extractTrackId(player.getMediaItemAt(it).mediaId) }, order
        )
        savePlace(player)
    }

    private fun savePlace(player: Player) {
        if (isRestoring || player.mediaItemCount == 0 || player.currentMediaItem.isBroadcast) return
        lastQueueStore.savePlace(
            player.currentMediaItemIndex, player.currentPosition, player.shuffleModeEnabled, player.repeatMode
        )
    }

    private fun onHeadsetPause(isPausedByDisconnect: Boolean) {
        lastQueueStore.wasPausedByDisconnect = isPausedByDisconnect
    }

    private fun onHeadsetPresses(count: Int) {
        val player = player ?: return
        when (count) {
            1 -> Util.handlePlayPauseButtonAction(player)
            2 -> runHeadsetAction(player, headsetSettings.doublePress)
            else -> runHeadsetAction(player, headsetSettings.triplePress)
        }
    }

    private fun runHeadsetAction(player: Player, action: HeadsetAction) {
        if (player.currentMediaItem.isEpisode && action == HeadsetAction.NEXT) return seekBy(player, EPISODE_FORWARD_MS)
        if (player.currentMediaItem.isEpisode && action == HeadsetAction.PREVIOUS) return seekBy(player, -EPISODE_REWIND_MS)
        when (action) {
            HeadsetAction.NEXT -> player.seekToNextMediaItem()
            HeadsetAction.PREVIOUS -> player.seekToPrevious()
            HeadsetAction.FORWARD -> seekBy(player, SEEK_STEP_MS)
            HeadsetAction.REWIND -> seekBy(player, -SEEK_STEP_MS)
            HeadsetAction.SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
            HeadsetAction.FAVORITE -> serviceScope.launch { toggleFavorite(player) }
            HeadsetAction.NONE -> Unit
        }
    }

    private suspend fun toggleFavorite(player: Player): Boolean {
        BroadcastId.stationId(player.currentMediaItem?.mediaId)?.let { id ->
            broadcastRepository.toggleFavorite(broadcastRepository.station(id) ?: return false)
            return true
        }
        val trackId = player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId) ?: return false
        val track = libraryRepository.getTrackById(trackId) ?: return false
        libraryRepository.toggleFavorite(track.id, track.isFavorite)
        return true
    }

    private suspend fun toggleVis(player: Player): Boolean {
        val trackId = player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId) ?: return false
        visRepository.set(trackId, isVis = trackId !in visRepository.ids.first())
        return true
    }

    private fun seekBy(player: Player, offsetMs: Long) {
        if (player.currentMediaItem.isStation) return
        val end = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + offsetMs).coerceIn(0L, end))
    }

    private suspend fun countListening(player: Player) {
        var last = SystemClock.elapsedRealtime()
        var savedAt = last
        while (currentCoroutineContext().isActive) {
            delay(1_000L)
            val now = SystemClock.elapsedRealtime()
            (player as? ExoPlayer)?.let { broadcastSession.onListening(it, now - last, serviceScope) }
            val trackId = player.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
            val isPlay = playCounter.listen(now - last, player.duration)
            val isHeard = historyCounter.listen(now - last, player.duration)
            if (trackId != null) {
                // In the scope of the service: not lost if the player is paused at that very moment
                if (isPlay) {
                    serviceScope.launch {
                        libraryRepository.countPlay(trackId)
                        skipRepository.onHeard(trackId)
                    }
                }
                if (isHeard) serviceScope.launch { libraryRepository.recordPlay(trackId) }
                sleepHistory.onListening(trackId, now - last)
            }
            last = now
            // Android can end the app without notice
            if (now - savedAt >= SAVE_PLACE_MS) {
                savePlace(player)
                playerWidgets.showProgress(player.currentPosition, player.duration)
                savedAt = now
            }
        }
    }

    /** The sleep timer also stops exactly at the end of its last song, not once the next one sounds. */
    @OptIn(UnstableApi::class)
    private fun updatePauseAtTrackEnd(player: ExoPlayer) {
        player.pauseAtEndOfMediaItems =
            (!latestAudioSettings.gaplessEnabled && !mixMode.isOn.value) ||
                sleepTimerManager.state.value.stopsAfterThisTrack
    }

    /** Choosing any other one from the queue says nothing about the song that was playing. */
    private fun isNextSong(player: Player, from: Int, to: Int): Boolean {
        val timeline = player.currentTimeline
        if (from == to || from !in 0 until timeline.windowCount) return false
        // The button goes on also while a single song is repeated
        val repeatMode = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
        return timeline.getNextWindowIndex(from, repeatMode, player.shuffleModeEnabled) == to
    }

    /** Repeating the queue deals it again, instead of playing the same shuffled order in a loop. */
    private fun isLastBeforeRepeating(player: Player): Boolean =
        player.repeatMode == Player.REPEAT_MODE_ALL &&
            player.mediaItemCount > 1 &&
            player.currentTimeline.getLastWindowIndex(true) == player.currentMediaItemIndex

    @OptIn(UnstableApi::class)
    private fun refreshShuffleOrder(player: ExoPlayer) {
        if (player.currentMediaItem.isBroadcast) return
        shuffleJob?.cancel()
        shuffleJob = serviceScope.launch {
            fun queue() = (0 until player.mediaItemCount).map { index ->
                AutoMediaTree.extractTrackId(player.getMediaItemAt(index).mediaId) ?: -1L
            }
            while (player.shuffleModeEnabled && player.mediaItemCount > 0) {
                val ids = queue()
                val current = player.currentMediaItemIndex
                val order = queueShuffler.order(ids, current)
                // The queue can change in the meantime, and then that order is of no use
                if (current != player.currentMediaItemIndex || ids != queue()) continue
                if (player.shuffleModeEnabled) player.setShuffleOrder(QueueShuffleOrder(order))
                return@launch
            }
        }
    }

    /** For the button of the notification: no sound, no queue and no notification. */
    private fun closePlayer() {
        val player = player ?: return
        trackGapJob?.cancel()
        resumeJob?.cancel()
        resumeStartedService = false
        savePlace(player)
        player.pause()
        player.clearMediaItems()
        player.stop()
        updateNotification()
        // It goes on only while the app is open
        stopSelf()
    }

    /** The night goes on without the app: neither its notification nor its screen stay. */
    private val onSleepEnded: (Boolean) -> Unit = { isComplete ->
        // Afterwards, because the player may be in the middle of telling that a song ended
        if (isComplete) serviceScope.launch(Dispatchers.Main) {
            // The screen goes first: Now Playing comes back when the one of the night leaves, and without a song it asks for the last ones
            getSystemService(ActivityManager::class.java).appTasks.forEach { it.finishAndRemoveTask() }
            delay(CLOSING_MS)
            // Unless something else plays by now
            if (player?.playWhenReady != true) closePlayer()
        }
    }

    private fun updateNotification() {
        mediaLibrarySession?.let { onUpdateNotification(it, false) }
    }

    /**
     * It stays while there is a song, also paused. That needs the foreground: otherwise it can be swiped away, and Android
     * ends the service after a while. Media3 shows nothing for a queue that is not prepared, so that one is [QueueNotification].
     */
    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val hasSongs = session.player.mediaItemCount > 0
        if (hasSongs && session.player.playbackState == Player.STATE_IDLE) return queueNotification.show(session)
        super.onUpdateNotification(session, startInForegroundRequired || hasSongs)
        if (!hasSongs) queueNotification.hide()
    }

    /** Closing the app from the recent ones stops the service by default when nothing sounds. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if ((player?.mediaItemCount ?: 0) == 0) super.onTaskRemoved(rootIntent)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onDestroy() {
        player?.let(::savePlace)
        headsetMonitor?.stop()
        songMixer?.release()
        sleepTimerManager.removeEndListener(onSleepEnded)
        sleepTimerManager.cancel()
        equalizerController.release()
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        player?.release()
        player = null
        serviceScope.cancel()
        playerWidgets.onAsked = null
        playerWidgets.showStoppedNow()
        super.onDestroy()
    }

    companion object {
        private const val SAVE_PLACE_MS = 5_000L
        private const val COVER_SIZE = 384
        private const val WIDGET_SETTLE_MS = 80L

        /** What the widgets show. */
        private val WIDGET_EVENTS = intArrayOf(
            Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_POSITION_DISCONTINUITY,
            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_TIMELINE_CHANGED
        )

        /** What Android takes to close the screen of the app. */
        private const val CLOSING_MS = 1_000L

        private const val TRACK_GAP_MS = 700L
        private const val CONNECT_SETTLE_MS = 1_000L
        private const val SEEK_STEP_MS = 10_000L
        private const val EPISODE_REWIND_MS = 15_000L
        private const val EPISODE_FORWARD_MS = 30_000L
        private const val ACTION_FAVORITE = "com.jehutyx.apps.xpidermetal.TOGGLE_FAVORITE"
        private const val ACTION_CLOSE = "com.jehutyx.apps.xpidermetal.CLOSE_PLAYER"
        private const val ACTION_RESUME = "com.jehutyx.apps.xpidermetal.RESUME_ON_CONNECT"

        /** Goes on with the last queue, for a service that is started from the background. */
        internal fun resumeIntent(context: Context): Intent =
            Intent(context, XpiderPlaybackService::class.java).setAction(ACTION_RESUME)
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        @OptIn(UnstableApi::class)
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            if (session.isAutoCompanionController(controller)) {
                CarCovers.allowReading(this@XpiderPlaybackService, controller.packageName)
            }
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(PlayerButtons.VIS)
                .add(PlayerButtons.FAVORITE)
                .add(PlayerButtons.CLOSE)
                .add(PlayerButtons.SHUFFLE)
                .add(PlayerButtons.REWIND)
                .add(PlayerButtons.FORWARD)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailableSessionCommands(commands).build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> = serviceScope.future {
            val isDone = when (customCommand) {
                PlayerButtons.VIS -> toggleVis(session.player)
                PlayerButtons.FAVORITE -> toggleFavorite(session.player)
                PlayerButtons.REWIND -> {
                    seekBy(session.player, -EPISODE_REWIND_MS)
                    true
                }
                PlayerButtons.FORWARD -> {
                    seekBy(session.player, EPISODE_FORWARD_MS)
                    true
                }
                PlayerButtons.CLOSE -> {
                    closePlayer()
                    true
                }
                PlayerButtons.SHUFFLE -> {
                    session.player.shuffleModeEnabled = !session.player.shuffleModeEnabled
                    true
                }
                else -> false
            }
            SessionResult(if (isDone) SessionResult.RESULT_SUCCESS else SessionResult.RESULT_ERROR_BAD_VALUE)
        }

        @OptIn(UnstableApi::class)
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            // With a component they are the buttons of the notification
            if (intent.component != null) return false
            val event = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
            val isPlayPause = event.keyCode == KeyEvent.KEYCODE_HEADSETHOOK || event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            val wouldPlay = (isPlayPause || event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) && !session.player.playWhenReady
            val sinceConnected = headsetConnectedAt?.let { SystemClock.elapsedRealtime() - it }
            if (wouldPlay && headsetSettings.isUnwantedPlay(sinceConnected)) return true
            if (!isPlayPause) return false
            if (event.repeatCount == 0) headsetButton.press()
            return true
        }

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
                autoMediaTree.resolveMediaItems(listOf(MediaItem.Builder().setMediaId(mediaId).build())).firstOrNull { it.isBroadcast }
                    ?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = serviceScope.future {
            autoMediaTree.resolveMediaItems(mediaItems).toMutableList()
        }

        @OptIn(UnstableApi::class)
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future {
            mixMode.onNewQueue()
            mediaItems.singleOrNull()?.takeIf { it.isBroadcast }?.let { item ->
                // The music goes on from here when the user comes back to it
                savePlace(mediaSession.player)
                val place = if (startPositionMs != C.TIME_UNSET) startPositionMs
                else BroadcastId.episodeId(item.mediaId)?.let { broadcastRepository.placeOf(it) }?.takeIf { it > 0L } ?: C.TIME_UNSET
                return@future MediaSession.MediaItemsWithStartPosition(autoMediaTree.resolveMediaItems(listOf(item)), 0, place)
            }
            val queue = mediaItems.singleOrNull()?.let { autoMediaTree.queueFor(it) }
            if (queue != null) {
                MediaSession.MediaItemsWithStartPosition(queue.items, queue.startIndex, startPositionMs)
            } else {
                MediaSession.MediaItemsWithStartPosition(
                    autoMediaTree.resolveMediaItems(mediaItems), startIndex, startPositionMs
                )
            }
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
