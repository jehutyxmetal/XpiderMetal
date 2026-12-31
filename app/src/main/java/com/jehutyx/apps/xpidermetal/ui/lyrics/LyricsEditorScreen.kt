package com.jehutyx.apps.xpidermetal.ui.lyrics

import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LrcWord
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.flow.StateFlow

/** The words and when each line is sung. Everything unusual is in the menu or in the line itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsEditorScreen(
    trackId: Long,
    viewModel: LyricsEditorViewModel,
    onBack: () -> Unit,
    onRequestAddSafFolder: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()

    LaunchedEffect(trackId) {
        if (state.track?.id != trackId) viewModel.loadTrack(trackId)
    }

    val pickFile = rememberLrcPicker(viewModel::load)
    val goBack = { if (!viewModel.leaveMode()) onBack() }
    BackHandler(onBack = goBack)

    val isLoadedInPlayer = state.track != null && playback.currentTrack?.id == state.track?.id
    val durationMs = (if (isLoadedInPlayer) playback.durationMs else state.track?.durationMs ?: 0L).coerceAtLeast(1L)
    val isMarking = state.mode == LyricsEditorMode.MARKING

    Scaffold(
        containerColor = LocalXpiderTokens.current.screen,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(
                                when (state.mode) {
                                    LyricsEditorMode.TEXT -> R.string.editor_text_title
                                    LyricsEditorMode.LINES -> R.string.lyrics
                                    LyricsEditorMode.MARKING -> R.string.editor_by_hand
                                }
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = state.track?.title.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = goBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (state.canUndo && state.mode == LyricsEditorMode.LINES) {
                        IconButton(onClick = viewModel::undo) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = stringResource(R.string.undo))
                        }
                    }
                    if (isMarking) {
                        TextButton(onClick = viewModel::stopMarking) { Text(stringResource(R.string.editor_done).uppercase()) }
                    } else {
                        TextButton(onClick = viewModel::save, enabled = !state.isLoading && !state.isAiSyncing) {
                            Text(stringResource(R.string.save).uppercase())
                        }
                    }
                    if (state.mode == LyricsEditorMode.LINES) EditorMenu(state.isSynced, pickFile, viewModel)
                }
            )
        },
        bottomBar = {
            if (state.mode != LyricsEditorMode.TEXT) {
                Surface {
                    Column(
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isMarking) MarkingControls(state, viewModel)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isPlaying = isLoadedInPlayer && playback.isPlaying
                            IconButton(onClick = viewModel::playPause) {
                                Icon(
                                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play)
                                )
                            }
                            EditorSeekBar(state.lines, viewModel.playerController.positionMs, isLoadedInPlayer, durationMs, viewModel.playerController::seekTo)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            state.statusMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            when {
                state.isLoading -> Unit
                state.mode == LyricsEditorMode.TEXT -> TextPane(state, aiSettings, pickFile, viewModel)
                else -> {
                    if (!state.isSynced && !isMarking) SyncChoice(aiSettings, viewModel)
                    if (state.isTimingShown) {
                        TimingAdjuster(
                            totalMs = state.shiftMs,
                            onShift = viewModel::shiftAll,
                            onDone = { viewModel.showTiming(false) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    LinesPane(state, viewModel, isLoadedInPlayer, Modifier.weight(1f))
                }
            }
        }
    }

    state.editingLine?.let { index ->
        state.lines.getOrNull(index)?.let { LineSheet(index, it, viewModel) }
    }
    state.editingWords?.let { index ->
        state.lines.getOrNull(index)?.let { line ->
            WordsDialog(
                line = line,
                currentPlaybackMs = { if (isLoadedInPlayer) viewModel.playerController.currentPositionMs() else 0L },
                onDismiss = viewModel::closeWords,
                onSaveWords = { viewModel.updateWords(index, it) }
            )
        }
    }
    if (state.isAiMissing) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAiMissing,
            title = { Text(stringResource(R.string.ai_missing_title)) },
            text = { Text(stringResource(R.string.ai_missing_desc, stringResource(aiSettings.preferredEngine.nameRes))) },
            confirmButton = {
                Button(onClick = {
                    viewModel.dismissAiMissing()
                    onOpenAiSettings()
                }) { Text(stringResource(R.string.ai_missing_open).uppercase()) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAiMissing) { Text(stringResource(R.string.cancel).uppercase()) }
            }
        )
    }
    if (state.isAiSyncing) {
        AiSyncDialog(
            engine = state.aiEngine?.let { stringResource(it.nameRes) }.orEmpty(),
            onBackground = { if (viewModel.leaveAiSyncInBackground()) onBack() },
            onCancel = viewModel::cancelAiSync
        )
    }
    LyricsSavingDialogs(saving, state.track?.title.orEmpty(), onAllowFolder = onRequestAddSafFolder, onCancel = viewModel::cancelSave)
}

@Composable
private fun EditorMenu(isSynced: Boolean, onPickFile: () -> Unit, viewModel: LyricsEditorViewModel) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            @Composable
            fun Item(label: Int, onClick: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label)) },
                onClick = {
                    isOpen = false
                    onClick()
                }
            )
            Item(R.string.editor_edit_text, viewModel::editText)
            Item(R.string.lyrics_load_lrc, onPickFile)
            if (isSynced) {
                Item(R.string.lyrics_adjust_timing) { viewModel.showTiming(true) }
                Item(R.string.editor_automatic_again) { viewModel.syncWithAi() }
                Item(R.string.editor_by_hand, viewModel::startMarking)
            }
            if (isSynced) Item(R.string.editor_strip_times, viewModel::removeTimes)
        }
    }
}

/** The only decision for lyrics that don't follow the song yet. */
@Composable
private fun SyncChoice(aiSettings: AiSyncSettings, viewModel: LyricsEditorViewModel) {
    val isAdvanced = LocalAppMode.current.isAdvanced
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.editor_not_synced),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isAdvanced) {
                Button(onClick = { viewModel.syncWithAi() }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.editor_automatic).uppercase())
                }
            }
            OutlinedButton(onClick = viewModel::startMarking, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.editor_by_hand_short).uppercase())
            }
        }
        if (isAdvanced) AiHint(aiSettings)
    }
}

