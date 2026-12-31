package com.jehutyx.apps.xpidermetal.ui.info

import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.foundation.layout.Arrangement
import com.jehutyx.apps.xpidermetal.ui.components.DownloadedIcon
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.components.grouped
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.ui.components.LyricsStatusBadge
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.forSong
import java.util.Locale

@Composable
fun TrackInfoScreen(
    viewModel: TrackInfoViewModel,
    onBack: () -> Unit,
    onOpenBandInfo: () -> Unit,
    onEditTags: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deletion by viewModel.deletion.collectAsStateWithLifecycle()
    val isDeleted by viewModel.isDeleted.collectAsStateWithLifecycle()
    LaunchedEffect(isDeleted) { if (isDeleted) onBack() }
    InfoScaffold(title = stringResource(R.string.track_info), onBack = onBack) {
        val track = state.track
        if (track != null) {
            TrackDetails(track, onOpenBandInfo, onEditTags, onDelete = { viewModel.askToDelete(track) })
        } else if (!state.isLoading && !isDeleted) {
            Text(
                text = stringResource(R.string.info_track_missing),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    deletion?.let {
        DeleteSongDialog(
            state = it,
            onConfirm = viewModel::confirmDeletion,
            onConsent = viewModel::onDeletionConsent,
            onDismiss = viewModel::cancelDeletion
        )
    }
}

@Composable
private fun TrackDetails(track: Track, onOpenBandInfo: () -> Unit, onEditTags: () -> Unit, onDelete: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        TrackArtwork(uri = track.albumArtUri, size = 112.dp, cornerRadius = tokens.radiusAlbumArt)
        Spacer(Modifier.width(tokens.spaceMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.headlineSmall.forSong())
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.padding(top = tokens.spaceSm),
                horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!track.isRemote) LyricsStatusBadge(status = track.lyricsStatus)
                DownloadedIcon(track)
            }
        }
    }
    Spacer(Modifier.height(tokens.spaceLg))
    Button(
        onClick = onOpenBandInfo,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
    ) {
        Icon(Icons.Outlined.Groups, contentDescription = null)
        Spacer(Modifier.width(tokens.spaceSm))
        Text(stringResource(R.string.band_info).uppercase())
    }
    if (!track.isRemote) {
        OutlinedButton(
            onClick = onEditTags,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = tokens.spaceSm)
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Outlined.Edit, contentDescription = null)
            Spacer(Modifier.width(tokens.spaceSm))
            Text(stringResource(R.string.tags_edit).uppercase())
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isPreparing by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = {
            isPreparing = true
            scope.launch {
                try {
                    context.startActivity(TrackShare.chooser(context, track))
                } finally {
                    isPreparing = false
                }
            }
        },
        enabled = !isPreparing,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = tokens.spaceSm)
            .heightIn(min = 48.dp)
    ) {
        Icon(Icons.Outlined.Share, contentDescription = null)
        Spacer(Modifier.width(tokens.spaceSm))
        Text(stringResource(R.string.share_song).uppercase())
    }
    Spacer(Modifier.height(tokens.spaceMd))

    SelectionContainer {
        Column {
            InfoRow(R.string.info_title, track.title)
            InfoRow(R.string.info_artist, track.artist)
            InfoRow(R.string.info_album, track.album)
            InfoRow(R.string.info_genre, track.genre)
            InfoRow(R.string.info_year, track.year.takeIf { it > 0 }?.toString())
            // MediaStore stores the disc in the thousands
            InfoRow(R.string.info_track_number, (track.trackNumber % 1000).takeIf { it > 0 }?.toString())
            InfoRow(R.string.info_duration, DurationFormatter.formatMs(track.durationMs))
            InfoRow(R.string.info_format, track.format.displayLabel)
            InfoRow(R.string.info_bitrate, track.bitrateKbps.takeIf { it > 0 }?.let { "${grouped(it)} kbps" })
            InfoRow(R.string.info_size, track.sizeBytes.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) })
            InfoRow(R.string.info_replay_gain_track, track.replayGainTrackDb?.let(::decibels))
            InfoRow(R.string.info_replay_gain_album, track.replayGainAlbumDb?.let(::decibels))
            InfoRow(
                R.string.settings_jellyfin,
                when {
                    track.isStreamed -> stringResource(R.string.jellyfin_match_remote)
                    track.isDownloaded -> stringResource(R.string.jellyfin_icon_downloaded)
                    track.jellyfin == JellyfinMatch.SAME -> stringResource(R.string.jellyfin_match_same)
                    track.jellyfin == JellyfinMatch.POSSIBLE -> stringResource(R.string.jellyfin_match_possible)
                    else -> null
                }
            )
            InfoRow(R.string.info_file, track.fileName)
            InfoRow(R.string.info_folder, track.folderPath)
        }
    }
    if (!track.isStreamed) {
        OutlinedButton(
            onClick = onDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = tokens.spaceLg)
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Outlined.Delete, contentDescription = null)
            Spacer(Modifier.width(tokens.spaceSm))
            Text(stringResource(R.string.delete_song).uppercase())
        }
    }
}

private fun decibels(value: Float) = String.format(Locale.US, "%+.2f dB", value)

/** Back button, title and a scrolling column, shared by the information screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoScaffold(
    title: String,
    onBack: () -> Unit,
    /** For the screens that can be many steps away from it. */
    onOpenNowPlaying: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (onOpenNowPlaying != null) {
                    IconButton(onClick = onOpenNowPlaying) {
                        Icon(Icons.Outlined.PlayCircle, contentDescription = stringResource(R.string.nav_now_playing))
                    }
                }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(16.dp),
            content = content
        )
    }
}

/** Nothing is drawn for a value that is not known. */
@Composable
internal fun InfoRow(label: Int, value: String?) {
    if (value.isNullOrBlank()) return
    Row(modifier = Modifier.padding(vertical = 10.dp)) {
        Text(
            text = stringResource(label).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(128.dp)
                .padding(end = 12.dp, top = 3.dp)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
