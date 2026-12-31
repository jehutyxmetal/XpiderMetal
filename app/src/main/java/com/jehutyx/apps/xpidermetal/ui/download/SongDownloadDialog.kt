package com.jehutyx.apps.xpidermetal.ui.download

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadManager
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadOutcome
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadRow
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadState
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadStep
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SongDownloadViewModel @Inject constructor(val manager: SongDownloadManager) : ViewModel()

@Composable
fun SongDownloadDialog(state: SongDownloadState, manager: SongDownloadManager) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    AlertDialog(
        onDismissRequest = { if (state.step == SongDownloadStep.RUNNING) manager.hide() else manager.close() },
        title = { Text(stringResource(R.string.download_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state.step) {
                    SongDownloadStep.CONFIRM -> Text(stringResource(R.string.download_metered, size(state.totalBytes)))
                    SongDownloadStep.RUNNING -> {
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        Text(
                            text = stringResource(R.string.upload_progress, size(state.receivedBytes), size(state.totalBytes)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SongDownloadStep.DONE -> {
                        Text(stringResource(R.string.download_finished, state.downloaded, state.rows.size))
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(state.rows, key = { it.itemId }) { DownloadRow(it) }
                }
            }
        },
        confirmButton = {
            when (state.step) {
                SongDownloadStep.CONFIRM -> Button(onClick = manager::confirm) { Text(stringResource(R.string.download_action)) }
                SongDownloadStep.RUNNING -> TextButton(onClick = manager::hide) { Text(stringResource(R.string.upload_hide)) }
                SongDownloadStep.DONE -> TextButton(onClick = manager::close) { Text(stringResource(R.string.close)) }
            }
        },
        dismissButton = {
            when (state.step) {
                SongDownloadStep.CONFIRM -> TextButton(onClick = manager::close) { Text(stringResource(R.string.cancel)) }
                SongDownloadStep.RUNNING -> TextButton(onClick = manager::close) { Text(stringResource(R.string.lyrics_upload_stop)) }
                SongDownloadStep.DONE -> if (state.hasFailed) {
                    TextButton(onClick = manager::retry) { Text(stringResource(R.string.download_retry)) }
                }
            }
        }
    )
}

@Composable
private fun DownloadRow(row: SongDownloadRow) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(row.track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = when (row.outcome) {
                SongDownloadOutcome.WAITING -> stringResource(R.string.upload_waiting)
                SongDownloadOutcome.DOWNLOADING -> stringResource(R.string.download_running)
                SongDownloadOutcome.DOWNLOADED -> row.target?.folder.orEmpty()
                SongDownloadOutcome.ALREADY_THERE -> stringResource(R.string.download_already_there)
                SongDownloadOutcome.ERROR -> row.error.ifEmpty { stringResource(R.string.download_not_done) }
            },
            style = MaterialTheme.typography.labelSmall,
            color = when (row.outcome) {
                SongDownloadOutcome.DOWNLOADED -> LocalXpiderTokens.current.badgeSyncedColor
                SongDownloadOutcome.ERROR -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
