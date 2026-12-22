package com.xpidermetal.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.DurationFormatter
import com.xpidermetal.app.ui.components.FormatBadge
import com.xpidermetal.app.ui.components.LyricsStatusBadge
import com.xpidermetal.app.ui.components.TrackArtwork
import com.xpidermetal.app.ui.lyrics.SaveTargetDialog
import com.xpidermetal.app.ui.lyrics.SyncedLyricsViewer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: NowPlayingViewModel,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyricsSearch: (Long) -> Unit,
    onOpenLyricsBrowser: (Long) -> Unit,
    onOpenLyricsEditor: (Long) -> Unit
) {
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerManager.state.collectAsStateWithLifecycle()
    val activeLyrics by viewModel.activeLyrics.collectAsStateWithLifecycle()
    val pendingOffsetSave by viewModel.pendingOffsetSaveContent.collectAsStateWithLifecycle()
    val offsetSaveMessage by viewModel.offsetSaveMessage.collectAsStateWithLifecycle()

    var showQueue by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showLyricsPane by remember { mutableStateOf(false) }
    var scrubbingPosition by remember { mutableStateOf<Float?>(null) }

    val track = playback.currentTrack

    LaunchedEffect(showLyricsPane, track?.id) {
        if (showLyricsPane) {
            viewModel.reloadCurrentLyrics()
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            MaterialTheme.colorScheme.background
        )
    )

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Cerrar")
                    }
                },
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.now_playing),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (sleepTimer.isActive) {
                            Text(
                                text = if (sleepTimer.endOfTrack) {
                                    "Fin de pista"
                                } else {
                                    "Timer ${DurationFormatter.formatMs(sleepTimer.remainingMs)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                actions = {
                    if (track != null) {
                        IconButton(onClick = { onOpenLyricsEditor(track.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar / sincronizar letra")
                        }
                        IconButton(onClick = { onOpenLyricsSearch(track.id) }) {
                            Icon(Icons.Default.Search, contentDescription = "Descargar letra")
                        }
                    }
                    IconButton(onClick = { showLyricsPane = !showLyricsPane }) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = "Letras",
                            tint = if (showLyricsPane) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (track == null) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("Selecciona una canción de tu biblioteca", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@Scaffold
            }

            if (showLyricsPane) {
                offsetSaveMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                SyncedLyricsViewer(
                    track = track,
                    parsedLyrics = activeLyrics,
                    positionMs = playback.positionMs,
                    onSeekTo = viewModel.playerController::seekTo,
                    onOpenSearch = { onOpenLyricsSearch(track.id) },
                    onOpenBrowser = { onOpenLyricsBrowser(track.id) },
                    onOpenEditor = { onOpenLyricsEditor(track.id) },
                    onSaveAdjustedLyrics = viewModel::requestSaveOffsetLyrics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 6.dp)
                )
            } else {
                Spacer(Modifier.height(8.dp))
                TrackArtwork(
                    uri = track.albumArtUri,
                    size = 300.dp,
                    cornerRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .aspectRatio(1f)
                )
                Spacer(Modifier.weight(1f))
            }

            // Track info + badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} — ${track.album}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        FormatBadge(format = track.format)
                        LyricsStatusBadge(status = track.lyricsStatus)
                    }
                }
                IconButton(onClick = { viewModel.toggleFavorite(track) }) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Seek slider
            val totalMs = playback.durationMs.coerceAtLeast(1L)
            val sliderVal = scrubbingPosition ?: playback.positionMs.toFloat().coerceIn(0f, totalMs.toFloat())
            Slider(
                value = sliderVal,
                onValueChange = { scrubbingPosition = it },
                onValueChangeFinished = {
                    scrubbingPosition?.let { viewModel.playerController.seekTo(it.toLong()) }
                    scrubbingPosition = null
                },
                valueRange = 0f..totalMs.toFloat(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(DurationFormatter.formatMs(sliderVal.toLong()), style = MaterialTheme.typography.labelSmall)
                Text(DurationFormatter.formatMs(totalMs), style = MaterialTheme.typography.labelSmall)
            }

            Spacer(Modifier.height(12.dp))

            // Transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = viewModel.playerController::toggleShuffle) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (playback.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = viewModel.playerController::skipPrevious) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(36.dp))
                }
                FilledIconButton(
                    onClick = viewModel.playerController::playPause,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir",
                        modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(onClick = viewModel.playerController::skipNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = viewModel.playerController::cycleRepeatMode) {
                    Icon(
                        imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repetir",
                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom utility row: Queue, Equalizer, Sleep Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Cola")
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Default.Equalizer, contentDescription = "Ecualizador")
                }
                IconButton(onClick = { showSleepDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Temporizador",
                        tint = if (sleepTimer.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(
            queue = playback.queue,
            currentIndex = playback.currentIndex,
            onDismiss = { showQueue = false },
            onSelectIndex = {
                viewModel.playerController.playQueueIndex(it)
                showQueue = false
            },
            onMoveItem = viewModel.playerController::moveQueueItem,
            onRemoveItem = viewModel.playerController::removeQueueItem
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text(stringResource(R.string.sleep_timer)) },
            text = {
                Column {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        TextButton(
                            onClick = {
                                viewModel.sleepTimerManager.startMinutes(mins)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$mins minutos", modifier = Modifier.fillMaxWidth())
                        }
                    }
                    TextButton(
                        onClick = {
                            viewModel.sleepTimerManager.startEndOfTrack()
                            showSleepDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.sleep_timer_end_of_track), modifier = Modifier.fillMaxWidth())
                    }
                    if (sleepTimer.isActive) {
                        TextButton(
                            onClick = {
                                viewModel.sleepTimerManager.cancel()
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.sleep_timer_off), color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (pendingOffsetSave != null) {
        SaveTargetDialog(
            formatLabel = track?.format?.displayLabel ?: "Audio",
            onDismiss = viewModel::cancelSaveOffsetLyrics,
            onSelectTarget = viewModel::confirmSaveOffsetLyrics
        )
    }
}
