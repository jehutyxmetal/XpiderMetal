package com.jehutyx.apps.xpidermetal.data.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Tells that there is a new version of the app. Touching it opens About, where it is installed. */
@Singleton
class UpdateNotification @Inject constructor(@ApplicationContext private val context: Context, private val strings: AppStrings) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    private val _needsScreen = MutableStateFlow(false)
    val needsScreen: StateFlow<Boolean> = _needsScreen.asStateFlow()

    fun askForScreen() {
        _needsScreen.value = true
    }

    fun onScreenOpened() {
        _needsScreen.value = false
    }

    /** Returns false if the user can't see it. */
    fun tellNew(release: AppRelease): Boolean =
        show(strings.get(R.string.update_available, release.version), strings.get(R.string.update_notice_new))

    fun tellReady(release: AppRelease): Boolean =
        show(strings.get(R.string.update_ready, release.version), strings.get(R.string.update_notice_ready))

    fun forget() = manager.cancel(ID)

    private fun show(title: String, text: String): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, strings.get(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, REQUEST,
            Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        manager.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
        return true
    }

    companion object {
        /** Opens the app in About. */
        const val ACTION_SHOW = "com.jehutyx.apps.xpidermetal.SHOW_UPDATE"
        private const val CHANNEL = "updates"
        private const val ID = 54
        private const val REQUEST = 13
    }
}
