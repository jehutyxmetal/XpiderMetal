package com.jehutyx.apps.xpidermetal.ui.tasks

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.tasks.BackgroundTask
import com.jehutyx.apps.xpidermetal.data.tasks.BackgroundTasks
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskNotifications
import com.jehutyx.apps.xpidermetal.data.tasks.TaskStatus
import com.jehutyx.apps.xpidermetal.ui.settings.GroupLabel
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class BackgroundTasksViewModel @Inject constructor(
    val tasks: BackgroundTasks,
    private val notifications: TaskNotifications
) : ViewModel() {
    val activeCount: StateFlow<Int> = tasks.activeCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _areNotificationsAllowed = MutableStateFlow(true)
    val areNotificationsAllowed: StateFlow<Boolean> = _areNotificationsAllowed.asStateFlow()

    /** The user may come back from the settings of Android. */
    fun checkNotifications() {
        _areNotificationsAllowed.value = notifications.areAllowed
    }
}

/** What is being done and what was done, whoever does it. */
@Composable
fun BackgroundTasksContent(viewModel: BackgroundTasksViewModel = hiltViewModel()) {
    val all by viewModel.tasks.tasks.collectAsStateWithLifecycle()
    val areNotificationsAllowed by viewModel.areNotificationsAllowed.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.checkNotifications()
        onPauseOrDispose {}
    }
    val (active, ended) = all.partition { it.isActive }

    if (!areNotificationsAllowed) NotificationsOff()
    if (all.isEmpty()) {
        Text(stringResource(R.string.tasks_none), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.tasks_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (active.isNotEmpty()) {
        GroupLabel(stringResource(R.string.tasks_group_active, active.size))
        Column { active.forEach { TaskRow(it, onRetry = {}) } }
    }
    if (ended.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GroupLabel(stringResource(R.string.tasks_group_ended), Modifier.weight(1f))
            TextButton(onClick = viewModel.tasks::clearEnded) { Text(stringResource(R.string.tasks_clear)) }
        }
        Column { ended.forEach { task -> TaskRow(task, onRetry = { viewModel.tasks.retry(task) }) } }
    }
}

/** What the option of the settings says below its name. */
@Composable
fun tasksSummary(tasks: List<BackgroundTask>): String {
    val running = tasks.count { it.status == TaskStatus.RUNNING }
    val waiting = tasks.count { it.status == TaskStatus.WAITING }
    return listOfNotNull(
        if (running > 0) stringResource(R.string.tasks_running, running) else null,
        if (waiting > 0) pluralStringResource(R.plurals.tasks_waiting, waiting, waiting) else null
    ).joinToString(" · ").ifEmpty { stringResource(R.string.tasks_none) }
}

@Composable
private fun NotificationsOff() {
    val context = LocalContext.current
    Text(stringResource(R.string.tasks_no_notifications), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = { openNotificationSettings(context) }) { Text(stringResource(R.string.tasks_allow_notifications)) }
}

private fun openNotificationSettings(context: Context) = context.startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
)

@Composable
private fun TaskRow(task: BackgroundTask, onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val hasFailed = task.status == TaskStatus.FAILED
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(task.open?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            .heightIn(min = 68.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(task.kind.icon, contentDescription = null, tint = if (hasFailed) colors.error else colors.onSurface)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(task.kind.label).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val detail = task.detail.ifBlank {
                stringResource(
                    when (task.status) {
                        TaskStatus.WAITING -> R.string.task_waiting
                        TaskStatus.RUNNING -> R.string.task_running
                        TaskStatus.DONE -> R.string.task_finished
                        TaskStatus.FAILED -> R.string.task_not_finished
                    }
                )
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (hasFailed) colors.error else colors.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (task.status == TaskStatus.RUNNING) {
                val bar = Modifier.fillMaxWidth().padding(top = 6.dp)
                task.progress?.let { LinearProgressIndicator(progress = { it }, modifier = bar) } ?: LinearProgressIndicator(bar)
            }
        }
        val cancel = task.cancel
        if (task.isActive && cancel != null) {
            IconButton(onClick = cancel) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.task_stop, task.title))
            }
        } else if (hasFailed && task.retry != null) {
            IconButton(onClick = onRetry) {
                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.task_retry, task.title))
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

private val TaskKind.icon: ImageVector
    get() = when (this) {
        TaskKind.LYRICS -> Icons.Outlined.Lyrics
        TaskKind.VIDEO -> Icons.Outlined.SmartDisplay
        TaskKind.AUDIO -> Icons.Outlined.AudioFile
        TaskKind.EPISODE -> Icons.Outlined.Podcasts
        TaskKind.SONG_DOWNLOAD -> Icons.Outlined.CloudDownload
        TaskKind.JELLYFIN_SYNC -> Icons.Outlined.Sync
        TaskKind.SONG_UPLOAD, TaskKind.LYRICS_UPLOAD -> Icons.Outlined.CloudUpload
        TaskKind.AI_SYNC -> Icons.Outlined.AutoAwesome
        TaskKind.AI_MODEL -> Icons.Outlined.Memory
        TaskKind.MOOD -> Icons.Outlined.Mood
        TaskKind.MERGE -> Icons.Outlined.MergeType
        TaskKind.ORGANIZE -> Icons.Outlined.DriveFileMove
        TaskKind.TAGS -> Icons.Outlined.Sell
        TaskKind.SCAN -> Icons.Outlined.LibraryMusic
        TaskKind.ANALYSIS -> Icons.Outlined.GraphicEq
    }
