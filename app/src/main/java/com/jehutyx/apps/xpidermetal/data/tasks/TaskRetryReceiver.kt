package com.jehutyx.apps.xpidermetal.data.tasks

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The button of the notification of a task that failed. */
@AndroidEntryPoint
class TaskRetryReceiver : BroadcastReceiver() {
    @Inject lateinit var tasks: BackgroundTasks
    @Inject lateinit var strings: AppStrings

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart ?: return
        try {
            if (!tasks.retry(id)) Toast.makeText(context, strings.get(R.string.task_retry_gone), Toast.LENGTH_LONG).show()
        } catch (e: IllegalStateException) {
            Log.w("TaskRetry", "Android did not let it start", e)
        }
    }
}