/** Which AI does it. It is only chosen in the settings. */
@Composable
private fun AiHint(settings: AiSyncSettings) {
    Text(
        text = stringResource(
            if (settings.isReady) R.string.editor_ai_hint else R.string.editor_ai_hint_missing,
            stringResource(settings.preferredEngine.nameRes)
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun TextPane(state: LyricsEditorUiState, aiSettings: AiSyncSettings, onPickFile: () -> Unit, viewModel: LyricsEditorViewModel) {
    Column(
        modifier = Modifier.fillMaxSize().imePadding().navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = state.text,
            onValueChange = viewModel::updateText,
            placeholder = { Text(stringResource(R.string.editor_text_hint)) },
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
        if (state.text.isBlank()) {
            OutlinedButton(onClick = onPickFile, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.lyrics_load_lrc).uppercase())
            }
        }
        if (state.text.isNotBlank()) {
            Button(onClick = viewModel::finishText, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.editor_continue).uppercase())
            }
        } else if (LocalAppMode.current.isAdvanced && aiSettings.preferredEngine != AiSyncEngine.LOCAL_ON_DEVICE) {
            // The one of the phone only places words that are already known
            OutlinedButton(onClick = { viewModel.syncWithAi() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.editor_transcribe).uppercase())
            }
            AiHint(aiSettings)
        }
    }
}

