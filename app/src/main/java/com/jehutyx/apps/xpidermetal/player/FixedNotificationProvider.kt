package com.jehutyx.apps.xpidermetal.player

import android.app.Notification
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList

/** The notification of [provider], but one that can't be swiped away: it has a button to close the player. */
@OptIn(UnstableApi::class)
internal class FixedNotificationProvider(private val provider: MediaNotification.Provider) : MediaNotification.Provider {
    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback
    ): MediaNotification = provider.createNotification(mediaSession, customLayout, actionFactory) {
        // Once the cover is loaded
        onNotificationChangedCallback.onNotificationChanged(it.fixed())
    }.fixed()

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
        provider.handleCustomCommand(session, action, extras)

    private fun MediaNotification.fixed() = apply { notification.flags = notification.flags or Notification.FLAG_ONGOING_EVENT }
}
