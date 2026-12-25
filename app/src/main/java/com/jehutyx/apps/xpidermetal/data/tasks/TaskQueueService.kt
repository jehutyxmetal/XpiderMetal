package com.jehutyx.apps.xpidermetal.data.tasks

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Only keeps the app alive while [TaskQueue] works, and tells how it goes. */
@AndroidEntryPoint
class TaskQueueService : LifecycleService() {
    @Inject lateinit var queue: TaskQueue
    @Inject lateinit var strings: AppStrings

    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XpiderMetal:tasks").apply { setReferenceCounted(false) }
    }
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) queue.cancelAll()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.tasks_channel), NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(this, RUNNING_ID, running(active()), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        // Never held forever if something goes wrong
        wakeLock.acquire(WAKE_LOCK_MS)
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            queue.tasks.takeWhile { all -> all.any { it.isActive } }.conflate().collect {
                notifications.notify(RUNNING_ID, running(active()))
                // The system ignores notifications that change too often
                delay(NOTIFICATION_STEP_MS)
            }
            ServiceCompat.stopForeground(this@TaskQueueService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            // Not if another task was asked for meanwhile
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    /** The system allows a few hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        queue.cancelAll()
        stopSelf()
    }

    private fun active() = queue.tasks.value.filter { it.isActive }

    private fun running(tasks: List<BackgroundTask>): Notification {
        val current = tasks.find { it.status == TaskStatus.RUNNING } ?: tasks.firstOrNull()
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(strings.get(current?.kind?.label ?: R.string.tasks_title))
            .setContentText(listOfNotNull(current?.title, current?.detail).filter { it.isNotBlank() }.joinToString(" · "))
            .setSubText(if (tasks.size > 1) strings.plural(R.plurals.tasks_active, tasks.size) else null)
            .setProgress(100, ((current?.progress ?: 0f) * 100).toInt(), current?.progress == null)
            .setContentIntent(TaskNotifications.openTasks(this))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0, strings.get(R.string.lyrics_upload_stop),
                PendingIntent.getService(
                    this, 10, Intent(this, TaskQueueService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
    }

    private companion object {
        const val ACTION_STOP = "com.jehutyx.apps.xpidermetal.STOP_TASKS"
        const val CHANNEL = "tasks"
        const val RUNNING_ID = 51
        const val NOTIFICATION_STEP_MS = 500L
        const val WAKE_LOCK_MS = 2 * 60 * 60 * 1000L
    }
}