@Composable
private fun LinesPane(state: LyricsEditorUiState, viewModel: LyricsEditorViewModel, isLoadedInPlayer: Boolean, modifier: Modifier) {
    val isMarking = state.mode == LyricsEditorMode.MARKING
    val position = viewModel.playerController.positionMs.collectAsStateWithLifecycle()
    val sounding by remember(state.lines, isLoadedInPlayer) {
        derivedStateOf { if (isLoadedInPlayer && state.isSynced) LrcParser.findActiveLineIndex(state.lines, position.value) else -1 }
    }
    val current = if (isMarking) state.cursor else sounding
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (current in state.lines.indices) listState.animateScrollToItem((current - 2).coerceAtLeast(0))
    }
    LazyColumn(state = listState, modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        itemsIndexed(state.lines) { index, line ->
            val isCurrent = index == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isCurrent) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable {
                        when {
                            isMarking -> viewModel.setCursor(index)
                            line.timestampMs >= 0L -> viewModel.playLine(index)
                            else -> viewModel.openLine(index)
                        }
                    }
                    .heightIn(min = 48.dp)
                    .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.isSynced || isMarking) {
                    Text(
                        text = if (line.timestampMs >= 0L) DurationFormatter.formatMs(line.timestampMs) else "-:--",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(44.dp)
                    )
                }
                Text(
                    text = line.text.ifBlank { if (state.isSynced) "♪" else "" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                    color = if (isCurrent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                )
                if (!isMarking && state.isSynced) {
                    IconButton(onClick = { viewModel.openLine(index) }) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.editor_edit_line),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkingControls(state: LyricsEditorUiState, viewModel: LyricsEditorViewModel) {
    Text(
        text = stringResource(R.string.editor_by_hand_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Button(onClick = viewModel::markLine, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(72.dp)) {
        Text(
            text = state.lines.getOrNull(state.cursor)?.text?.ifBlank { "♪" }.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val padding = PaddingValues(horizontal = 8.dp)
        OutlinedButton(onClick = viewModel::undo, enabled = state.canUndo, contentPadding = padding, modifier = Modifier.weight(1f)) {
            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.undo), maxLines = 1)
        }
        OutlinedButton(onClick = viewModel::markMusic, contentPadding = padding, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.cue_music), maxLines = 1)
        }
        OutlinedButton(onClick = viewModel::markGuitarSolo, contentPadding = padding, modifier = Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_guitar), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.editor_solo), maxLines = 1)
        }
    }
}

/** Everything that can be done with one line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineSheet(index: Int, line: LrcLine, viewModel: LyricsEditorViewModel) {
    var text by remember(index) { mutableStateOf(line.text) }
    // Written once, when it is over, so that undoing takes back the whole correction
    val keepText = { viewModel.updateLineText(index, text) }
    val then: (() -> Unit) -> () -> Unit = { action ->
        {
            keepText()
            action()
        }
    }
    ModalBottomSheet(
        onDismissRequest = then { viewModel.openLine(null) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
            if (line.timestampMs >= 0L) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { viewModel.nudgeLine(index, -100L) }) { Text("−0.1 s") }
                    Text(
                        text = LrcParser.formatTimestampMs(line.timestampMs),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { viewModel.nudgeLine(index, 100L) }) { Text("+0.1 s") }
                }
                SheetAction(R.string.editor_listen, then { viewModel.playLine(index) })
                SheetAction(R.string.editor_use_current_time) { viewModel.setLineToNow(index) }
                if (LyricsCues.of(line.text) == LyricsCue.VOICE) SheetAction(R.string.editor_words_title, then { viewModel.openWords(index) })
            }
            SheetAction(R.string.editor_insert_below, then { viewModel.insertAfter(index) })
            if (line.timestampMs >= 0L) {
                SheetAction(R.string.editor_insert_music, then {
                    viewModel.insertMusicAfter(index)
                })
                SheetAction(R.string.editor_insert_solo, then { viewModel.insertGuitarSoloAfter(index) })
            }
            SheetAction(R.string.editor_delete_line, color = MaterialTheme.colorScheme.error) { viewModel.deleteLine(index) }
        }
    }
}

@Composable
private fun SheetAction(label: Int, onClick: () -> Unit) = SheetAction(label, MaterialTheme.colorScheme.onSurface, onClick)

@Composable
private fun SheetAction(label: Int, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/** Moves all the lyrics at once, for those that are ahead of the song or behind it. */
@Composable
internal fun TimingAdjuster(
    totalMs: Long,
    onShift: (Long) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(R.string.timing_too_early to 1, R.string.timing_too_late to -1).forEach { (label, sign) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                val symbol = if (sign > 0) "+" else "−"
                OutlinedButton(onClick = { onShift(sign * 100L) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("${symbol}0.1 s") }
                OutlinedButton(onClick = { onShift(sign * 1_000L) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("${symbol}1 s") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "%+.1f s".format(totalMs / 1_000f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (onCancel != null) TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel).uppercase()) }
            TextButton(onClick = onDone) {
                Text(stringResource(if (onCancel != null) R.string.save else R.string.editor_done).uppercase())
            }
        }
    }
}

