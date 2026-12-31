package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.data.upload.LyricsUploadOutcome
import com.jehutyx.apps.xpidermetal.data.upload.LyricsUploadRow
import com.jehutyx.apps.xpidermetal.data.upload.LyricsUploadState
import com.jehutyx.apps.xpidermetal.data.upload.LyricsUploadStep
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** Uploads lyrics to Jellyfin, asking what to do with the songs that already have others there. */
@Composable
fun LyricsUploadDialog(
    state: LyricsUploadState,
    onSetReplace: (String, Boolean) -> Unit,
    onSetReplaceAll: (Boolean) -> Unit,
    onStart: () -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit
) {
    val isRunning = state.step == LyricsUploadStep.CHECKING || state.step == LyricsUploadStep.UPLOADING
    val pendingCount = state.rows.count { it.isPending }
    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        title = { Text(stringResource(R.string.lyrics_upload_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isRunning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (state.step == LyricsUploadStep.CHECKING) Text(stringResource(R.string.lyrics_upload_checking))
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.missingSongs > 0) {
                    Note(pluralStringResource(R.plurals.lyrics_upload_missing, state.missingSongs, state.missingSongs))
                }
                if (state.step == LyricsUploadStep.REVIEW && state.conflicts.isNotEmpty()) {
                    Text(stringResource(R.string.lyrics_upload_conflicts))
                    if (state.conflicts.size > 1) {
                        val areAll = state.conflicts.all { it.mustReplace }
                        TextButton(onClick = { onSetReplaceAll(!areAll) }) {
                            Text(stringResource(if (areAll) R.string.lyrics_upload_keep_all else R.string.lyrics_upload_replace_all))
                        }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    // First those that need an answer
                    items(state.rows.sortedByDescending { it.upload?.remote != null && !it.upload.isSame }, key = { it.key }) { row ->
                        UploadRow(row, onSetReplace)
                    }
                }
            }
        },
        confirmButton = {
            when (state.step) {
                LyricsUploadStep.REVIEW -> Button(onClick = onStart, enabled = pendingCount > 0) {
                    Text(stringResource(R.string.lyrics_upload_start, pendingCount))
                }
                LyricsUploadStep.DONE -> TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                LyricsUploadStep.UPLOADING -> TextButton(onClick = onHide) { Text(stringResource(R.string.upload_hide)) }
                LyricsUploadStep.CHECKING -> TextButton(onClick = onDismiss) { Text(stringResource(R.string.lyrics_upload_stop)) }
            }
        },
        dismissButton = {
            if (state.step == LyricsUploadStep.REVIEW) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            } else if (state.step == LyricsUploadStep.UPLOADING) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.lyrics_upload_stop)) }
            }
        }
    )
}

@Composable
private fun UploadRow(row: LyricsUploadRow, onSetReplace: (String, Boolean) -> Unit) {
    val isConflict = row.outcome == LyricsUploadOutcome.CONFLICT
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isConflict) {
                    Modifier.toggleable(row.mustReplace, role = Role.Checkbox) { onSetReplace(row.key, it) }
                } else {
                    Modifier
                }
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (isConflict) {
                row.upload?.remote?.let { Note(stringResource(R.string.lyrics_upload_there, describe(it))) }
                row.upload?.local?.let { Note(stringResource(R.string.lyrics_upload_here, describe(it))) }
            } else {
                Text(
                    text = outcomeText(row),
                    style = MaterialTheme.typography.labelSmall,
                    color = when (row.outcome) {
                        LyricsUploadOutcome.UPLOADED -> LocalXpiderTokens.current.badgeSyncedColor
                        LyricsUploadOutcome.ERROR -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
        if (isConflict) Checkbox(checked = row.mustReplace, onCheckedChange = null)
    }
}

@Composable
private fun Note(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun describe(lyrics: ParsedLyrics): String {
    val lines = lyrics.lines.count { it.text.isNotBlank() }
    return stringResource(if (lyrics.isSynced) R.string.filter_synced else R.string.filter_plain) + " · " +
        pluralStringResource(R.plurals.lyrics_lines, lines, lines)
}

@Composable
private fun outcomeText(row: LyricsUploadRow): String = when (row.outcome) {
    LyricsUploadOutcome.NEW -> stringResource(R.string.lyrics_upload_new)
    LyricsUploadOutcome.CONFLICT -> ""
    LyricsUploadOutcome.SAME -> stringResource(R.string.lyrics_upload_same)
    LyricsUploadOutcome.NO_LYRICS -> stringResource(R.string.no_lyrics_yet)
    LyricsUploadOutcome.UPLOADING -> stringResource(R.string.lyrics_upload_uploading)
    LyricsUploadOutcome.UPLOADED -> stringResource(R.string.lyrics_upload_done)
    LyricsUploadOutcome.KEPT -> stringResource(R.string.lyrics_upload_kept)
    LyricsUploadOutcome.NOT_SENT -> stringResource(R.string.lyrics_upload_not_sent)
    LyricsUploadOutcome.ERROR -> row.error
}
