package com.jehutyx.apps.xpidermetal.data.youtube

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
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Only keeps the app alive while [YouTubeDownloadManager] works, and tells how it goes. */
@AndroidEntryPoint
class YouTubeDownloadService : LifecycleService() {
    @Inject lateinit var manager: YouTubeDownloadManager
    @Inject lateinit var strings: AppStrings

    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) manager.cancelAll()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.youtube_downloads), NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, RUNNING_ID, running(manager.downloads.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            manager.downloads.takeWhile { all -> all.any { it.isPending } }.collect { notifications.notify(RUNNING_ID, running(it)) }
            finish(startId)
        }
        return START_NOT_STICKY
    }

    private fun finish(startId: Int) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Not if another download was asked for meanwhile
        stopSelf(startId)
    }

    /** The system allows a few hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        manager.cancelAll()
        stopSelf()
    }

    private fun running(downloads: List<YouTubeDownload>): Notification {
        val current = downloads.find { it.outcome == YouTubeOutcome.DOWNLOADING }
        return base(strings.get(R.string.youtube_downloading))
            .setContentText(current?.video?.title)
            .setProgress(100, ((current?.progress ?: 0f) * 100).toInt(), current == null || current.progress == 0f)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0, strings.get(R.string.lyrics_upload_stop),
                PendingIntent.getService(
                    this, 8, Intent(this, YouTubeDownloadService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
    }

    private fun base(title: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 9, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE
            )
        )

    private companion object {
        const val ACTION_STOP = "com.jehutyx.apps.xpidermetal.STOP_YOUTUBE"
        const val CHANNEL = "youtube"
        const val RUNNING_ID = 49
    }
}
