package com.xpidermetal.app.ui.lyrics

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.data.lyrics.AlbumTrackOutcome
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@Composable
fun AlbumLyricsDownloadDialog(
    state: AlbumDownloadUiState,
    onSelectTarget: (LyricsSaveTarget) -> Unit,
    onToggleUpgradePlain: (Boolean) -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
    onOpenManualSearch: (Long) -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val tokens = LocalXpiderTokens.current
    val needsSaf = state.statuses.any { it.state == AlbumTrackOutcome.NEEDS_SAF }

    AlertDialog(
        onDismissRequest = { if (!state.isRunning) onDismiss() },
        title = { Text(stringResource(R.string.album_download_title, state.albumName), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!state.hasStarted) {
                    Text(stringResource(R.string.album_save_target), style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedTarget == LyricsSaveTarget.LRC_FILE,
                            onClick = { onSelectTarget(LyricsSaveTarget.LRC_FILE) },
                            label = { Text(".lrc") }
                        )
                        FilterChip(
                            selected = state.selectedTarget == LyricsSaveTarget.EMBED_AUDIO,
                            onClick = { onSelectTarget(LyricsSaveTarget.EMBED_AUDIO) },
                            label = { Text(stringResource(R.string.embed)) }
                        )
                        FilterChip(
                            selected = state.selectedTarget == LyricsSaveTarget.BOTH,
                            onClick = { onSelectTarget(LyricsSaveTarget.BOTH) },
                            label = { Text(stringResource(R.string.both)) }
                        )
                    }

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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (!state.isRunning && item.state == AlbumTrackOutcome.NOT_FOUND) {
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
                TextButton(onClick = onDismiss, enabled = !state.isRunning) {
                    Text(stringResource(R.string.close))
                }
            }
        },
        dismissButton = {
            if (!state.hasStarted) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}
