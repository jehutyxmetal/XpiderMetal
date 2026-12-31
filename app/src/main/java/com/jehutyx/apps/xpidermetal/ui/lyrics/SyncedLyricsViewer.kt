package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcons
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.ui.player.ServerLyricsState
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

internal val LyricsCorner = 16.dp

/**
 * Interactive karaoke lyrics viewer for NowPlayingScreen:
 * - Auto-scroll centering the active line (pauses briefly when user manually scrolls)
 * - Word-by-word Enhanced LRC (`<mm:ss.xx>`) highlighting
 * - Tap any synced line to seek directly to that timestamp
 * - The timing of all the lines can be adjusted while listening
 */
@Composable
fun SyncedLyricsViewer(
    track: Track,
    parsedLyrics: ParsedLyrics?,
    serverLyrics: ServerLyricsState,
    onRetry: () -> Unit,
    /** They are being looked for in the background. */
    isDownloading: Boolean,
    onDownload: () -> Unit,
    positionMs: StateFlow<Long>,
    /** Not limited to how often [positionMs] changes. */
    exactPositionMs: () -> Long,
    onSeekTo: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenEditor: () -> Unit,
    onLoadFile: () -> Unit,
    isTimingShown: Boolean,
    onCloseTiming: () -> Unit,
    onSaveTiming: (String) -> Unit,
    /** Whether lyrics found for a song that is only in Jellyfin can be sent there. */
    canUpload: Boolean,
    /** One for each line, or null when they are not wanted. */
    translation: List<String>?,
    /** The name of the song, also when it has a translation. */
    translatedTitle: String?,
    /** For reading them from farther away, when they have the whole screen. */
    isLarge: Boolean = false,
    font: LyricsFont = LyricsFont.GROTESK,
    icons: LyricsIcons = LyricsIcons(),
    modifier: Modifier = Modifier,
    /** Always in sight above the lyrics, which move under it. */
    header: @Composable ColumnScope.() -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(LyricsCorner),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = modifier.fillMaxSize()
    ) {
        Column {
            header()
            Box(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLyricsIcons provides icons) { LyricsContent(
                    track, parsedLyrics, serverLyrics, onRetry, isDownloading, onDownload, positionMs, exactPositionMs, onSeekTo,
                    onOpenSearch, onOpenEditor, onLoadFile, isTimingShown, onCloseTiming, onSaveTiming, canUpload, translation, translatedTitle,
                    isLarge, font
                ) }
            }
        }
    }
}

