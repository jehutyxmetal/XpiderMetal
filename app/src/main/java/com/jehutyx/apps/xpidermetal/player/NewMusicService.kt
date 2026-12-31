package com.jehutyx.apps.xpidermetal.player

import android.app.NotificationManager
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.newmusic.NewMusicPlayer
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Keeps [NewMusicPlayer] sounding out of its screen, with a notification of its own to stop it from. */
@AndroidEntryPoint
class NewMusicService : MediaSessionService() {
    @Inject lateinit var player: NewMusicPlayer

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // Not the one of the player of the app, which may be there too
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(NOTIFICATION_ID).setChannelId(CHANNEL).setChannelName(R.string.new_music_title).build()
                .apply { setSmallIcon(R.drawable.ic_notification) }
        )
        player.onStopped = ::finish
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val session = player.session
        if (session == null) stopSelf(startId) else if (!isSessionAdded(session)) addSession(session)
        // Without the app there is nothing to go on with
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = player.session

    private fun finish(session: MediaSession) {
        if (isSessionAdded(session)) removeSession(session)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        stopSelf()
    }

    /** Closing the app ends it only if it is paused. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (player.state.value?.isPlaying != true) player.stop()
    }

    override fun onDestroy() {
        player.onStopped = null
        super.onDestroy()
    }

    private companion object {
        const val NOTIFICATION_ID = 54
        const val CHANNEL = "new_music"
    }
}
