package com.xpidermetal.app.data.merge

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
import com.xpidermetal.app.MainActivity
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Only keeps the app alive while [SongMergeManager] works, and tells how it goes. */
@AndroidEntryPoint
class SongMergeService : LifecycleService() {
    @Inject lateinit var manager: SongMergeManager
    @Inject lateinit var strings: AppStrings

    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) manager.close()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.merge_title), NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, RUNNING_ID, running(manager.state.value as? SongMergeState.Running), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            manager.state.collect { state ->
                if (state is SongMergeState.Running) notifications.notify(RUNNING_ID, running(state)) else finish(state)
            }
        }
        return START_NOT_STICKY
    }

    private fun finish(state: SongMergeState?) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        when (state) {
            is SongMergeState.Done -> notifications.notify(DONE_ID, done(strings.get(R.string.merge_done), state.path))
            is SongMergeState.Failed -> notifications.notify(DONE_ID, done(strings.get(R.string.merge_failed), state.message))
            else -> Unit
        }
        stopSelf()
    }

    private fun running(state: SongMergeState.Running?): Notification = base(strings.get(R.string.merge_running))
        .setContentText(state?.title)
        .setProgress(100, ((state?.progress ?: 0f) * 100).toInt(), state == null)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(
            0, strings.get(R.string.lyrics_upload_stop),
            PendingIntent.getService(
                this, 4, Intent(this, SongMergeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private fun done(title: String, text: String): Notification = base(title).setContentText(text).setAutoCancel(true).build()

    private fun base(title: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 5, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE
            )
        )

    private companion object {
        const val ACTION_STOP = "com.xpidermetal.app.STOP_MERGE"
        const val CHANNEL = "merge"
        const val RUNNING_ID = 45
        const val DONE_ID = 46
    }
}