@Composable
private fun LyricsContent(
    track: Track,
    parsedLyrics: ParsedLyrics?,
    serverLyrics: ServerLyricsState,
    onRetry: () -> Unit,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    positionMs: StateFlow<Long>,
    exactPositionMs: () -> Long,
    onSeekTo: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenEditor: () -> Unit,
    onLoadFile: () -> Unit,
    isTimingShown: Boolean,
    onCloseTiming: () -> Unit,
    onSaveTiming: (String) -> Unit,
    canUpload: Boolean,
    translation: List<String>?,
    translatedTitle: String?,
    isLarge: Boolean,
    font: LyricsFont
) {
    if (parsedLyrics == null || parsedLyrics.lines.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(
                        when {
                            isDownloading -> R.string.lyrics_downloading
                            serverLyrics == ServerLyricsState.LOADING -> R.string.lyrics_remote_loading
                            serverLyrics == ServerLyricsState.FAILED -> R.string.lyrics_remote_failed
                            track.isRemote -> R.string.no_lyrics_remote
                            else -> R.string.no_lyrics_yet
                        }
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isDownloading) {
                    LinearProgressIndicator()
                    return@Column
                }
                if (serverLyrics == ServerLyricsState.FAILED) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                }
                if (track.isRemote) {
                    // There is no file to save them next to, so they go to the server or nowhere
                    if (serverLyrics != ServerLyricsState.NONE) return@Column
                    if (!canUpload) {
                        Text(
                            text = stringResource(R.string.lyrics_upload_not_allowed),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        return@Column
                    }
                }
                if (track.isRemote) {
                    Button(onClick = onOpenSearch) { Text(stringResource(R.string.lyrics_search_short).uppercase()) }
                } else {
                    Button(onClick = onDownload) { Text(stringResource(R.string.lyrics_download).uppercase()) }
                    OutlinedButton(onClick = onOpenSearch) { Text(stringResource(R.string.lyrics_search_short).uppercase()) }
                }
                // The editor saves next to the file
                if (!track.isRemote) {
                    TextButton(onClick = onOpenEditor) { Text(stringResource(R.string.write_lyrics_manually).uppercase()) }
                    TextButton(onClick = onLoadFile) { Text(stringResource(R.string.lyrics_load_lrc).uppercase()) }
                }
            }
        }
        return
    }

    // Track live offset adjustments independently per track + lyrics content
    var liveOffsetMs by remember(track.id, parsedLyrics.rawText) { mutableLongStateOf(0L) }

    val effectiveLines = remember(parsedLyrics.lines, liveOffsetMs) {
        if (liveOffsetMs == 0L) parsedLyrics.lines else LrcParser.shiftOffset(parsedLyrics.lines, liveOffsetMs)
    }

    // Derived, so that a position tick only recomposes when the line actually changes
    val currentExactPosition by rememberUpdatedState(exactPositionMs)
    val position = remember(positionMs, effectiveLines) {
        lyricsPosition(positionMs, effectiveLines) { currentExactPosition() }
    }.collectAsStateWithLifecycle(positionMs.value)
    val activeIndex by remember(effectiveLines, parsedLyrics.isSynced) {
        derivedStateOf {
            if (parsedLyrics.isSynced) LrcParser.findActiveLineIndex(effectiveLines, position.value) else -1
        }
    }

    val activeCue by remember(effectiveLines) {
        derivedStateOf { LyricsCues.at(effectiveLines, activeIndex, position.value) }
    }
    // The music before the first line has a place of its own, which moves the others one down
    val hasIntro = parsedLyrics.isSynced && effectiveLines.first().timestampMs >= INTRO_MS

    val listState = rememberLazyListState()
    var userScrollingPaused by remember { mutableStateOf(false) }

    // Only what the finger does: the automatic scroll also counts as one in progress
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged) {
        if (isDragged) {
            userScrollingPaused = true
        } else if (userScrollingPaused) {
            delay(3500L)
            userScrollingPaused = false
        }
    }

    val viewportHeight by remember { derivedStateOf { listState.layoutInfo.viewportSize.height } }
    LaunchedEffect(activeIndex, userScrollingPaused, viewportHeight, hasIntro) {
        if (parsedLyrics.isSynced && !userScrollingPaused && viewportHeight > 0) {
            listState.animateScrollToCenter((activeIndex + if (hasIntro) 1 else 0).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (isTimingShown && parsedLyrics.isSynced) {
            TimingAdjuster(
                totalMs = liveOffsetMs,
                onShift = { liveOffsetMs += it },
                // It stays open until the new times are loaded, in case they can't be saved
                onDone = {
                    if (liveOffsetMs == 0L) onCloseTiming() else onSaveTiming(LrcParser.serialize(effectiveLines, synced = true))
                },
                onCancel = {
                    liveOffsetMs = 0L
                    onCloseTiming()
                }
            )
        }
        if (!parsedLyrics.isSynced && !track.isRemote && parsedLyrics.source != LyricsSourceType.JELLYFIN) {
            Button(onClick = onOpenEditor, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lyrics_sync_with_music).uppercase())
            }
        }

        // It stays in its place while the lyrics move
        if (translatedTitle != null) TranslatedTitle(translatedTitle, font)

        // Lyrics scrolling list
        ProvideTextStyle(TextStyle(fontFamily = font.family)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (hasIntro) {
                    item {
                        KaraokeLineItem(
                            line = LrcLine(timestampMs = 0L, text = ""),
                            isSynced = true,
                            isCurrent = activeIndex < 0,
                            isPast = activeIndex >= 0,
                            cue = LyricsCue.MUSIC,
                            position = position,
                            scale = if (isLarge) 1.3f else 1f,
                            translation = null,
                            onClick = {
                                userScrollingPaused = false
                                onSeekTo(0L)
                            }
                        )
                    }
                }
                itemsIndexed(effectiveLines) { index, line ->
                    val isCurrent = index == activeIndex
                    val isPast = parsedLyrics.isSynced && activeIndex >= 0 && index < activeIndex

                    KaraokeLineItem(
                        line = line,
                        isSynced = parsedLyrics.isSynced,
                        isCurrent = isCurrent,
                        isPast = isPast,
                        cue = if (isCurrent) activeCue else LyricsCues.of(line.text),
                        position = position,
                        scale = if (isLarge) 1.3f else 1f,
                        translation = translation?.getOrNull(index)
                            // Not repeated under a line that stays the same, such as a name
                            ?.takeIf { it.isNotBlank() && !it.equals(line.text.trim(), ignoreCase = true) },
                        onClick = {
                            if (parsedLyrics.isSynced && line.timestampMs >= 0L) {
                                userScrollingPaused = false
                                onSeekTo(line.timestampMs)
                            }
                        }
                    )
                }
            }
        }
    }
}

