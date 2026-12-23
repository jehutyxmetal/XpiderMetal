package com.xpidermetal.app.ui.lyrics

import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LrcLine
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.ui.player.ServerLyricsState
import com.xpidermetal.app.ui.components.LyricsStatusBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/**
 * Interactive karaoke lyrics viewer for NowPlayingScreen:
 * - Auto-scroll centering the active line (pauses briefly when user manually scrolls)
 * - Word-by-word Enhanced LRC (`<mm:ss.xx>`) highlighting
 * - Tap any synced line to seek directly to that timestamp
 * - Live global offset shifter (`±100ms`, `±500ms`, `±1s`) while listening, with direct save
 */
@Composable
fun SyncedLyricsViewer(
    track: Track,
    parsedLyrics: ParsedLyrics?,
    serverLyrics: ServerLyricsState,
    /** Null while nobody is looking for lyrics to upload. */
    finder: LyricsFinderState?,
    finderActions: LyricsFinderActions,
    onRetry: () -> Unit,
    positionMs: StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenEditor: () -> Unit,
    onSaveAdjustedLyrics: (String) -> Unit,
    /** Whether lyrics found for a song that is only in Jellyfin can be sent there. */
    canUpload: Boolean,
    /** One for each line, or null when they are not wanted. */
    translation: List<String>?,
    /** For reading them from farther away, when they have the whole screen. */
    isLarge: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = modifier.fillMaxSize()
    ) {
        if (parsedLyrics == null || parsedLyrics.lines.isEmpty()) {
            if (finder != null) {
                LyricsFinderPanel(finder, track.title, finderActions, onOpenSearch)
                return@Surface
            }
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
                    if (!track.isRemote) LyricsStatusBadge(status = track.lyricsStatus)
                    Text(
                        text = stringResource(
                            when {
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
                    val canFindForServer = canUpload && serverLyrics == ServerLyricsState.NONE
                    if (canFindForServer) {
                        Button(onClick = finderActions.onFind) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lyrics_finder_action))
                        }
                        OutlinedButton(onClick = onOpenSearch) { SearchLabel(track.isRemote) }
                    } else {
                        Button(onClick = onOpenSearch) { SearchLabel(track.isRemote) }
                    }
                    OutlinedButton(onClick = onOpenBrowser) {
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.open_web_browser))
                    }
                    // The editor saves next to the file
                    if (track.isRemote) return@Column
                    TextButton(onClick = onOpenEditor) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.write_lyrics_manually))
                    }
                }
            }
            return@Surface
        }

        // Track live offset adjustments independently per track + lyrics content
        var liveOffsetMs by remember(track.id, parsedLyrics.rawText) { mutableLongStateOf(0L) }
        var showOffsetBar by remember { mutableStateOf(false) }

        val effectiveLines = remember(parsedLyrics.lines, liveOffsetMs) {
            if (liveOffsetMs == 0L) parsedLyrics.lines else LrcParser.shiftOffset(parsedLyrics.lines, liveOffsetMs)
        }

        // Derived, so that a position tick only recomposes when the line actually changes
        val position = positionMs.collectAsStateWithLifecycle()
        val activeIndex by remember(effectiveLines, parsedLyrics.isSynced) {
            derivedStateOf {
                if (parsedLyrics.isSynced) LrcParser.findActiveLineIndex(effectiveLines, position.value) else -1
            }
        }

        val listState = rememberLazyListState()
        var userScrollingPaused by remember { mutableStateOf(false) }

        // Pause auto-scroll briefly if user drags the lyrics list manually
        LaunchedEffect(listState.isScrollInProgress) {
            if (listState.isScrollInProgress) {
                userScrollingPaused = true
            } else if (userScrollingPaused) {
                delay(3500L)
                userScrollingPaused = false
            }
        }

        LaunchedEffect(activeIndex, userScrollingPaused) {
            if (parsedLyrics.isSynced && activeIndex >= 0 && !userScrollingPaused) {
                val targetIndex = (activeIndex - 2).coerceAtLeast(0)
                listState.animateScrollToItem(targetIndex)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Header toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val modeTag = when {
                        parsedLyrics.isEnhanced -> "Enhanced LRC (Karaoke)"
                        parsedLyrics.isSynced -> stringResource(R.string.filter_synced)
                        else -> stringResource(R.string.filter_plain)
                    }
                    Text(
                        text = "${parsedLyrics.source.nameRes?.let { stringResource(it) } ?: parsedLyrics.source.displayName} • $modeTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (liveOffsetMs != 0L) {
                        Text(
                            text = stringResource(R.string.live_offset, "%+d".format(liveOffsetMs)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isRemote) return@Row
                    if (parsedLyrics.isSynced) {
                        IconButton(onClick = { showOffsetBar = !showOffsetBar }) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = stringResource(R.string.adjust_live_offset),
                                tint = if (showOffsetBar || liveOffsetMs != 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onOpenEditor) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_lyrics))
                    }
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.change_lyrics))
                    }
                }
            }

            // Collapsible Live Offset Controls (±100ms, ±500ms, ±1s)
            if (showOffsetBar && parsedLyrics.isSynced && !track.isRemote) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-1000L to "-1s", -500L to "-500ms", -100L to "-100ms", 100L to "+100ms", 500L to "+500ms", 1000L to "+1s")
                            .forEach { (delta, label) ->
                                AssistChip(
                                    onClick = { liveOffsetMs += delta },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                    }
                    if (liveOffsetMs != 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { liveOffsetMs = 0L }) {
                                Text(stringResource(R.string.reset))
                            }
                            Spacer(Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    val updatedLrc = LrcParser.serialize(effectiveLines, synced = true)
                                    onSaveAdjustedLyrics(updatedLrc)
                                    liveOffsetMs = 0L
                                }
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.save_offset))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Lyrics scrolling list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(effectiveLines) { index, line ->
                    val isCurrent = index == activeIndex
                    val isPast = parsedLyrics.isSynced && activeIndex >= 0 && index < activeIndex

                    KaraokeLineItem(
                        line = line,
                        isSynced = parsedLyrics.isSynced,
                        isCurrent = isCurrent,
                        isPast = isPast,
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

@Composable
private fun KaraokeLineItem(
    line: LrcLine,
    isSynced: Boolean,
    isCurrent: Boolean,
    isPast: Boolean,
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
        label = "karaokeLineColor"
    )

    val displayModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .clickable(enabled = isSynced && line.timestampMs >= 0L, onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 4.dp)

    val textAlign = if (isSynced) TextAlign.Center else TextAlign.Start
    Column(modifier = displayModifier) {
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
                text = line.text.ifBlank { "♪" },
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

@Composable
private fun SearchLabel(isRemote: Boolean) {
    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(stringResource(if (isRemote) R.string.lyrics_search_and_upload else R.string.search_lyrics))
}
