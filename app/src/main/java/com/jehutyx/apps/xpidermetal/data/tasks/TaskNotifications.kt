package com.jehutyx.apps.xpidermetal.data.tasks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Tells the user which tasks failed. Of those that went well nothing stays: they are in the list of the app. */
class TaskNotifications @Inject constructor(@ApplicationContext private val context: Context, private val strings: AppStrings) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    val areAllowed: Boolean get() = manager.areNotificationsEnabled()

    fun tellFailure(task: BackgroundTask) {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.tasks_done_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        // Of older versions
        manager.deleteNotificationChannel(QUIET_CHANNEL)
        val text = listOf(task.title, task.detail).filter { it.isNotBlank() }.joinToString("\n")
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(strings.get(R.string.task_failed, strings.get(task.kind.label)))
            .setContentText(text.replace("\n", " · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openTasks(context))
            .setAutoCancel(true)
            .apply { if (task.isRetriedFromNotification) addAction(0, strings.get(R.string.retry), retry(task)) }
            .build()
        manager.notify(task.id, DONE_ID, notification)
    }

    /** It is being tried again. */
    fun forget(taskId: String) = manager.cancel(taskId, DONE_ID)

    private fun retry(task: BackgroundTask): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        // The data makes it another intent for each task
        Intent(context, TaskRetryReceiver::class.java).setData(Uri.fromParts("task", task.id, null)),
        PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        /** Opens the app with the list of tasks. */
        const val ACTION_SHOW = "com.jehutyx.apps.xpidermetal.SHOW_TASKS"
        private const val CHANNEL = "tasks_done"
        private const val QUIET_CHANNEL = "tasks_quiet"
        private const val DONE_ID = 52

        fun openTasks(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 11,
            Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