/** Without the original one, which is always on the screen too. */
@Composable
private fun TranslatedTitle(title: String, font: LyricsFont) {
    Column(modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = font.family,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun KaraokeLineItem(
    line: LrcLine,
    isSynced: Boolean,
    isCurrent: Boolean,
    isPast: Boolean,
    /** What sounds now, for the current line. */
    cue: LyricsCue,
    position: State<Long>,
    scale: Float,
    translation: String?,
    onClick: () -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val upcomingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isSynced) 0.58f else 0.9f)
    val pastColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)

    val lineColor by animateColorAsState(
        targetValue = when {
            isCurrent -> activeColor
            isPast -> pastColor
            else -> upcomingColor
        },
        // It lights up at once, so as not to be seen after it is heard, and only fades when it is over
        animationSpec = if (isCurrent) snap() else spring(),
        label = "karaokeLineColor"
    )

    val displayModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .clickable(enabled = isSynced && line.timestampMs >= 0L, onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 4.dp)

    val textAlign = if (isSynced) TextAlign.Center else TextAlign.Start
    if (LyricsCues.of(line.text) != LyricsCue.VOICE) {
        InstrumentalLine(cue, LyricsCues.label(line.text), isSynced, isCurrent, lineColor, scale, displayModifier)
        return
    }
    Row(modifier = displayModifier) {
        // Both sides have the same room, so that the icon doesn't move the text
        val iconSize = 22.dp * scale
        if (isSynced) {
            Box(Modifier.width(iconSize), contentAlignment = Alignment.Center) {
                if (isCurrent) CueIcon(cue, lineColor, iconSize)
            }
            Spacer(Modifier.width(6.dp))
        }
        KaraokeText(line, isCurrent, position, scale, translation, lineColor, textAlign, Modifier.weight(1f))
        if (isSynced) Spacer(Modifier.width(iconSize + 6.dp))
    }
}

