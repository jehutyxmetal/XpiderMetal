package com.xpidermetal.app.ui.player

import com.xpidermetal.app.ui.lyrics.LyricsFinderActions
import com.xpidermetal.app.ui.components.SongTitle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.ui.components.FormatBadge
import com.xpidermetal.app.ui.components.JellyfinBadge
import com.xpidermetal.app.ui.components.LyricsStatusBadge
import com.xpidermetal.app.ui.components.SleepTimerSheet
import com.xpidermetal.app.ui.components.TrackArtwork
import com.xpidermetal.app.ui.components.sleepTimerLabel
import com.xpidermetal.app.ui.lyrics.SaveTargetDialog
import com.xpidermetal.app.ui.lyrics.SyncedLyricsViewer
import com.xpidermetal.app.ui.theme.AlbumArtPaletteExtractor
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: NowPlayingViewModel,
    onOpenEqualizer: () -> Unit,
    onOpenLyricsSearch: (Long) -> Unit,
    onOpenLyricsBrowser: (Long) -> Unit,
    onOpenLyricsEditor: (Long) -> Unit,
    onOpenTrackInfo: (Long) -> Unit,
    onOpenSleep: () -> Unit,
    onUploadLyrics: (Track) -> Unit,
    onDownloadSong: (Track) -> Unit
) {
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerManager.state.collectAsStateWithLifecycle()
    val activeLyrics by viewModel.activeLyrics.collectAsStateWithLifecycle()
    val serverLyrics by viewModel.serverLyrics.collectAsStateWithLifecycle()
    val lyricsFinder by viewModel.lyricsFinder.collectAsStateWithLifecycle()
    val finderActions = remember(viewModel) {
        LyricsFinderActions(viewModel::findLyrics, viewModel::showFoundLyrics, viewModel::uploadFoundLyrics, viewModel::closeLyricsFinder)
    }
    val canUploadLyrics by viewModel.canUploadLyrics.collectAsStateWithLifecycle()
    val translation by viewModel.translation.collectAsStateWithLifecycle()
    val pendingOffsetSave by viewModel.pendingOffsetSaveContent.collectAsStateWithLifecycle()
    val offsetSaveMessage by viewModel.offsetSaveMessage.collectAsStateWithLifecycle()

    var showQueue by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showLyricsPane by rememberSaveable { mutableStateOf(false) }
    var isLyricsMaximized by rememberSaveable { mutableStateOf(false) }

    val progressEffect by viewModel.progressEffect.collectAsStateWithLifecycle()

    val track = playback.currentTrack
    val frameColor = rememberCoverSecondaryColor(track?.albumArtUri)

    BackHandler(enabled = showLyricsPane) { if (isLyricsMaximized) isLyricsMaximized = false else showLyricsPane = false }

    LaunchedEffect(showLyricsPane, track?.id) {
        if (showLyricsPane) {
            viewModel.reloadCurrentLyrics()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // The cover fills the screen, under a flat scrim that keeps the text readable
        AsyncImage(
            model = track?.albumArtUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.76f))
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (!isLyricsMaximized) TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.now_playing).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        sleepTimerLabel(sleepTimer)?.let { label ->
                            Text(
                                text = stringResource(R.string.timer_remaining, label).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalXpiderTokens.current.signal
                            )
                        }
                    }
                },
                actions = {
                    // Only in the server: one that is also on the phone plays from there
                    if (track != null && track.isRemote && track.isStreamed) {
                        IconButton(onClick = { onDownloadSong(track) }) {
                            Icon(Icons.Outlined.DownloadForOffline, contentDescription = stringResource(R.string.download_song))
                        }
                    }
                    // Lyrics are saved next to the file
                    if (track != null && !track.isRemote) {
                        IconButton(onClick = { onOpenLyricsEditor(track.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_lyrics))
                        }
                        IconButton(onClick = { onOpenLyricsSearch(track.id) }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.download_lyrics))
                        }
                    }
                    IconButton(onClick = { showLyricsPane = !showLyricsPane }) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = stringResource(R.string.lyrics),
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
                .padding(innerPadding)
                .padding(horizontal = if (isLyricsMaximized) 8.dp else 24.dp, vertical = if (isLyricsMaximized) 4.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (track == null) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.nothing_playing), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@Scaffold
            }

            FlipCard(
                flipped = showLyricsPane,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = if (isLyricsMaximized) 0.dp else 16.dp),
                front = {
                    CoverArt(
                        albumArtUri = track.albumArtUri,
                        frameColor = frameColor,
                        onClick = { showLyricsPane = true }
                    )
                },
                back = {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (isLyricsMaximized) {
                                IconButton(onClick = viewModel.playerController::playPause) {
                                    Icon(
                                        imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = stringResource(if (playback.isPlaying) R.string.pause else R.string.play)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    SongTitle(track, MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                TextButton(onClick = { showLyricsPane = false }) {
                                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.show_cover).uppercase())
                                }
                                Spacer(Modifier.weight(1f))
                            }
                            if (activeLyrics != null) {
                                // Those of a song that is on the phone and also in the server
                                if (canUploadLyrics && !track.isRemote && track.isInJellyfin && track.lyricsStatus.hasAnyLyrics) {
                                    IconButton(onClick = { onUploadLyrics(track) }) {
                                        Icon(Icons.Outlined.CloudUpload, contentDescription = stringResource(R.string.lyrics_upload_action))
                                    }
                                }
                                val isTranslating = translation != LyricsTranslation.Off
                                IconButton(onClick = viewModel::toggleTranslation) {
                                    Icon(
                                        Icons.Outlined.Translate,
                                        contentDescription = stringResource(
                                            if (isTranslating) R.string.translation_hide else R.string.translate_to_spanish
                                        ),
                                        tint = if (isTranslating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (activeLyrics != null || isLyricsMaximized) {
                                IconButton(onClick = { isLyricsMaximized = !isLyricsMaximized }) {
                                    Icon(
                                        imageVector = if (isLyricsMaximized) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                        contentDescription = stringResource(if (isLyricsMaximized) R.string.lyrics_minimize else R.string.lyrics_maximize)
                                    )
                                }
                            }
                        }
                        translationStatus(translation)?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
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
                            serverLyrics = serverLyrics,
                            finder = lyricsFinder,
                            finderActions = finderActions,
                            onRetry = viewModel::reloadCurrentLyrics,
                            positionMs = viewModel.playerController.positionMs,
                            onSeekTo = viewModel.playerController::seekTo,
                            onOpenSearch = { onOpenLyricsSearch(track.id) },
                            onOpenBrowser = { onOpenLyricsBrowser(track.id) },
                            onOpenEditor = { onOpenLyricsEditor(track.id) },
                            onSaveAdjustedLyrics = viewModel::requestSaveOffsetLyrics,
                            canUpload = canUploadLyrics,
                            isLarge = isLyricsMaximized,
                            translation = (translation as? LyricsTranslation.Ready)?.takeIf { it.lyrics === activeLyrics }?.lines,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            )

            if (isLyricsMaximized) return@Scaffold

            // Track info + badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} · ${track.album}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        FormatBadge(format = track.format)
                        if (!track.isRemote) LyricsStatusBadge(status = track.lyricsStatus)
                        JellyfinBadge(track)
                    }
                }
                IconButton(onClick = { viewModel.toggleFavorite(track) }) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = stringResource(R.string.favorite),
                        tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            PlaybackProgressBar(
                trackId = track.id,
                positionMs = viewModel.playerController.positionMs,
                durationMs = playback.durationMs,
                isPlaying = playback.isPlaying,
                effect = progressEffect,
                onSeekTo = viewModel.playerController::seekTo
            )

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
                        contentDescription = stringResource(R.string.shuffle),
                        tint = if (playback.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = viewModel.playerController::skipPrevious, enabled = playback.hasPrevious) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.previous), modifier = Modifier.size(36.dp))
                }
                FilledIconButton(
                    onClick = viewModel.playerController::playPause,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playback.isPlaying) stringResource(R.string.pause) else stringResource(R.string.play),
                        modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(onClick = viewModel.playerController::skipNext, enabled = playback.hasNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.next), modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = viewModel.playerController::cycleRepeatMode) {
                    Icon(
                        imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = stringResource(R.string.repeat),
                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom utility row: Queue, Sleep timer, Equalizer, Track info, Options
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(R.string.queue))
                }
                IconButton(onClick = { if (sleepTimer.isActive) onOpenSleep() else showSleepTimer = true }) {
                    Icon(
                        Icons.Outlined.Bedtime,
                        contentDescription = stringResource(R.string.sleep_timer),
                        tint = if (sleepTimer.isActive) LocalXpiderTokens.current.signal else LocalContentColor.current
                    )
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Default.Equalizer, contentDescription = stringResource(R.string.nav_equalizer))
                }
                IconButton(onClick = { onOpenTrackInfo(track.id) }) {
                    Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.track_info))
                }
                IconButton(onClick = { showOptions = true }) {
                    Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.progress_effect))
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(
            queue = playback.queue,
            playOrder = playback.playOrder,
            isShuffled = playback.shuffleEnabled,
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

    if (showSleepTimer) {
        SleepTimerSheet(
            manager = viewModel.sleepTimerManager,
            onStarted = {
                showSleepTimer = false
                onOpenSleep()
            },
            onDismiss = { showSleepTimer = false }
        )
    }

    if (showOptions) {
        PlayerOptionsSheet(
            effect = progressEffect,
            isPlaying = playback.isPlaying,
            onSelectEffect = viewModel::setProgressEffect,
            onDismiss = { showOptions = false }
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

@Composable
private fun translationStatus(translation: LyricsTranslation): String? = when (translation) {
    LyricsTranslation.Off -> null
    is LyricsTranslation.Working ->
        stringResource(if (translation.isDownloading) R.string.translation_downloading else R.string.translation_working)
    is LyricsTranslation.Ready -> stringResource(R.string.translation_credit)
    LyricsTranslation.AlreadySpanish -> stringResource(R.string.translation_already_spanish)
    LyricsTranslation.NotEnglish -> stringResource(R.string.translation_not_english)
    LyricsTranslation.Failed -> stringResource(R.string.translation_failed)
}

/** Turns around its vertical axis; only the side that faces the user exists at any moment. */
@Composable
private fun FlipCard(
    flipped: Boolean,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "coverFlip"
    )
    val showsBack by remember { derivedStateOf { rotation > 90f } }
    Box(
        modifier = modifier.graphicsLayer {
            // The back starts mirrored, so it is turned the other half to be readable
            rotationY = if (rotation > 90f) rotation - 180f else rotation
            cameraDistance = 16f * density
        }
    ) {
        if (showsBack) back() else front()
    }
}

/** The largest framed square that fits, centered between the bar above and the title below. */
@Composable
private fun CoverArt(albumArtUri: String?, frameColor: Color, onClick: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(minOf(maxWidth, maxHeight))
                .clip(RoundedCornerShape(16.dp))
                .background(frameColor)
                .clickable(onClickLabel = stringResource(R.string.show_lyrics), onClick = onClick)
                .padding(6.dp)
        ) {
            TrackArtwork(
                uri = albumArtUri,
                size = 300.dp,
                cornerRadius = 10.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** The secondary color of the cover, whatever the theme; a neutral one until it is known. */
@Composable
private fun rememberCoverSecondaryColor(albumArtUri: String?): Color {
    val context = LocalContext.current.applicationContext
    val fallback = MaterialTheme.colorScheme.outline
    val extracted by produceState<Color?>(initialValue = null, albumArtUri) {
        value = AlbumArtPaletteExtractor.extract(context, albumArtUri)?.secondary?.visibleAsFrame()
    }
    val color by animateColorAsState(extracted ?: fallback, tween(300), label = "coverFrame")
    return color
}

/** Same hue, but never so dark or so light that the frame blends into the background. */
private fun Color.visibleAsFrame(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtMost(0.4f)
    hsl[2] = hsl[2].coerceIn(0.42f, 0.66f)
    return Color(ColorUtils.HSLToColor(hsl))
}
