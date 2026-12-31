package com.jehutyx.apps.xpidermetal.ui.upload

import android.text.format.Formatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.upload.SongConflict
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadManager
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadOutcome
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadRow
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadState
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadStep
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.FilterChip
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** Shows where each song will go, and asks about those that seem to be there already. */
@Composable
fun SongUploadDialog(state: SongUploadState, manager: SongUploadManager) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    AlertDialog(
        onDismissRequest = {
            when (state.step) {
                SongUploadStep.UPLOADING -> manager.hide()
                SongUploadStep.CHECKING -> Unit
                else -> manager.close()
            }
        },
        title = { Text(stringResource(R.string.upload_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.libraries.size > 1 && state.step != SongUploadStep.UPLOADING) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.libraries.forEach { library ->
                            FilterChip(
                                selected = library == state.library,
                                onClick = { manager.setLibrary(library) },
                                label = { Text(library.name) },
                                enabled = state.step == SongUploadStep.REVIEW || state.error != null
                            )
                        }
                    }
                }
                when (state.step) {
                    SongUploadStep.CHECKING -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.upload_checking))
                    }
                    SongUploadStep.UPLOADING -> {
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        Note(stringResource(R.string.upload_progress, size(state.sentBytes), size(state.totalBytes)))
                    }
                    SongUploadStep.REVIEW -> {
                        state.library?.let { Note(stringResource(R.string.upload_destination, it.path)) }
                        if (state.isMetered) {
                            Text(
                                stringResource(R.string.upload_metered, size(state.totalBytes)),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        val unanswered = state.rows.filter { it.needsAnswer }
                        if (unanswered.isNotEmpty()) Text(stringResource(R.string.upload_conflicts))
                        if (unanswered.size > 1) {
                            val areAll = unanswered.all { it.isChosen }
                            TextButton(onClick = { manager.setAllChosen(!areAll) }) {
                                Text(stringResource(if (areAll) R.string.upload_choose_none else R.string.upload_choose_all))
                            }
                        }
                    }
                    SongUploadStep.DONE -> {
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        state.note?.let { Text(it) }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    // First those that need an answer
                    items(state.rows.sortedByDescending { it.needsAnswer }, key = { it.id }) { row ->
                        UploadRow(row, isReview = state.step == SongUploadStep.REVIEW, onChoose = manager::setChosen)
                    }
                }
            }
        },
        confirmButton = {
            when (state.step) {
                SongUploadStep.REVIEW -> Button(onClick = manager::start, enabled = state.chosen.isNotEmpty()) {
                    Text(stringResource(R.string.upload_start, state.chosen.size, size(state.totalBytes)))
                }
                SongUploadStep.UPLOADING -> TextButton(onClick = manager::hide) { Text(stringResource(R.string.upload_hide)) }
                SongUploadStep.DONE -> TextButton(onClick = manager::close) { Text(stringResource(R.string.close)) }
                SongUploadStep.CHECKING -> TextButton(onClick = manager::close) { Text(stringResource(R.string.cancel)) }
            }
        },
        dismissButton = {
            when (state.step) {
                SongUploadStep.REVIEW -> TextButton(onClick = manager::close) { Text(stringResource(R.string.cancel)) }
                SongUploadStep.UPLOADING -> TextButton(onClick = manager::close) { Text(stringResource(R.string.lyrics_upload_stop)) }
                else -> Unit
            }
        }
    )
}

@Composable
private fun UploadRow(row: SongUploadRow, isReview: Boolean, onChoose: (Long, Boolean) -> Unit) {
    val canChoose = isReview && row.needsAnswer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (canChoose) {
                    Modifier.toggleable(row.isChosen, role = Role.Checkbox) { onChoose(row.id, it) }
                } else {
                    Modifier
                }
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.upload.track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = if (isReview) reviewText(row) else outcomeText(row),
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    row.outcome == SongUploadOutcome.UPLOADED -> LocalXpiderTokens.current.badgeSyncedColor
                    row.outcome == SongUploadOutcome.ERROR -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        if (canChoose) Checkbox(checked = row.isChosen, onCheckedChange = null)
    }
}

@Composable
private fun Note(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun reviewText(row: SongUploadRow): String = when {
    row.upload.isAlreadyThere -> stringResource(R.string.upload_already_there)
    row.upload.conflict == SongConflict.SAME_NAME -> stringResource(R.string.upload_conflict_same, row.upload.path)
    row.upload.conflict == SongConflict.SIMILAR ->
        stringResource(R.string.upload_conflict_similar, "${row.upload.folder}/${row.upload.existingName}")
    row.upload.conflict == SongConflict.IN_JELLYFIN -> stringResource(R.string.upload_conflict_jellyfin)
    else -> row.upload.path
}

@Composable
private fun outcomeText(row: SongUploadRow): String = when (row.outcome) {
    SongUploadOutcome.WAITING -> stringResource(R.string.upload_waiting)
    SongUploadOutcome.UPLOADING -> stringResource(R.string.lyrics_upload_uploading)
    SongUploadOutcome.UPLOADED -> stringResource(R.string.lyrics_upload_done)
    SongUploadOutcome.SKIPPED -> stringResource(if (row.upload.isAlreadyThere) R.string.upload_already_there else R.string.upload_skipped)
    SongUploadOutcome.NOT_SENT -> stringResource(R.string.lyrics_upload_not_sent)
    SongUploadOutcome.ERROR -> row.error
}
