package com.jehutyx.apps.xpidermetal.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.jehutyx.apps.xpidermetal.player.XpiderPlaybackService

/** What the buttons of the widgets ask the player for. It also works when the app is not running. */
enum class WidgetCommand {
    PLAY_PAUSE, NEXT, PREVIOUS, SHUFFLE, FAVORITE, VIS,

    /** Turns the sleep timer on, with music. */
    SLEEP,

    /** Something else to play. */
    SURPRISE, PLAY_VIS;

    fun intent(context: Context): PendingIntent = PendingIntent.getForegroundService(
        context, 0, direct(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun direct(context: Context) = Intent(context, XpiderPlaybackService::class.java).setAction(PREFIX + name)

    companion object {
        private const val PREFIX = "com.jehutyx.apps.xpidermetal.WIDGET_"

        /** Null if it is not from a widget. */
        fun of(intent: Intent?): WidgetCommand? {
            val name = intent?.action?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
            return entries.find { it.name == name }
        }
    }
}