/** An icon instead of the text, with whatever the mark says, such as who plays the solo. */
@Composable
private fun InstrumentalLine(
    cue: LyricsCue,
    label: String,
    isSynced: Boolean,
    isCurrent: Boolean,
    color: Color,
    scale: Float,
    modifier: Modifier
) {
    Column(modifier = modifier, horizontalAlignment = if (isSynced) Alignment.CenterHorizontally else Alignment.Start) {
        CueIcon(cue, color, (if (isCurrent) 34.dp else 22.dp) * scale)
        if (label.isNotEmpty()) {
            Text(text = label.uppercase(), color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun CueIcon(cue: LyricsCue, tint: Color, size: Dp) {
    val icons = LocalLyricsIcons.current
    val (icon, description) = when (cue) {
        LyricsCue.VOICE -> icons.voice to R.string.cue_voice
        LyricsCue.MUSIC -> icons.music to R.string.cue_music
        LyricsCue.GUITAR_SOLO -> icons.solo to R.string.cue_guitar_solo
    }
    val painter = icon.painter() ?: return
    Icon(painter, contentDescription = stringResource(description), tint = tint, modifier = Modifier.size(size))
}

private val LocalLyricsIcons = staticCompositionLocalOf { LyricsIcons() }

/** Lyrics that are not heard, which go from a line that is sung to the music and to a solo, as they would be seen in a song. */
@Composable
internal fun LyricsSample(font: LyricsFont, icons: LyricsIcons, text: String, modifier: Modifier = Modifier) {
    var current by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(SAMPLE_MS)
            current = (current + 1) % LyricsCue.entries.size
        }
    }
    val position = remember { mutableLongStateOf(0L) }
    CompositionLocalProvider(LocalLyricsIcons provides icons) {
        ProvideTextStyle(TextStyle(fontFamily = font.family)) {
            // As tall as with the biggest line, so that what is under it stays still
            Column(modifier.fillMaxWidth().height(172.dp).clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                LyricsCue.entries.forEachIndexed { index, cue ->
                    KaraokeLineItem(
                        line = LrcLine(
                            timestampMs = -1L,
                            text = when (cue) {
                                LyricsCue.VOICE -> text
                                LyricsCue.MUSIC -> LyricsCues.MUSIC_TEXT
                                LyricsCue.GUITAR_SOLO -> "[${stringResource(R.string.cue_guitar_solo)}]"
                            }
                        ),
                        isSynced = true,
                        isCurrent = index == current,
                        isPast = index < current,
                        cue = cue,
                        position = position,
                        scale = 1f,
                        translation = null,
                        onClick = {}
                    )
                }
            }
        }
    }
}

private const val SAMPLE_MS = 1_800L

/** Leaves the item in the middle of the list, as far as its ends allow. */
private suspend fun LazyListState.animateScrollToCenter(index: Int) {
    val info = layoutInfo
    val height = info.visibleItemsInfo.find { it.index == index }?.size
        ?: info.visibleItemsInfo.map { it.size }.average().takeIf { !it.isNaN() }?.toInt() ?: 0
    val top = (info.viewportSize.height - height) / 2 - info.beforeContentPadding
    animateScrollToItem(index, -top)
}

/** A song that begins to be sung sooner has no intro worth showing. */
private const val INTRO_MS = 3_000L

@Composable
private fun KaraokeText(
    line: LrcLine,
    isCurrent: Boolean,
    position: State<Long>,
    scale: Float,
    translation: String?,
    lineColor: Color,
    textAlign: TextAlign,
    modifier: Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    Column(modifier = modifier) {
        if (isCurrent && line.isEnhanced) {
            val activeWordIdx by remember(line) {
                derivedStateOf { LrcParser.findActiveWordIndex(line, position.value) }
            }
            val annotated = buildAnnotatedString {
                line.words.forEachIndexed { idx, word ->
                    val wordColor = when {
                        idx < activeWordIdx -> activeColor.copy(alpha = 0.85f)
                        idx == activeWordIdx -> activeColor
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    }
                    val weight = if (idx <= activeWordIdx) FontWeight.ExtraBold else FontWeight.SemiBold
                    withStyle(SpanStyle(color = wordColor, fontWeight = weight)) {
                        append(word.text)
                    }
                    if (idx < line.words.lastIndex) append(" ")
                }
            }
            Text(
                text = annotated,
                fontSize = 21.sp * scale,
                lineHeight = 28.sp * scale,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = line.text,
                color = lineColor,
                fontSize = (if (isCurrent) 20.sp else 16.sp) * scale,
                lineHeight = (if (isCurrent) 27.sp else 23.sp) * scale,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (translation != null) {
            Text(
                text = translation,
                color = lineColor.copy(alpha = lineColor.alpha * 0.8f),
                fontSize = 14.sp * scale,
                lineHeight = 19.sp * scale,
                fontStyle = FontStyle.Italic,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
        }
    }
}
