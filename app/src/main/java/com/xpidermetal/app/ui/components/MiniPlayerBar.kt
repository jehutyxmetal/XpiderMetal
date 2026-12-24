package com.xpidermetal.app.ui.components

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.DurationFormatter
import com.xpidermetal.app.player.PlaybackUiState
import com.xpidermetal.app.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.flow.StateFlow

/** The current song, floating over the content with its cover as the background. */
@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    positionMs: StateFlow<Long>,
    onOpenNowPlaying: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val tokens = LocalXpiderTokens.current
    val openLabel = stringResource(R.string.open_player)

    // White on a dark scrim in both modes: what is behind the text is the cover, not the theme
    Surface(
        onClick = onOpenNowPlaying,
        shape = RoundedCornerShape(tokens.radiusCard),
        color = Color(0xFF1A1A1A),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        modifier = modifier
            .fillMaxWidth()
            .semantics { onClick(label = openLabel, action = null) }
    ) {
        Box {
            AsyncImage(
                model = track.albumArtUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                error = painterResource(R.mipmap.ic_launcher_foreground),
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.6f))
            )
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = tokens.spaceMd, end = tokens.spaceXs, top = tokens.spaceSm, bottom = tokens.spaceXs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SongTitle(track, MaterialTheme.typography.titleMedium)
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onPlayPause) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(if (playbackState.isPlaying) R.string.pause else R.string.play),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = onSkipNext, enabled = playbackState.hasNext) {
                        Icon(
                            imageVector = Icons.Outlined.SkipNext,
                            contentDescription = stringResource(R.string.next),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.close_player),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                SegmentedProgress(
                    positionMs = positionMs,
                    durationMs = playbackState.durationMs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.spaceMd)
                        .height(4.dp)
                )
                PlaybackTimes(
                    positionMs = positionMs,
                    durationMs = playbackState.durationMs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = tokens.spaceMd, end = tokens.spaceMd, top = 6.dp, bottom = tokens.spaceSm)
                )
            }
        }
    }
}

/** What has been played, what is left and the whole length. */
@Composable
private fun PlaybackTimes(positionMs: StateFlow<Long>, durationMs: Long, modifier: Modifier) {
    val position = positionMs.collectAsStateWithLifecycle()
    // In whole seconds: it changes once in a second, and what is left always adds up
    val total = durationMs.coerceAtLeast(0L) / 1_000L
    val played by remember(total) { derivedStateOf { (position.value / 1_000L).coerceIn(0L, total) } }
    val playedText = DurationFormatter.formatMs(played * 1_000L)
    val leftText = DurationFormatter.formatMs((total - played) * 1_000L)
    val totalText = DurationFormatter.formatMs(total * 1_000L)
    val description = stringResource(R.string.playback_times, playedText, leftText, totalText)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        listOf(playedText, "-$leftText", totalText).forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
    }
}

/** Discrete blocks, like a level meter. */
@Composable
private fun SegmentedProgress(positionMs: StateFlow<Long>, durationMs: Long, modifier: Modifier) {
    // Only read while drawing, so the ticks don't recompose anything
    val position = positionMs.collectAsStateWithLifecycle()
    Canvas(modifier) {
        val fraction = if (durationMs > 0L) (position.value.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        val gap = 2.dp.toPx()
        val width = (size.width - gap * (SEGMENTS - 1)) / SEGMENTS
        val filled = fraction * SEGMENTS
        repeat(SEGMENTS) { index ->
            drawRect(
                color = if (index < filled) Color.White else Color.White.copy(alpha = 0.28f),
                topLeft = Offset(index * (width + gap), 0f),
                size = Size(width, size.height)
            )
        }
    }
}

private const val SEGMENTS = 48
