package com.xpidermetal.app.data.tasks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.xpidermetal.app.MainActivity
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Tells the user how each task ended. */
class TaskNotifications @Inject constructor(@ApplicationContext private val context: Context, private val strings: AppStrings) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    val areAllowed: Boolean get() = manager.areNotificationsEnabled()

    fun tell(task: BackgroundTask) {
        val channel = if (task.isAutomatic) QUIET_CHANNEL else CHANNEL
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL, strings.get(R.string.tasks_done_channel), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(QUIET_CHANNEL, strings.get(R.string.tasks_quiet_channel), NotificationManager.IMPORTANCE_LOW)
            )
        )
        val title = if (task.status == TaskStatus.FAILED) R.string.task_failed else R.string.task_done
        val text = listOf(task.title, task.detail).filter { it.isNotBlank() }.joinToString("\n")
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(strings.get(title, strings.get(task.kind.label)))
            .setContentText(text.replace("\n", " · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openTasks(context))
            .setAutoCancel(true)
            .build()
        // Of what repeats by itself, only the last one
        manager.notify(if (task.isAutomatic) task.kind.name else task.id, DONE_ID, notification)
    }

    companion object {
        /** Opens the app with the list of tasks. */
        const val ACTION_SHOW = "com.xpidermetal.app.SHOW_TASKS"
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
