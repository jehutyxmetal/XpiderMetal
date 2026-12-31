package com.jehutyx.apps.xpidermetal.ui.broadcast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forward30
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.data.broadcast.IcyTitle
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.player.OnAir
import com.jehutyx.apps.xpidermetal.ui.components.SleepTimerSheet
import com.jehutyx.apps.xpidermetal.ui.home.SongSearchSheet
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.skin.cardBorder
import com.jehutyx.apps.xpidermetal.ui.skin.playColor
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.forSong
import com.jehutyx.apps.xpidermetal.ui.youtube.Question
import kotlinx.coroutines.delay

private const val REWIND_MS = 15_000L
private const val FORWARD_MS = 30_000L
private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)

/**
 * The player of the radio and the podcasts.
 *
 * @param onBack null where the bar at the bottom is
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnAirScreen(
    viewModel: OnAirViewModel,
    onBack: (() -> Unit)?,
    onOpenPodcast: (PodcastEntity) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenSleepHistory: () -> Unit
) {
    val onAir = viewModel.onAir.collectAsStateWithLifecycle().value ?: return
    val station by viewModel.station.collectAsStateWithLifecycle()
    val episode by viewModel.episode.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val tokens = LocalXpiderTokens.current
    val colors = MaterialTheme.colorScheme
    val isStation = onAir.stationId != null
    var showsSleep by rememberSaveable { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var searched by rememberSaveable { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    stringResource(if (isStation) R.string.broadcast_radio else R.string.broadcast_podcasts).uppercase(),
                    style = MaterialTheme.typography.labelLarge
                )
            },
            navigationIcon = { onBack?.let { BackButton(it) } },
            actions = {
                IconButton(onClick = { showsSleep = true }) { Icon(Icons.Outlined.Bedtime, contentDescription = stringResource(R.string.sleep_timer)) }
                if (station?.isOwn == true) {
                    IconButton(onClick = { isDeleting = true }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.radio_delete)) }
                }
                IconButton(
                    onClick = {
                        viewModel.player.close()
                        onBack?.invoke()
                    }
                ) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close_player)) }
            }
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(tokens.spaceSm),
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(tokens.spaceLg)
        ) {
            WebPicture(
                listOfNotNull(onAir.coverUrl), if (isStation) Icons.Outlined.Radio else Icons.Outlined.Podcasts, RoundedCornerShape(tokens.radiusCard),
                Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f)
            )
            Status(onAir)
            // What sounds is the most important, and then who plays it
            Text(onAir.status.song ?: onAir.title, style = MaterialTheme.typography.headlineSmall.forSong(), textAlign = TextAlign.Center)
            Text(
                if (onAir.status.song != null) onAir.title else onAir.subtitle,
                style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center
            )
            station?.let {
                val quality = listOfNotNull(it.codec.takeIf(String::isNotEmpty), it.bitrateKbps.takeIf { kbps -> kbps > 0 }?.let { kbps -> "$kbps kbps" })
                if (quality.isNotEmpty()) Text(quality.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (!isStation) Place(onAir, viewModel)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
                if (isStation) {
                    val isFavorite = station?.isFavorite == true
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite)
                        )
                    }
                    PlayButton(onAir, viewModel.player::toggle)
                    // So that the main one stays in the middle
                    Box(Modifier.size(48.dp))
                } else {
                    SkipButton(isForward = false) { viewModel.player.seekBy(-REWIND_MS) }
                    PlayButton(onAir, viewModel.player::toggle)
                    SkipButton(isForward = true) { viewModel.player.seekBy(FORWARD_MS) }
                }
            }
            if (!isStation) SpeedButton(onAir.speed, viewModel.player::setSpeed)
            onAir.status.song?.let { song ->
                OutlinedButton(onClick = { searched = IcyTitle.searchText(song) }) { Text(stringResource(R.string.radio_find_song)) }
            }
            TextButton(
                onClick = {
                    viewModel.goBackToMusic()
                    onOpenNowPlaying()
                }
            ) { Text(stringResource(R.string.broadcast_back_to_music)) }
            episode?.let { row ->
                TextButton(onClick = { onOpenPodcast(PodcastEntity(row.episode.feedUrl, row.podcastTitle, coverUrl = row.podcastCoverUrl)) }) {
                    Text(stringResource(R.string.podcast_open))
                }
                Text(row.episode.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    if (showsSleep) {
        SleepTimerSheet(
            isBroadcast = true,
            onStarted = {
                showsSleep = false
                onOpenSleep()
            },
            onOpenHistory = {
                showsSleep = false
                onOpenSleepHistory()
            },
            onDismiss = { showsSleep = false }
        )
    }
    if (isDeleting) {
        Question(
            text = stringResource(R.string.radio_delete_question, onAir.title),
            accept = stringResource(R.string.delete),
            onAccept = {
                isDeleting = false
                viewModel.deleteStation()
                onBack?.invoke()
            },
            onDismiss = { isDeleting = false }
        )
    }
    searched?.let { query ->
        SongSearchSheet(
            tracks = tracks,
            startingQuery = query,
            onPlay = { found, index ->
                searched = null
                viewModel.playSongs(found, index)
                onOpenNowPlaying()
            },
            onDismiss = { searched = null }
        )
    }
}

@Composable
internal fun Status(onAir: OnAir) {
    val signal = LocalXpiderTokens.current.signal
    val text = statusOf(onAir) ?: return
    val isLive = onAir.isOn && !onAir.isWaiting && !onAir.status.isReconnecting
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isLive) Surface(shape = CircleShape, color = signal, modifier = Modifier.size(8.dp)) {}
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = if (isLive || onAir.status.hasFailed) signal else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Null when there is nothing to say. */
@Composable
private fun statusOf(onAir: OnAir): String? = when {
    onAir.status.hasFailed -> stringResource(if (onAir.stationId != null) R.string.radio_failed else R.string.podcast_failed)
    onAir.status.isReconnecting -> stringResource(R.string.broadcast_reconnecting)
    onAir.isWaiting -> stringResource(R.string.broadcast_connecting)
    onAir.isOn && onAir.stationId != null -> stringResource(R.string.radio_live)
    else -> null
}

