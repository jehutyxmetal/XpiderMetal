package com.jehutyx.apps.xpidermetal.ui.lyrics

import com.jehutyx.apps.xpidermetal.ui.components.LocalOtherLyrics
import com.jehutyx.apps.xpidermetal.ui.components.OtherLyricsBadge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.lyrics.AlbumTrackOutcome
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

@Composable
fun AlbumLyricsDownloadDialog(
    state: AlbumDownloadUiState,
    onToggleUpgradePlain: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onOpenManualSearch: (Long) -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val tokens = LocalXpiderTokens.current
    val needsSaf = state.statuses.any { it.state == AlbumTrackOutcome.NEEDS_SAF }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.album_download_title, state.albumName), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!state.hasStarted) {
                    Text(
                        text = stringResource(R.string.album_skip_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.album_upgrade_plain),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.upgradePlainOnly,
                            onCheckedChange = onToggleUpgradePlain
                        )
                    }
                } else {
                    if (state.isRunning) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                    }
                    if (needsSaf) {
                        Button(
                            onClick = onRequestAddSafFolder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Text(stringResource(R.string.album_authorize_saf))
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.statuses, key = { it.track.id }) { item ->
                            val statusColor = when (item.state) {
                                AlbumTrackOutcome.SAVED_SYNCED,
                                AlbumTrackOutcome.SKIPPED_ALREADY_SYNCED -> tokens.badgeSyncedColor
                                AlbumTrackOutcome.SAVED_PLAIN,
                                AlbumTrackOutcome.SKIPPED_PLAIN_KEPT -> tokens.badgePlainColor
                                AlbumTrackOutcome.NOT_FOUND,
                                AlbumTrackOutcome.NEEDS_SAF,
                                AlbumTrackOutcome.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val hasOthers = item.track.id in LocalOtherLyrics.current
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (hasOthers || !state.isRunning && item.state == AlbumTrackOutcome.NOT_FOUND) {
                                            onOpenManualSearch(item.track.id)
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.track.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.detail.ifBlank { stringResource(R.string.album_pending) },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor
                                    )
                                }
                                OtherLyricsBadge(item.track.id)
                                if (!state.isRunning && item.state == AlbumTrackOutcome.NOT_FOUND) {
                                    Text(
                                        text = stringResource(R.string.album_manual),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!state.hasStarted) {
                Button(onClick = onStart) {
                    Text(stringResource(R.string.album_start, pluralStringResource(R.plurals.tracks, state.tracks.size, state.tracks.size)))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(if (state.isRunning) R.string.upload_hide else R.string.close))
                }
            }
        },
        dismissButton = {
            if (!state.hasStarted) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            } else if (state.isRunning) {
                TextButton(onClick = onStop) { Text(stringResource(R.string.lyrics_upload_stop)) }
            } else if (state.download?.missing.orEmpty().isNotEmpty()) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
        }
    )
}
