package com.jehutyx.apps.xpidermetal.ui.youtube

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadEntity
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideo
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** All that was saved from YouTube, with its quality, its size and when. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YouTubeHistoryPage(viewModel: YouTubeViewModel, onBack: () -> Unit) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    var isClearing by remember { mutableStateOf(false) }
    val rows = history.orEmpty()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.youtube_history)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (rows.isNotEmpty()) {
                    IconButton(onClick = { isClearing = true }) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(R.string.youtube_history_clear))
                    }
                }
            }
        )
        // Before it is read it would look empty
        if (history == null) return@Column
        LazyColumn(contentPadding = WindowInsets.navigationBars.asPaddingValues(), modifier = Modifier.fillMaxSize()) {
            item {
                val total = Formatter.formatShortFileSize(LocalContext.current, rows.sumOf { it.sizeBytes })
                Text(
                    text = if (rows.isEmpty()) stringResource(R.string.youtube_history_empty)
                    else pluralStringResource(R.plurals.youtube_history_count, rows.size, rows.size, total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            items(rows, key = { "${it.videoId} ${it.isVideo} ${it.downloadedAtMs}" }) { row ->
                // Its page, to watch it or download it again
                HistoryRow(row, onClick = { viewModel.play(YouTubeVideo(row.videoId, row.title, row.channel, durationSec = null, views = null)) })
            }
        }
    }
    if (isClearing) {
        Question(
            text = stringResource(R.string.youtube_history_clear) + "?\n\n" + stringResource(R.string.youtube_history_clear_desc),
            accept = stringResource(R.string.youtube_history_clear_action),
            onAccept = {
                isClearing = false
                viewModel.clearHistory()
            },
            onDismiss = { isClearing = false }
        )
    }
}

@Composable
private fun HistoryRow(row: YouTubeDownloadEntity, onClick: () -> Unit) {
    val context = LocalContext.current
    val quality = when {
        row.quality <= 0 -> null
        row.isVideo -> "${row.quality}p"
        else -> "${row.quality} kbps"
    }
    val date = DateUtils.formatDateTime(
        context, row.downloadedAtMs,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        WebPicture(
            urls = listOf(YouTubeVideo(row.videoId, row.title, row.channel, durationSec = null, views = null).thumbnailUrl),
            placeholder = if (row.isVideo) Icons.Outlined.Videocam else Icons.Outlined.MusicNote,
            shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt),
            modifier = Modifier.size(width = 96.dp, height = 54.dp)
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(row.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = listOfNotNull(
                    stringResource(if (row.isVideo) R.string.youtube_video else R.string.youtube_audio),
                    quality,
                    Formatter.formatShortFileSize(context, row.sizeBytes)
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall
            )
            Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