/** Where the episode is. The finger moves it only once it is lifted. */
@Composable
private fun Place(onAir: OnAir, viewModel: OnAirViewModel) {
    val position by produceState(viewModel.player.positionMs(), onAir.mediaId, onAir.isOn) {
        while (true) {
            value = viewModel.player.positionMs()
            delay(500L)
        }
    }
    var dragged by remember(onAir.mediaId) { mutableStateOf<Float?>(null) }
    val duration = onAir.durationMs.coerceAtLeast(1L)
    val shown = dragged?.toLong() ?: position.coerceIn(0L, duration)
    val label = stringResource(R.string.episode_place)
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = shown.toFloat(),
            onValueChange = { dragged = it },
            onValueChangeFinished = {
                dragged?.let { viewModel.player.seekTo(it.toLong()) }
                dragged = null
            },
            valueRange = 0f..duration.toFloat(),
            enabled = onAir.durationMs > 0L,
            modifier = Modifier.semantics { contentDescription = label }
        )
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(DurationFormatter.formatMs(shown), style = MaterialTheme.typography.labelMedium)
            Text(DurationFormatter.formatMs(onAir.durationMs), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PlayButton(onAir: OnAir, onClick: () -> Unit) = FilledIconButton(onClick = onClick, modifier = Modifier.size(72.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = playColor(), contentColor = MaterialTheme.colorScheme.onPrimary)) {
    val isStation = onAir.stationId != null
    if (onAir.isWaiting || onAir.status.isReconnecting) {
        CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
    }
    Icon(
        imageVector = if (!onAir.isOn) Icons.Outlined.PlayArrow else if (isStation) Icons.Outlined.Stop else Icons.Outlined.Pause,
        contentDescription = stringResource(if (!onAir.isOn) R.string.play else if (isStation) R.string.radio_stop else R.string.pause),
        modifier = Modifier.size(if (onAir.isWaiting || onAir.status.isReconnecting) 16.dp else 36.dp)
    )
}

@Composable
private fun SkipButton(isForward: Boolean, onClick: () -> Unit) = IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            if (isForward) Icons.Outlined.Forward30 else Icons.Outlined.Replay,
            contentDescription = stringResource(if (isForward) R.string.broadcast_forward else R.string.broadcast_rewind),
            modifier = Modifier.size(28.dp)
        )
        // There is no icon of its own for 15
        if (!isForward) Text("15", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SpeedButton(speed: Float, onSelect: (Float) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { isOpen = true }) { Text(stringResource(R.string.podcast_speed, nameOf(speed))) }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            SPEEDS.forEach { option ->
                DropdownMenuItem(
                    text = { Text("${nameOf(option)}×") },
                    onClick = {
                        isOpen = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

private fun nameOf(speed: Float): String = "%.2f".format(speed).trimEnd('0').trimEnd('.', ',')

/** What is on the air, floating over the lists. */
@Composable
fun OnAirBar(onAir: OnAir, onOpen: () -> Unit, onToggle: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalXpiderTokens.current
    val colors = MaterialTheme.colorScheme
    val isStation = onAir.stationId != null
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(tokens.radiusCard),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = cardBorder(BorderStroke(1.dp, colors.outlineVariant)),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(tokens.spaceSm)) {
            WebPicture(
                listOfNotNull(onAir.coverUrl), if (isStation) Icons.Outlined.Radio else Icons.Outlined.Podcasts,
                RoundedCornerShape(tokens.radiusAlbumArt), Modifier.size(48.dp)
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(onAir.status.song ?: onAir.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(statusOf(onAir), if (onAir.status.song != null) onAir.title else onAir.subtitle).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggle) {
                Icon(
                    if (!onAir.isOn) Icons.Outlined.PlayArrow else if (isStation) Icons.Outlined.Stop else Icons.Outlined.Pause,
                    contentDescription = stringResource(if (!onAir.isOn) R.string.play else if (isStation) R.string.radio_stop else R.string.pause)
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close_player)) }
        }
    }
}
