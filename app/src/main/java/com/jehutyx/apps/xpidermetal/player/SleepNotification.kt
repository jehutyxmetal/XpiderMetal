package com.jehutyx.apps.xpidermetal.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.core.app.NotificationCompat
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** What the notification of the sleep timer tells. Android counts the time by itself, so it only changes with the rest. */
internal data class SleepNotice(
    /** When the music stops, or null if it counts songs. */
    val endsAtMs: Long?,
    val state: SleepTimerState
) {
    /** Whether [other] would look the same. */
    fun isLike(other: SleepNotice?): Boolean = other != null &&
        state.copy(remainingMs = 0L) == other.state.copy(remainingMs = 0L) &&
        (endsAtMs == null) == (other.endsAtMs == null) &&
        abs((endsAtMs ?: 0L) - (other.endsAtMs ?: 0L)) < SAME_END_MS

    companion object {
        private const val SAME_END_MS = 2_000L

        /** Null if the timer is off. */
        fun of(state: SleepTimerState, nowMs: Long): SleepNotice? =
            if (!state.isActive) null else SleepNotice(state.remainingMs.takeIf { it > 0L }?.let { nowMs + it }, state)
    }
}

/** Shows the sleep timer for as long as it runs. */
@Singleton
class SleepNotification @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timer: SleepTimerManager,
    private val strings: AppStrings
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    private val _needsScreen = MutableStateFlow(false)

    /** Whether the user touched it to see the screen of the timer. */
    val needsScreen: StateFlow<Boolean> = _needsScreen.asStateFlow()

    fun askForScreen() {
        _needsScreen.value = true
    }

    fun onScreenOpened() {
        _needsScreen.value = false
    }

    /** Goes on for as long as the app is alive. */
    suspend fun watch() {
        var shown: SleepNotice? = null
        // One of an app that Android ended tells nothing any more
        manager.cancel(ID)
        timer.state.collect { state ->
            val notice = SleepNotice.of(state, System.currentTimeMillis())
            when {
                notice == null -> if (shown != null) manager.cancel(ID)
                notice.isLike(shown) -> return@collect
                else -> manager.notify(ID, build(notice))
            }
            shown = notice
        }
    }

    /** Since Android 14 it can be swiped away. It comes back, because the music is still going to stop. */
    internal fun showAgain() {
        SleepNotice.of(timer.state.value, System.currentTimeMillis())?.let { manager.notify(ID, build(it)) }
    }

    private fun build(notice: SleepNotice): Notification {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.sleep_timer), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        // The importance of a channel can't be raised: with the old one it was hidden among the silent ones
        manager.deleteNotificationChannel(OLD_CHANNEL)
        val state = notice.state
        val end = notice.endsAtMs
        val left = when {
            end != null -> strings.get(R.string.sleep_notice_ends_at, DateUtils.formatDateTime(context, end, DateUtils.FORMAT_SHOW_TIME))
            state.stopsAfterThisTrack -> strings.get(R.string.sleep_after_this_song)
            else -> strings.plural(R.plurals.sleep_notice_songs, state.remainingTracks)
        }
        val mode = if (state.totalMs > 0L) {
            strings.get(
                if (state.finishesSong) R.string.sleep_notice_time_finish else R.string.sleep_notice_time_cut,
                DurationFormatter.formatMs(state.totalMs)
            )
        } else {
            strings.get(R.string.sleep_notice_by_songs, strings.plural(R.plurals.songs, state.totalTracks))
        }
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(strings.get(R.string.sleep_notice_title))
            .setContentText(left)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$left\n$mode"))
            .setSubText(strings.get(if (state.totalMs > 0L) R.string.sleep_by_time else R.string.sleep_by_songs))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(end != null)
            .apply {
                if (end != null) {
                    setWhen(end)
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    // In case that Android ends the app before
                    setTimeoutAfter(end - System.currentTimeMillis() + ORPHAN_MS)
                }
            }
            .setContentIntent(
                PendingIntent.getActivity(
                    context, REQUEST,
                    Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .setDeleteIntent(send(ACTION_REMOVED))
            .addAction(0, strings.get(R.string.sleep_notice_stop), send(ACTION_STOP))
            .addAction(0, strings.get(R.string.sleep_reset), send(ACTION_RESTART))
            .build()
            .apply { flags = flags or Notification.FLAG_NO_CLEAR }
    }

    private fun send(action: String): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST, Intent(context, SleepNotificationReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        /** Opens the app with the screen of the timer. */
        const val ACTION_SHOW = "com.jehutyx.apps.xpidermetal.SHOW_SLEEP"
        internal const val ACTION_STOP = "com.jehutyx.apps.xpidermetal.STOP_SLEEP"
        internal const val ACTION_RESTART = "com.jehutyx.apps.xpidermetal.RESTART_SLEEP"
        internal const val ACTION_REMOVED = "com.jehutyx.apps.xpidermetal.SLEEP_NOTICE_REMOVED"
        private const val CHANNEL = "sleep_mode"
        private const val OLD_CHANNEL = "sleep"
        private const val ID = 53
        private const val REQUEST = 12
        private const val ORPHAN_MS = 5_000L
    }
}

/** The buttons of [SleepNotification]. */
@AndroidEntryPoint
class SleepNotificationReceiver : BroadcastReceiver() {
    @Inject lateinit var timer: SleepTimerManager
    @Inject lateinit var notification: SleepNotification

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            SleepNotification.ACTION_STOP -> timer.cancel()
            SleepNotification.ACTION_RESTART -> timer.restart()
            SleepNotification.ACTION_REMOVED -> notification.showAgain()
        }
    }
}
