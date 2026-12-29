package com.jehutyx.apps.xpidermetal.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.jehutyx.apps.xpidermetal.R
import androidx.media3.session.R as Media3R

/**
 * The notification of a queue that is waiting and not prepared yet, such as the one of the last time. It takes the place
 * of the one of Media3, and the other way around once it plays.
 */
@OptIn(UnstableApi::class)
internal class QueueNotification(
    private val service: Service,
    private val isFavorite: () -> Boolean,
    private val favoriteIntent: () -> Intent,
    private val closeIntent: () -> Intent
) {
    private var cover: ListenableFuture<Bitmap>? = null

    fun show(session: MediaSession) {
        val metadata = session.player.mediaMetadata
        val loading = session.bitmapLoader.loadBitmapFromMetadata(metadata)
        cover = loading
        post(session, loading)
        if (loading == null || loading.isDone) return
        loading.addListener({
            // Something else may be shown by now
            val player = session.player
            if (cover === loading && player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) post(session, loading)
        }, ContextCompat.getMainExecutor(service))
    }

    fun hide() {
        cover = null
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        service.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    private fun post(session: MediaSession, cover: ListenableFuture<Bitmap>?) {
        val notification = build(session, cover?.takeIf { it.isDone }?.let { runCatching { Futures.getDone(it) }.getOrNull() })
        try {
            // Started too, so that it goes on when the app is closed
            ContextCompat.startForegroundService(service, Intent(service, service.javaClass))
            ServiceCompat.startForeground(service, ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } catch (_: IllegalStateException) {
            // Android doesn't allow it from the background, for example when only the car is looking
            service.getSystemService(NotificationManager::class.java).notify(ID, notification)
        }
    }

    private fun build(session: MediaSession, cover: Bitmap?): Notification {
        val metadata = session.player.mediaMetadata
        return NotificationCompat.Builder(service, createChannel(service))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(metadata.title)
            .setContentText(metadata.artist)
            .setLargeIcon(cover)
            .setContentIntent(session.sessionActivity)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
            // Since Android 13 the buttons come from the session instead
            .addAction(Media3R.drawable.media3_icon_previous, service.getString(R.string.previous), press(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
            .addAction(Media3R.drawable.media3_icon_play, service.getString(R.string.play), press(KeyEvent.KEYCODE_MEDIA_PLAY))
            .addAction(Media3R.drawable.media3_icon_next, service.getString(R.string.next), press(KeyEvent.KEYCODE_MEDIA_NEXT))
            .addAction(
                if (isFavorite()) R.drawable.ic_dots_favorite else R.drawable.ic_dots_favorite_border,
                service.getString(if (isFavorite()) R.string.favorite_remove else R.string.favorite), start(favoriteIntent())
            )
            .addAction(R.drawable.ic_dots_close, service.getString(R.string.close_player), start(closeIntent()))
            .setStyle(MediaStyleNotificationHelper.MediaStyle(session).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun start(intent: Intent): PendingIntent =
        PendingIntent.getService(service, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** With the service as its component, the session knows that it doesn't come from a headset. */
    private fun press(keyCode: Int): PendingIntent = PendingIntent.getForegroundService(
        service,
        keyCode,
        Intent(Intent.ACTION_MEDIA_BUTTON).setClass(service, service.javaClass)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        /** The same as Media3, so that one replaces the other. */
        private const val ID = DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID

        /** The one of Media3, which may not have made it yet. Returns its id. */
        fun createChannel(context: Context): String {
            val channel = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    channel, context.getString(DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            return channel
        }
    }
}