// It collects the position itself, so that its ticks don't recompose the whole editor
@Composable
private fun EditorSeekBar(
    lines: List<LrcLine>,
    positionMs: StateFlow<Long>,
    isTrackLoaded: Boolean,
    durationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val playerPosition by positionMs.collectAsStateWithLifecycle()
    val position = if (isTrackLoaded) playerPosition else 0L
    // A mark where each line begins, longer for the one that sounds
    val starts = remember(lines) { lines.filter { it.timestampMs >= 0L && it.text.isNotBlank() }.map { it.timestampMs }.sorted() }
    val sounding = if (isTrackLoaded) starts.indexOfLast { it <= position } else -1
    val markColor = MaterialTheme.colorScheme.onSurfaceVariant
    val soundingColor = MaterialTheme.colorScheme.onSurface
    val marksLabel = pluralStringResource(R.plurals.lyrics_lines, starts.size, starts.size)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = DurationFormatter.formatMs(position),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace
        )
        Slider(
            value = position.toFloat().coerceIn(0f, durationMs.toFloat()),
            onValueChange = { if (isTrackLoaded) onSeekTo(it.toLong()) },
            valueRange = 0f..durationMs.toFloat(),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .semantics { if (starts.isNotEmpty()) stateDescription = marksLabel }
                .drawBehind {
                    // The track leaves half of the handle at each end, and is 16 dp high
                    val inset = 2.dp.toPx()
                    val bottom = size.height / 2 - 10.dp.toPx()
                    starts.forEachIndexed { index, startMs ->
                        val x = inset + (size.width - 2 * inset) * (startMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        val isSounding = index == sounding
                        drawLine(
                            color = if (isSounding) soundingColor else markColor,
                            start = Offset(x, bottom - (if (isSounding) 12.dp else 7.dp).toPx()),
                            end = Offset(x, bottom),
                            strokeWidth = (if (isSounding) 2.5.dp else 1.5.dp).toPx()
                        )
                    }
                }
        )
        Text(
            text = DurationFormatter.formatMs(durationMs),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun WordsDialog(
    line: LrcLine,
    currentPlaybackMs: () -> Long,
    onDismiss: () -> Unit,
    onSaveWords: (List<LrcWord>) -> Unit
) {
    var words by remember(line) { mutableStateOf(line.words) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_words_title)) },
        text = {
            Column(
                modifier = Modifier
                    .height(340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.editor_words_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                words.forEachIndexed { idx, w ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = w.text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = LrcParser.formatTimestampMs(w.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = {
                                words = words.toMutableList().also {
                                    it[idx] = w.copy(timestampMs = (w.timestampMs - 100L).coerceAtLeast(0L))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("-0.1s", style = MaterialTheme.typography.labelSmall) }
                        TextButton(
                            onClick = {
                                words = words.toMutableList().also {
                                    it[idx] = w.copy(timestampMs = w.timestampMs + 100L)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("+0.1s", style = MaterialTheme.typography.labelSmall) }
                        IconButton(
                            onClick = {
                                words = words.toMutableList().also {
                                    it[idx] = w.copy(timestampMs = currentPlaybackMs())
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = stringResource(R.string.editor_current_time), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSaveWords(words) }) { Text(stringResource(R.string.apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
