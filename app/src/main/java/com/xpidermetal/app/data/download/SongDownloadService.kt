package com.xpidermetal.app.data.download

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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Only keeps the app alive while [SongDownloadManager] works, and tells how it goes. */
@AndroidEntryPoint
class SongDownloadService : LifecycleService() {
    @Inject lateinit var manager: SongDownloadManager
    @Inject lateinit var strings: AppStrings

    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) manager.close()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.download_title), NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, RUNNING_ID, running(manager.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            // Whole percents: the system ignores notifications that change too often
            manager.state.map { state -> state?.let { Triple(it.step, (it.progress * 100).toInt(), it.downloaded) } }
                .distinctUntilChanged()
                .collect {
                    val state = manager.state.value
                    if (state?.step == SongDownloadStep.RUNNING) {
                        notifications.notify(RUNNING_ID, running(state))
                    } else {
                        finish(state)
                    }
                }
        }
        return START_NOT_STICKY
    }

    private fun finish(state: SongDownloadState?) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (state != null && state.isHidden) notifications.notify(DONE_ID, done(state))
        stopSelf()
    }

    /** The system allows a few hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        manager.close()
        stopSelf()
    }

    private fun running(state: SongDownloadState?): Notification = base(strings.get(R.string.download_title))
        .setContentText(state?.rows?.find { it.outcome == SongDownloadOutcome.DOWNLOADING }?.track?.title)
        .setProgress(100, ((state?.progress ?: 0f) * 100).toInt(), state == null)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(
            0, strings.get(R.string.lyrics_upload_stop),
            PendingIntent.getService(
                this, 2, Intent(this, SongDownloadService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private fun done(state: SongDownloadState): Notification = base(
        strings.get(R.string.download_finished, state.downloaded, state.rows.size)
    ).setContentText(state.error).setAutoCancel(true).build()

    private fun base(title: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(title)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 3,
                Intent(this, MainActivity::class.java).setAction(ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )

    companion object {
        /** Opens the app with the progress in front. */
        const val ACTION_SHOW = "com.xpidermetal.app.SHOW_DOWNLOAD"
        private const val ACTION_STOP = "com.xpidermetal.app.STOP_DOWNLOAD"
        private const val CHANNEL = "downloads"
        private const val RUNNING_ID = 43
        private const val DONE_ID = 44
    }
}
