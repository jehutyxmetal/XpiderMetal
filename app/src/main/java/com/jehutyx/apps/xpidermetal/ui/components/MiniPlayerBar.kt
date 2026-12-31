package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material.icons.outlined.CloseFullscreen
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
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.player.PlaybackUiState
import com.jehutyx.apps.xpidermetal.ui.skin.cardBorder
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.flow.StateFlow

/** The current song, floating over the content with its cover as the background. */
@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    positionMs: StateFlow<Long>,
    onOpenNowPlaying: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onMinimize: () -> Unit,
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
        border = cardBorder(BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))),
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
                    IconButton(onClick = onMinimize) {
                        Icon(
                            imageVector = Icons.Outlined.CloseFullscreen,
                            contentDescription = stringResource(R.string.mini_player_shrink),
                            modifier = Modifier.size(20.dp)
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

/** The mini player when it is minimized: only the cover, and whether it plays. */
@Composable
fun MiniPlayerCover(playbackState: PlaybackUiState, onExpand: () -> Unit, modifier: Modifier = Modifier) {
    val track = playbackState.currentTrack ?: return
    val description = stringResource(R.string.mini_player_expand, track.title, track.artist)
    Surface(
        onClick = onExpand,
        shape = RoundedCornerShape(LocalXpiderTokens.current.radiusCard),
        color = Color(0xFF1A1A1A),
        contentColor = Color.White,
        border = cardBorder(BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))),
        shadowElevation = 6.dp,
        modifier = modifier
            .size(64.dp)
            .semantics { contentDescription = description }
    ) {
        Box(contentAlignment = Alignment.Center) {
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
                    .background(Color.Black.copy(alpha = 0.45f))
            )
            if (playbackState.isPlaying) {
                PlayingBars(Modifier.size(24.dp))
            } else {
                Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Bars that go up and down, each one at its own pace. */
@Composable
private fun PlayingBars(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "playing")
    val heights = BAR_PACES_MS.map { pace ->
        transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(pace), RepeatMode.Reverse), label = "bar")
    }
    // Only read while drawing, so that they don't recompose anything
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (heights.size - 1)) / heights.size
        heights.forEachIndexed { index, height ->
            val tall = size.height * height.value
            drawRect(Color.White, Offset(index * (width + gap), size.height - tall), Size(width, tall))
        }
    }
}

private val BAR_PACES_MS = listOf(420, 310, 530, 370)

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
