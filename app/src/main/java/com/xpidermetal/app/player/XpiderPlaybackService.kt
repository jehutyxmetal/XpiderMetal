package com.xpidermetal.app.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.xpidermetal.app.MainActivity
import com.xpidermetal.app.core.model.AudioSettings
import com.xpidermetal.app.core.model.ReplayGainMode
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class XpiderPlaybackService : MediaLibraryService() {

    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var settingsRepository: AppSettingsRepository
    @Inject lateinit var autoMediaTree: AutoMediaTree
    @Inject lateinit var equalizerController: EqualizerController
    @Inject lateinit var sleepTimerManager: SleepTimerManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val replayGainProcessor = ReplayGainAudioProcessor()

    private var player: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var latestAudioSettings: AudioSettings = AudioSettings()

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

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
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

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    if (sleepTimerManager.onTrackTransition()) {
                        return
                    }
                }
                val trackId = mediaItem?.mediaId?.let(AutoMediaTree::extractTrackId) ?: return
                serviceScope.launch {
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

        mediaLibrarySession = MediaLibrarySession.Builder(this, exoPlayer, LibraryCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        serviceScope.launch {
            settingsRepository.audioSettings.collectLatest { settings ->
                latestAudioSettings = settings
                equalizerController.applySettings(settings)
                exoPlayer.pauseAtEndOfMediaItems = !settings.gaplessEnabled
                val activeTrackId = exoPlayer.currentMediaItem?.mediaId?.let(AutoMediaTree::extractTrackId)
                if (activeTrackId != null) {
                    applyReplayGainForTrack(activeTrackId)
                } else {
                    replayGainProcessor.setGainDb(0f)
                }
            }
        }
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
