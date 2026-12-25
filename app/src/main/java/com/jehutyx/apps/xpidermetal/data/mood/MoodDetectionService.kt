package com.jehutyx.apps.xpidermetal.data.mood

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.ui.mood.label
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Only keeps the app alive while [MoodDetector] works, and tells how it goes. */
@AndroidEntryPoint
class MoodDetectionService : LifecycleService() {
    @Inject lateinit var detector: MoodDetector
    @Inject lateinit var strings: AppStrings

    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) detector.clear()
        notifications.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL, strings.get(R.string.mood_title), NotificationManager.IMPORTANCE_LOW),
                // This one makes itself noticed: the user is waiting for it
                NotificationChannel(READY_CHANNEL, strings.get(R.string.mood_ready_channel), NotificationManager.IMPORTANCE_HIGH)
            )
        )
        ServiceCompat.startForeground(this, RUNNING_ID, running(detector.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            detector.state.collect { if (it.isWorking) notifications.notify(RUNNING_ID, running(it)) else finish(it) }
        }
        return START_NOT_STICKY
    }

    private fun finish(state: MoodDetection) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // With the app in front, it goes to the screen by itself
        if (detector.needsScreen.value && !isAppInFront()) notifications.notify(DONE_ID, done(state))
        stopSelf()
    }

    private fun isAppInFront(): Boolean {
        val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        return process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        detector.clear()
        stopSelf()
    }

    private fun running(state: MoodDetection): Notification = base(CHANNEL, strings.get(R.string.mood_working))
        .setContentText(if (state.total > 0) strings.get(R.string.mood_songs_done, state.done, state.total) else null)
        .setProgress(state.total, state.done, state.total == 0)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(
            0, strings.get(R.string.lyrics_upload_stop),
            PendingIntent.getService(
                this, 6, Intent(this, MoodDetectionService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private fun done(state: MoodDetection): Notification {
        val playlist = state.playlist
        val title = if (playlist == null) strings.get(R.string.mood_failed) else {
            strings.get(R.string.mood_ready, strings.get(playlist.detected.mood.label))
        }
        return base(READY_CHANNEL, title)
            .setContentText(state.error ?: strings.get(R.string.mood_ready_open))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            // Seen for a moment if it went well. An error stays
            .apply { if (playlist != null) setTimeoutAfter(READY_MS) }
            .build()
    }

    /** Opening the app is enough: with an answer that was not seen, it goes to the screen. */
    private fun base(channel: String, title: String) = NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 7, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE
            )
        )

    companion object {
        private const val ACTION_STOP = "com.jehutyx.apps.xpidermetal.STOP_MOOD"
        private const val CHANNEL = "mood"
        private const val READY_CHANNEL = "mood_ready"
        private const val RUNNING_ID = 47
        private const val READY_MS = 10_000L
        internal const val DONE_ID = 48
    }
}
