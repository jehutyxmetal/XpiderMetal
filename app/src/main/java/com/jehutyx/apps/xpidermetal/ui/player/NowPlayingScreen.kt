package com.jehutyx.apps.xpidermetal.ui.player

import com.jehutyx.apps.xpidermetal.player.AudioSpectrum
import com.jehutyx.apps.xpidermetal.core.model.CoverLook
import com.jehutyx.apps.xpidermetal.ui.components.OtherLyricsBadge
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.ui.lyrics.LrcFiles
import com.jehutyx.apps.xpidermetal.ui.lyrics.rememberLrcPicker
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.CenterAlignedTopAppBar
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.forSong
import com.jehutyx.apps.xpidermetal.ui.vis.VisButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.BackgroundEffect
import com.jehutyx.apps.xpidermetal.core.model.BackgroundSettings
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.model.VisualizerSettings
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.ui.components.FormatBadge
import com.jehutyx.apps.xpidermetal.ui.components.JellyfinBadge
import com.jehutyx.apps.xpidermetal.ui.web.LocalWebPages
import com.jehutyx.apps.xpidermetal.ui.components.LyricsStatusBadge
import com.jehutyx.apps.xpidermetal.ui.components.SleepTimerSheet
import com.jehutyx.apps.xpidermetal.ui.components.SongTitle
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.components.sleepTimerLabel
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsCorner
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsStyleSheet
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsSavingDialogs
import com.jehutyx.apps.xpidermetal.ui.lyrics.SyncedLyricsViewer
import com.jehutyx.apps.xpidermetal.ui.skin.playColor
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.NothingDarkScheme
import com.jehutyx.apps.xpidermetal.ui.vis.VisCommentDialog
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: NowPlayingViewModel,
    songImages: SongImagesViewModel,
    onOpenLyricsSearch: (Long) -> Unit,
    onOpenLyricsEditor: (Long) -> Unit,
    onOpenTrackInfo: (Long) -> Unit,
    onOpenSleep: () -> Unit,
    onOpenSleepHistory: () -> Unit,
    onUploadLyrics: (Track) -> Unit,
    onDownloadSong: (Track) -> Unit,
    onOpenGame: (Track) -> Unit,
    onRequestAddSafFolder: () -> Unit,
    /** Set when coming back from saving lyrics somewhere else. */
    savedLyricsMessage: String? = null,
    onSavedLyricsShown: () -> Unit = {}
) {
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val isMix by viewModel.mixMode.isOn.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerManager.state.collectAsStateWithLifecycle()
    val activeLyrics by viewModel.activeLyrics.collectAsStateWithLifecycle()
    val isDownloadingLyrics by viewModel.isDownloadingLyrics.collectAsStateWithLifecycle()
    val serverLyrics by viewModel.serverLyrics.collectAsStateWithLifecycle()
    val canUploadLyrics by viewModel.canUploadLyrics.collectAsStateWithLifecycle()
    val translation by viewModel.translation.collectAsStateWithLifecycle()
    val lyricsSaving by viewModel.saving.collectAsStateWithLifecycle()
    val lyricsMessage by viewModel.lyricsMessage.collectAsStateWithLifecycle()

    var queueView by remember { mutableStateOf<QueueView?>(null) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showLyricsFont by remember { mutableStateOf(false) }
    val lyricsFont by viewModel.lyricsFont.collectAsStateWithLifecycle()
    val lyricsIcons by viewModel.lyricsIcons.collectAsStateWithLifecycle()
    var showLyricsPane by rememberSaveable { mutableStateOf(false) }
    var isLyricsMaximized by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val openPage = LocalWebPages.current
    var lyricsToDelete by remember { mutableStateOf<Track?>(null) }
    var songToComment by remember { mutableStateOf<Track?>(null) }

    val background by viewModel.background.collectAsStateWithLifecycle()
    val coverLook by viewModel.coverLook.collectAsStateWithLifecycle()
    val visualizer by viewModel.visualizer.collectAsStateWithLifecycle()
    val progressEffect by viewModel.progressEffect.collectAsStateWithLifecycle()

    val bandcampPage by viewModel.bandcampPage.collectAsStateWithLifecycle()
    val isAutoEq by viewModel.isAutoEq.collectAsStateWithLifecycle()
    val autoEqCurve by viewModel.autoEqCurve.collectAsStateWithLifecycle()

    val track = playback.currentTrack
    val scope = rememberCoroutineScope()
    var lyricsToReplace by remember { mutableStateOf<Pair<Track, List<LrcLine>>?>(null) }
    val lyricsPicker = rememberLrcPicker { lines ->
        // Another song may have begun while the file was chosen
        viewModel.lyricsFileTarget?.let { song ->
            if (activeLyrics == null && song.id == track?.id) viewModel.loadLyricsFile(song, lines) else lyricsToReplace = song to lines
        }
    }
    val pickLyrics = {
        viewModel.lyricsFileTarget = track
        lyricsPicker()
    }
    // New lyrics are loaded once the times are saved, and that closes it
    var showTiming by remember(track?.id, activeLyrics?.rawText) { mutableStateOf(false) }

    // Each time that it comes to the screen, also when the player was closed from its notification while it was not seen.
    // One that is closed in front of the user stays closed. In the floating window it is only paused, so its start would not do
    val isReady by viewModel.playerController.isReady.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        if (viewModel.playerController.state.value.currentTrack == null) viewModel.playerController.showLast()
        onPauseOrDispose {}
    }

    BackHandler(enabled = showLyricsPane) { if (isLyricsMaximized) isLyricsMaximized = false else showLyricsPane = false }

    LaunchedEffect(savedLyricsMessage) {
        if (savedLyricsMessage != null) {
            showLyricsPane = true
            viewModel.onLyricsSaved(savedLyricsMessage)
            onSavedLyricsShown()
        }
    }

    DisposableEffect(showLyricsPane) {
        viewModel.setShowingLyrics(showLyricsPane)
        onDispose { viewModel.setShowingLyrics(false) }
    }

    LaunchedEffect(showLyricsPane, track?.id) {
        if (showLyricsPane) {
            viewModel.reloadCurrentLyrics()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(LocalXpiderTokens.current.screen)) {
        background?.let { PlayerBackground(track?.albumArtUri, it) }
    }

    // The solid color is always dark, also in a light theme
    val needsLightText = background?.effect == BackgroundEffect.COLOR && MaterialTheme.colorScheme.background.luminance() > 0.5f
    if (needsLightText) LightSystemBarIcons()
    MaterialTheme(if (needsLightText) NothingDarkScheme else MaterialTheme.colorScheme) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                if (!isLyricsMaximized) CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    title = {
                        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.now_playing).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isMix && track != null) {
                                Text(
                                    text = stringResource(R.string.mix_on).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (isAutoEq && track != null) {
                                Text(
                                    text = listOfNotNull(stringResource(R.string.auto_eq_short), autoEqCurve?.genre)
                                        .joinToString(" · ").uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            sleepTimerLabel(sleepTimer)?.let { label ->
                                Text(
                                    text = stringResource(R.string.timer_remaining, label).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalXpiderTokens.current.signal
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = if (isLyricsMaximized) 8.dp else 24.dp, vertical = if (isLyricsMaximized) 4.dp else 0.dp)
                    .padding(bottom = if (isLyricsMaximized) 0.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (track == null) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        // Until the player answers it is not known
                        if (isReady) Text(stringResource(R.string.nothing_playing), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else CircularProgressIndicator()
                    }
                    return@Scaffold
                }

                // Under the title of the window
                if (!isLyricsMaximized) Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { queueView = QueueView.LIST }) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(R.string.queue))
                    }
                    IconButton(onClick = { queueView = QueueView.SEARCH }) {
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.queue_search))
                    }
                    IconButton(onClick = { if (sleepTimer.isActive) onOpenSleep() else showSleepTimer = true }) {
                        Icon(
                            Icons.Outlined.Bedtime,
                            contentDescription = stringResource(R.string.sleep_timer),
                            tint = if (sleepTimer.isActive) LocalXpiderTokens.current.signal else LocalContentColor.current
                        )
                    }
                    IconToggleButton(checked = isAutoEq, onCheckedChange = viewModel::setAutoEq) {
                        Icon(
                            Icons.Default.Equalizer,
                            contentDescription = stringResource(R.string.auto_eq),
                            tint = if (isAutoEq) LocalXpiderTokens.current.signal else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    PlayerMenu { close ->
                        SongImageItems(track, activeLyrics, songImages, close)
                        // Only in the server: one that is also on the phone plays from there
                        if (track.isRemote && track.isStreamed) {
                            PlayerMenuItem(Icons.Outlined.DownloadForOffline, R.string.download_song) {
                                close()
                                onDownloadSong(track)
                            }
                        }
                        PlayerMenuItem(Icons.Outlined.SportsEsports, R.string.trve_hero_play) {
                            close()
                            onOpenGame(track)
                        }
                        PlayerMenuItem(Icons.Outlined.Tune, R.string.player_options) {
                            close()
                            showOptions = true
                        }
                    }
                }

                val visIds by viewModel.visIds.collectAsStateWithLifecycle()
                val visComments by viewModel.visComments.collectAsStateWithLifecycle()
                // Shared by both sides, so that it goes on while the card turns
                val frameStyle = visualizer?.frame ?: FrameStyle.PLAIN
                val frame = rememberCoverFrame(
                    track.albumArtUri, viewModel.spectrum, playback.isPlaying, frameStyle, isShown = !isLyricsMaximized
                )
                FlipCard(
                    flipped = showLyricsPane,
                    onFlip = {
                        // The cover needs the controls that the big lyrics hide
                        isLyricsMaximized = false
                        showLyricsPane = !showLyricsPane
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = if (isLyricsMaximized) 0.dp else 16.dp),
                    front = {
                        CoverArt(
                            albumArtUri = track.albumArtUri,
                            look = coverLook ?: CoverLook(),
                            isMoving = playback.isPlaying && !showLyricsPane,
                            spectrum = viewModel.spectrum,
                            frame = frame,
                            frameStyle = frameStyle,
                            onClick = { showLyricsPane = true }
                        ) {
                            visualizer?.takeIf { it.isEnabled }?.let {
                                // Above the buttons
                                CoverVisualizer(viewModel.spectrum, it, playback.isPlaying, Modifier.matchParentSize().padding(bottom = 48.dp))
                            }
                            CoverButtons(
                                isVis = visIds?.contains(track.id) == true,
                                isFavorite = track.isFavorite,
                                hasComment = track.id in visComments,
                                onToggleVis = { viewModel.toggleVis(track) },
                                onComment = { songToComment = track },
                                onToggleFavorite = { viewModel.toggleFavorite(track) },
                                onOpenInfo = { onOpenTrackInfo(track.id) },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    },
                    back = {
                        val readyTranslation = (translation as? LyricsTranslation.Ready)?.takeIf { it.lyrics === activeLyrics }
                        SyncedLyricsViewer(
                            track = track,
                            parsedLyrics = activeLyrics,
                            serverLyrics = serverLyrics,
                            onRetry = viewModel::reloadCurrentLyrics,
                            isDownloading = isDownloadingLyrics,
                            onDownload = { viewModel.downloadLyrics(track) },
                            positionMs = viewModel.playerController.positionMs,
                            exactPositionMs = viewModel.playerController::currentPositionMs,
                            onSeekTo = viewModel.playerController::seekTo,
                            onOpenSearch = { onOpenLyricsSearch(track.id) },
                            onOpenEditor = { onOpenLyricsEditor(track.id) },
                            onLoadFile = pickLyrics,
                            isTimingShown = showTiming,
                            onCloseTiming = { showTiming = false },
                            onSaveTiming = viewModel::saveTiming,
                            canUpload = canUploadLyrics,
                            isLarge = isLyricsMaximized,
                            font = lyricsFont,
                            icons = lyricsIcons,
                            translation = readyTranslation?.lines,
                            translatedTitle = readyTranslation?.title,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isLyricsMaximized) Modifier else Modifier
                                        .drawBehind {
                                            drawHollowFrame(frame, frameStyle, frameStyle.width.toPx(), LyricsCorner.toPx())
                                        }
                                        .padding(frameStyle.width)
                                )
                        ) {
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
                                val isTranslating = translation != LyricsTranslation.Off
                                IconButton(onClick = viewModel::toggleTranslation, enabled = activeLyrics != null) {
                                    Icon(
                                        Icons.Outlined.Translate,
                                        contentDescription = stringResource(
                                            if (isTranslating) R.string.translation_hide else R.string.translate_to_spanish
                                        ),
                                        tint = if (isTranslating && activeLyrics != null) MaterialTheme.colorScheme.primary else LocalContentColor.current
                                    )
                                }
                                IconButton(onClick = { isLyricsMaximized = !isLyricsMaximized }) {
                                    Icon(
                                        imageVector = if (isLyricsMaximized) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                        contentDescription = stringResource(if (isLyricsMaximized) R.string.lyrics_minimize else R.string.lyrics_maximize)
                                    )
                                }
                                val lyrics = activeLyrics
                                // Lyrics are saved next to the file
                                val canSave = !track.isRemote
                                LyricsMenu(
                                    onSearch = { onOpenLyricsSearch(track.id) }.takeIf { canSave },
                                    onEdit = { onOpenLyricsEditor(track.id) }.takeIf { canSave },
                                    onAdjustTiming = { showTiming = true }.takeIf { canSave && lyrics?.isSynced == true },
                                    onChooseFont = { showLyricsFont = true },
                                    onShare = lyrics?.let { { LyricsShare.share(context, track, it) } },
                                    // Without times it would only be a text with another name
                                    onShareFile = lyrics?.takeIf { it.isSynced }?.let { { scope.launch { LrcFiles.share(context, track, it) } } },
                                    onLoadFile = pickLyrics.takeIf { canSave },
                                    onCopy = lyrics?.let { { clipboard.setText(AnnotatedString(LyricsShare.textOf(track, it))) } },
                                    // Those of a song that is on the phone and also in the server
                                    onUpload = { onUploadLyrics(track) }.takeIf {
                                        lyrics != null && canUploadLyrics && canSave && track.isInJellyfin && track.lyricsStatus.hasAnyLyrics
                                    },
                                    onDelete = { lyricsToDelete = track }.takeIf {
                                        lyrics != null && canSave && lyrics.source != LyricsSourceType.JELLYFIN
                                    }
                                )
                            }
                            OtherLyricsBadge(track.id, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { onOpenLyricsSearch(track.id) }
                            translationStatus(translation)?.let { status ->
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                                )
                            }
                            lyricsMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                                )
                            }
                        }
                    }
                )

                if (isLyricsMaximized) return@Scaffold

                // Track info + badges
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium.forSong(),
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
                        OtherLyricsBadge(track.id) { onOpenLyricsSearch(track.id) }
                        JellyfinBadge(track)
                        bandcampPage?.let { page ->
                            IconButton(onClick = { openPage(page) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_bandcamp),
                                    contentDescription = stringResource(R.string.band_open_bandcamp),
                                    tint = Color.Unspecified
                                )
                            }
                        }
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
                            .clip(CircleShape),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = playColor(), contentColor = MaterialTheme.colorScheme.onPrimary)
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
            }
        }
    }

    queueView?.let { view ->
        QueueSheet(
            startsSearching = view == QueueView.SEARCH,
            queue = playback.queue,
            playOrder = playback.playOrder,
            isShuffled = playback.shuffleEnabled,
            currentIndex = playback.currentIndex,
            onDismiss = { queueView = null },
            onSelectIndex = {
                viewModel.playerController.playQueueIndex(it)
                queueView = null
            },
            onMoveItem = viewModel.playerController::moveQueueItem,
            onRemoveItem = viewModel.playerController::removeQueueItem
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            onStarted = {
                showSleepTimer = false
                onOpenSleep()
            },
            onOpenHistory = {
                showSleepTimer = false
                onOpenSleepHistory()
            },
            onDismiss = { showSleepTimer = false }
        )
    }

    if (showOptions) {
        PlayerOptionsSheet(
            isMix = isMix,
            onChangeMix = viewModel.mixMode::set,
            effect = progressEffect,
            isPlaying = playback.isPlaying,
            onSelectEffect = viewModel::setProgressEffect,
            visualizer = visualizer ?: VisualizerSettings(),
            onChangeVisualizer = viewModel::setVisualizer,
            albumArtUri = track?.albumArtUri,
            look = coverLook ?: CoverLook(),
            onChangeLook = viewModel::setCoverLook,
            background = background ?: BackgroundSettings(),
            onChangeBackground = viewModel::setBackground,
            onDismiss = { showOptions = false }
        )
    }

    if (showLyricsFont) {
        // In the song's own words, where there are any
        val sample = activeLyrics?.lines?.firstOrNull { LyricsCues.of(it.text) == LyricsCue.VOICE }?.text
        LyricsStyleSheet(
            font = lyricsFont,
            icons = lyricsIcons,
            sample = sample ?: stringResource(R.string.lyrics_font_sample),
            onFont = viewModel::setLyricsFont,
            onIcons = viewModel::setLyricsIcons,
            onDismiss = { showLyricsFont = false }
        )
    }

    songToComment?.let { song ->
        VisCommentDialog(
            track = song,
            comment = viewModel.visComments.collectAsStateWithLifecycle().value[song.id].orEmpty(),
            onSave = {
                songToComment = null
                viewModel.comment(song, it)
            },
            onDismiss = { songToComment = null }
        )
    }

    lyricsToDelete?.let { song ->
        AlertDialog(
            onDismissRequest = { lyricsToDelete = null },
            title = { Text(stringResource(R.string.lyrics_delete_title)) },
            text = { Text(stringResource(R.string.lyrics_delete_desc, song.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        lyricsToDelete = null
                        viewModel.deleteLyrics(song)
                    }
                ) { Text(stringResource(R.string.delete).uppercase(), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { lyricsToDelete = null }) { Text(stringResource(R.string.cancel).uppercase()) }
            }
        )
    }

    lyricsToReplace?.let { (song, lines) ->
        AlertDialog(
            onDismissRequest = { lyricsToReplace = null },
            title = { Text(stringResource(R.string.lyrics_replace_title)) },
            text = { Text(stringResource(R.string.lyrics_replace_desc, song.title)) },
            confirmButton = {
                TextButton(onClick = {
                    lyricsToReplace = null
                    viewModel.loadLyricsFile(song, lines)
                }) { Text(stringResource(R.string.lyrics_replace)) }
            },
            dismissButton = { TextButton(onClick = { lyricsToReplace = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    SongImageScreens(track?.id, songImages)

    LyricsSavingDialogs(lyricsSaving, track?.title.orEmpty(), onAllowFolder = onRequestAddSafFolder, onCancel = viewModel::cancelSaving)
}

private enum class QueueView { LIST, SEARCH }

/** What is done with a song now and then, in words. */
@Composable
private fun PlayerMenu(items: @Composable (close: () -> Unit) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) { items { isOpen = false } }
    }
}

@Composable
internal fun PlayerMenuItem(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(stringResource(label)) },
    leadingIcon = { Icon(icon, contentDescription = null) },
    onClick = onClick
)

/** All that is done with the lyrics now and then, in words. What is null doesn't apply to them. */
@Composable
private fun LyricsMenu(
    onSearch: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    onAdjustTiming: (() -> Unit)?,
    onChooseFont: () -> Unit,
    onShare: (() -> Unit)?,
    onShareFile: (() -> Unit)?,
    onLoadFile: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    onUpload: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.lyrics_options))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            listOf(
                R.string.lyrics_adjust_timing to onAdjustTiming,
                R.string.lyrics_edit_or_sync to onEdit,
                R.string.lyrics_search_other to onSearch,
                R.string.lyrics_style to onChooseFont,
                R.string.lyrics_share to onShare,
                R.string.lyrics_share_lrc to onShareFile,
                R.string.lyrics_load_lrc to onLoadFile,
                R.string.lyrics_copy to onCopy,
                R.string.lyrics_upload_action to onUpload,
                R.string.lyrics_delete to onDelete
            ).forEach { (label, action) ->
                if (action != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(label),
                                color = if (label == R.string.lyrics_delete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            isOpen = false
                            action()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun translationStatus(translation: LyricsTranslation): String? = when (translation) {
    LyricsTranslation.Off -> null
    is LyricsTranslation.Working ->
        stringResource(if (translation.isDownloading) R.string.translation_downloading else R.string.translation_working)
    is LyricsTranslation.Ready -> translation.from
        ?.let { stringResource(R.string.translation_credit_from, languageName(it)) }
        ?: stringResource(R.string.translation_credit)
    LyricsTranslation.AlreadySpanish -> stringResource(R.string.translation_already_spanish)
    is LyricsTranslation.NotSupported -> stringResource(R.string.translation_not_supported, languageName(translation.language))
    LyricsTranslation.NeedsDownload -> stringResource(R.string.translation_needs_download)
    LyricsTranslation.Failed -> stringResource(R.string.translation_failed)
}

@Composable
private fun languageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(LocalConfiguration.current.locales[0])

/** Turns around its vertical axis, also with the finger; only the side that faces the user exists at any moment. */
@Composable
private fun FlipCard(
    flipped: Boolean,
    onFlip: () -> Unit,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val turn = tween<Float>(durationMillis = 400, easing = FastOutSlowInEasing)
    val rotation = remember { Animatable(if (flipped) 180f else 0f) }
    val showsBack by remember { derivedStateOf { cos(Math.toRadians(rotation.value.toDouble())) < 0 } }
    var width by remember { mutableIntStateOf(1) }
    var dragStart by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(flipped) {
        rotation.animateTo(restingAngle(rotation.value, flipped), turn)
        rotation.snapTo(if (flipped) 180f else 0f)
    }
    Box(
        modifier = modifier
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .draggable(
                state = rememberDraggableState { delta ->
                    scope.launch {
                        rotation.snapTo((rotation.value + delta / width * 180f).coerceIn(dragStart - 170f, dragStart + 170f))
                    }
                },
                orientation = Orientation.Horizontal,
                onDragStarted = { dragStart = restingAngle(rotation.value, flipped) },
                onDragStopped = { velocity ->
                    val turned = rotation.value - dragStart
                    val isFlick = abs(velocity) > width && velocity * turned > 0
                    if (abs(turned) > 60f || isFlick) onFlip() else rotation.animateTo(dragStart, turn)
                }
            )
            .graphicsLayer {
                // The back starts mirrored, so it is turned the other half to be readable
                rotationY = if (showsBack) rotation.value - 180f else rotation.value
                cameraDistance = 16f * density
            }
    ) {
        if (showsBack) back() else front()
    }
}

/** The nearest angle that shows the wanted side: the front at 0 and each full turn, and the back half a turn away. */
internal fun restingAngle(rotation: Float, flipped: Boolean): Float {
    val side = if (flipped) 180f else 0f
    return ((rotation - side) / 360f).roundToInt() * 360f + side
}

/** On the lower edge of the cover. White over a shadow, whatever the theme is, because the cover can have any color. */
@Composable
private fun CoverButtons(
    isVis: Boolean,
    /** Whether the user wrote what the song means to them. */
    hasComment: Boolean,
    isFavorite: Boolean,
    onToggleVis: () -> Unit,
    onComment: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(top = 24.dp, bottom = 4.dp)
        ) {
            VisButton(isVis, onToggleVis)
            if (isVis) {
                IconButton(onClick = onComment) {
                    Icon(
                        imageVector = if (hasComment) Icons.AutoMirrored.Outlined.Comment else Icons.Outlined.AddComment,
                        contentDescription = stringResource(R.string.vis_comment)
                    )
                }
            }
            LikeButton(isFavorite, onToggleFavorite)
            IconButton(onClick = onOpenInfo) { Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.track_info)) }
        }
    }
}

/** The largest framed square that fits, centered between the bar above and the title below. */
@Composable
private fun CoverArt(
    albumArtUri: String?,
    look: CoverLook,
    isMoving: Boolean,
    spectrum: AudioSpectrum,
    frame: CoverFrame,
    frameStyle: FrameStyle,
    onClick: () -> Unit,
    overlay: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(minOf(maxWidth, maxHeight))
                .drawBehind { drawCoverFrame(frame, frameStyle, frameStyle.width.toPx(), corner = 10.dp.toPx()) }
                .padding(frameStyle.width)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = stringResource(R.string.show_lyrics), onClick = onClick)
        ) {
            MovingCover(look.motion, isMoving, Modifier.fillMaxSize(), spectrum) {
                TrackArtwork(
                    uri = albumArtUri,
                    size = 300.dp,
                    cornerRadius = 0.dp,
                    // Scanned covers often have a thin dark edge, which looked like a gap next to the frame
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.03f),
                    effect = look.effect
                )
            }
            overlay()
        }
    }
}
