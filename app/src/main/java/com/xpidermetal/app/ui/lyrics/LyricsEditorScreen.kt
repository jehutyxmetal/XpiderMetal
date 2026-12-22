package com.xpidermetal.app.ui.lyrics

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.LrcLine
import com.xpidermetal.app.core.model.LrcWord
import com.xpidermetal.app.core.util.DurationFormatter
import com.xpidermetal.app.core.util.LrcParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsEditorScreen(
    trackId: Long,
    viewModel: LyricsEditorViewModel,
    onBack: () -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()

    LaunchedEffect(trackId) {
        if (state.track?.id != trackId) {
            viewModel.loadTrack(trackId)
        }
    }

    val isThisTrackLoaded = playback.currentTrack?.id == state.track?.id
    val currentPosMs = if (isThisTrackLoaded) playback.positionMs else 0L
    val totalDurMs = (if (isThisTrackLoaded) playback.durationMs else state.track?.durationMs ?: 0L).coerceAtLeast(1L)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Editor y Sincronizador", maxLines = 1)
                        state.track?.let { t ->
                            Text(
                                text = "${t.artist} — ${t.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (state.canUndo) {
                        IconButton(onClick = { viewModel.undoLastAction() }) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Deshacer")
                        }
                    }
                    IconButton(
                        onClick = viewModel::openAiSyncDialog,
                        enabled = !state.isAiSyncing
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Autosincronizar con IA",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = viewModel::requestSave, enabled = !state.isSaving && !state.isAiSyncing) {
                        Icon(Icons.Default.Save, contentDescription = "Guardar letra")
                    }
                }
            )
        },
        bottomBar = {
            // Live Audio Transport Dock so user can listen, scrub, rewind while syncing or editing
            Surface(tonalElevation = 6.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = LrcParser.formatTimestampMs(currentPosMs),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Slider(
                            value = currentPosMs.toFloat().coerceIn(0f, totalDurMs.toFloat()),
                            onValueChange = { pos ->
                                if (isThisTrackLoaded) {
                                    viewModel.playerController.seekTo(pos.toLong())
                                }
                            },
                            valueRange = 0f..totalDurMs.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                        Text(
                            text = DurationFormatter.formatMs(totalDurMs),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { viewModel.seekDelta(-5000L) }) { Text("-5s") }
                        IconButton(onClick = { viewModel.seekDelta(-2000L) }) {
                            Icon(Icons.Default.FastRewind, contentDescription = "-2s")
                        }
                        Button(onClick = viewModel::ensurePlayingThisTrack) {
                            Icon(
                                imageVector = if (isThisTrackLoaded && playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Reproducir / Pausar"
                            )
                        }
                        IconButton(onClick = { viewModel.seekDelta(2000L) }) {
                            Icon(Icons.Default.FastForward, contentDescription = "+2s")
                        }
                        TextButton(onClick = { viewModel.seekDelta(5000L) }) { Text("+5s") }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.isLoading || state.isSaving || state.isAiSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.statusMessage?.let { msg ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.needsSafFolderPath != null) {
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = onRequestAddSafFolder) {
                                Text("SAF")
                            }
                        }
                    }
                }
            }

            // 3 Editing Modes Tab Bar
            val tabs = listOf(
                LyricsEditorTab.TAP_TO_SYNC to "Tap-to-Sync",
                LyricsEditorTab.LINES to "Líneas / ELRC",
                LyricsEditorTab.RAW_TEXT to "Texto / LRC"
            )
            TabRow(selectedTabIndex = tabs.indexOfFirst { it.first == state.selectedTab }.coerceAtLeast(0)) {
                tabs.forEach { (tab, label) ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(label) }
                    )
                }
            }

            // Global live offset bar (available in Tap-to-Sync & Lines tabs when synced timestamps exist)
            if (state.selectedTab != LyricsEditorTab.RAW_TEXT && state.hasAnySyncedTimestamps) {
                GlobalOffsetStrip(
                    totalOffsetMs = state.totalOffsetAppliedMs,
                    onShift = viewModel::shiftGlobalOffset
                )
            }

            when (state.selectedTab) {
                LyricsEditorTab.TAP_TO_SYNC -> TapToSyncPane(
                    lines = state.lines,
                    cursorIndex = state.tapCursorIndex,
                    currentPosMs = currentPosMs,
                    canUndo = state.canUndo,
                    onSelectCursor = viewModel::setTapCursor,
                    onStampCurrent = viewModel::stampCurrentTapLine,
                    onInsertBreak = viewModel::insertInstrumentalBreakAtTap,
                    onUndoRewind = { viewModel.undoLastAction(rewindAudioMs = 2000L) },
                    onClearTimestamps = viewModel::clearAllTimestamps,
                    onGoToRawTab = { viewModel.selectTab(LyricsEditorTab.RAW_TEXT) },
                    modifier = Modifier.weight(1f)
                )

                LyricsEditorTab.LINES -> LinesEditorPane(
                    lines = state.lines,
                    onSeekToLine = viewModel::seekToLine,
                    onUpdateText = viewModel::updateLineText,
                    onNudgeTimestamp = viewModel::nudgeLineTimestamp,
                    onStampNow = viewModel::stampLineToCurrentPosition,
                    onUpdateTimestamp = viewModel::updateLineTimestamp,
                    onOpenEnhancedWords = viewModel::openEnhancedWordEditor,
                    onInsertAfter = viewModel::insertLineAfter,
                    onDelete = viewModel::deleteLine,
                    modifier = Modifier.weight(1f)
                )

                LyricsEditorTab.RAW_TEXT -> RawTextEditorPane(
                    rawText = state.rawText,
                    onTextChange = viewModel::updateRawText,
                    onApplyToLines = viewModel::applyRawTextToLines,
                    onStripTimestamps = viewModel::stripTimestampsFromRaw,
                    onAiSyncClick = viewModel::openAiSyncDialog,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // AI Auto-Sync Engine Chooser Dialog (Local On-Device + Gemini + OpenAI Whisper + WhisperX)
    if (state.showAiSyncDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAiSyncDialog,
            title = { Text("Autosincronizar con IA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Elige el motor de alineación forzada (si ya tienes la letra plana, se usará para guiar al modelo en voces guturales):",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AiSyncEngine.entries.forEach { engine ->
                        val isPreferred = aiSettings.preferredEngine == engine
                        val readyHint = when (engine) {
                            AiSyncEngine.GEMINI_AUDIO -> if (aiSettings.geminiApiKey.isNotBlank()) "Listo (${aiSettings.geminiModel})" else "Falta API key en Ajustes"
                            AiSyncEngine.OPENAI_WHISPER -> if (aiSettings.openAiApiKey.isNotBlank()) "Listo" else "Falta API key en Ajustes"
                            AiSyncEngine.WHISPERX_SERVER -> if (aiSettings.whisperXServerUrl.isNotBlank()) "Listo" else "Falta URL en Ajustes"
                            AiSyncEngine.LOCAL_ON_DEVICE -> "Offline listo en este dispositivo"
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.runAiAutoSync(engine) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (isPreferred) "${engine.displayName} ★" else engine.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = engine.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = readyHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = viewModel::dismissAiSyncDialog) { Text("Cancelar") }
            }
        )
    }

    // Enhanced LRC word-by-word timestamp editor modal
    state.editingEnhancedLineIndex?.let { lineIdx ->
        val line = state.lines.getOrNull(lineIdx)
        if (line != null) {
            EnhancedWordsDialog(
                line = line,
                currentPlaybackMs = currentPosMs,
                onDismiss = viewModel::closeEnhancedWordEditor,
                onSaveWords = { words -> viewModel.updateEnhancedWords(lineIdx, words) }
            )
        }
    }

    // Save Target Dialog (.lrc / Embed / Both)
    if (state.pendingSaveContent != null) {
        SaveTargetDialog(
            formatLabel = state.track?.format?.displayLabel ?: "Audio",
            onDismiss = viewModel::cancelSave,
            onSelectTarget = viewModel::confirmSave
        )
    }
}

@Composable
private fun GlobalOffsetStrip(
    totalOffsetMs: Long,
    onShift: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Offset global en vivo", style = MaterialTheme.typography.labelSmall)
            if (totalOffsetMs != 0L) {
                Text(
                    text = "${if (totalOffsetMs > 0) "+" else ""}${totalOffsetMs} ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(-1000L to "-1s", -500L to "-500ms", -100L to "-100ms", 100L to "+100ms", 500L to "+500ms", 1000L to "+1s")
                .forEach { (delta, label) ->
                    AssistChip(
                        onClick = { onShift(delta) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
        }
    }
}

@Composable
private fun TapToSyncPane(
    lines: List<LrcLine>,
    cursorIndex: Int,
    currentPosMs: Long,
    canUndo: Boolean,
    onSelectCursor: (Int) -> Unit,
    onStampCurrent: () -> Unit,
    onInsertBreak: () -> Unit,
    onUndoRewind: () -> Unit,
    onClearTimestamps: () -> Unit,
    onGoToRawTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("No hay líneas para sincronizar todavía.")
                Button(onClick = onGoToRawTab) {
                    Text("Pegar letra en pestaña Texto / LRC")
                }
            }
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(cursorIndex) {
        if (cursorIndex in lines.indices) {
            listState.animateScrollToItem((cursorIndex - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(lines) { index, line ->
                val isCursor = index == cursorIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isCursor) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable { onSelectCursor(index) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (line.timestampMs >= 0L) "[${LrcParser.formatTimestampMs(line.timestampMs)}]" else "[--:--.--]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (line.timestampMs >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = if (isCursor) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isCursor) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCursor) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Big comfortable Tap-to-Sync stamp button
        Button(
            onClick = onStampCurrent,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.TouchApp, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "MARCAR LÍNEA ${cursorIndex + 1}/${lines.size}  [${LrcParser.formatTimestampMs(currentPosMs)}]",
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onUndoRewind,
                enabled = canUndo,
                modifier = Modifier.weight(1f)
            ) {
                Text("Deshacer (-2s)", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onInsertBreak,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Pausa ♪", maxLines = 1)
            }
            TextButton(onClick = onClearTimestamps) {
                Text("Limpiar")
            }
        }
    }
}

@Composable
private fun LinesEditorPane(
    lines: List<LrcLine>,
    onSeekToLine: (Int) -> Unit,
    onUpdateText: (Int, String) -> Unit,
    onNudgeTimestamp: (Int, Long) -> Unit,
    onStampNow: (Int) -> Unit,
    onUpdateTimestamp: (Int, Long) -> Unit,
    onOpenEnhancedWords: (Int) -> Unit,
    onInsertAfter: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingTsIndex by remember { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = { editingTsIndex = index },
                            label = {
                                Text(
                                    text = if (line.timestampMs >= 0L) LrcParser.formatTimestampMs(line.timestampMs) else "--:--.--",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                        IconButton(onClick = { onSeekToLine(index) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Ir a esta línea", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onStampNow(index) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = "Usar tiempo actual", modifier = Modifier.size(18.dp))
                        }
                        TextButton(onClick = { onNudgeTimestamp(index, -100L) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text("-0.1s", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { onNudgeTimestamp(index, 100L) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text("+0.1s", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.weight(1f))
                        AssistChip(
                            onClick = { onOpenEnhancedWords(index) },
                            label = {
                                Text(
                                    text = if (line.isEnhanced) "ELRC ✓" else "ELRC",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = line.text,
                            onValueChange = { onUpdateText(index, it) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onInsertAfter(index) }) {
                            Icon(Icons.Default.Add, contentDescription = "Insertar línea debajo")
                        }
                        IconButton(onClick = { onDelete(index) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar línea")
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { onInsertAfter(lines.lastIndex) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Agregar nueva línea")
            }
        }
    }

    editingTsIndex?.let { idx ->
        val currentLine = lines.getOrNull(idx)
        if (currentLine != null) {
            var tsText by remember(idx) {
                mutableStateOf(
                    if (currentLine.timestampMs >= 0L) LrcParser.formatTimestampMs(currentLine.timestampMs) else "00:00.00"
                )
            }
            val parsedMs = LrcParser.parseTimestampInput(tsText)
            AlertDialog(
                onDismissRequest = { editingTsIndex = null },
                title = { Text("Editar timestamp (mm:ss.xx)") },
                text = {
                    OutlinedTextField(
                        value = tsText,
                        onValueChange = { tsText = it },
                        singleLine = true,
                        isError = parsedMs == null,
                        supportingText = {
                            if (parsedMs == null) Text("Formato válido: 01:23.45")
                        }
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (parsedMs != null) {
                                onUpdateTimestamp(idx, parsedMs)
                                editingTsIndex = null
                            }
                        },
                        enabled = parsedMs != null
                    ) { Text("Aplicar") }
                },
                dismissButton = {
                    TextButton(onClick = { editingTsIndex = null }) { Text("Cancelar") }
                }
            )
        }
    }
}

@Composable
private fun RawTextEditorPane(
    rawText: String,
    onTextChange: (String) -> Unit,
    onApplyToLines: () -> Unit,
    onStripTimestamps: () -> Unit,
    onAiSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(onClick = onApplyToLines, modifier = Modifier.weight(1f)) {
                Text("Aplicar a líneas", maxLines = 1)
            }
            OutlinedButton(onClick = onStripTimestamps, modifier = Modifier.weight(1f)) {
                Text("Quitar tiempos", maxLines = 1)
            }
        }

        OutlinedButton(
            onClick = onAiSyncClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Autosincronizar esta letra con IA")
        }

        OutlinedTextField(
            value = rawText,
            onValueChange = onTextChange,
            placeholder = { Text("Pega aquí la letra plana o formato LRC / Enhanced LRC…") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
private fun EnhancedWordsDialog(
    line: LrcLine,
    currentPlaybackMs: Long,
    onDismiss: () -> Unit,
    onSaveWords: (List<LrcWord>) -> Unit
) {
    var words by remember(line) { mutableStateOf(line.words) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enhanced LRC (Palabra por palabra)") },
        text = {
            Column(
                modifier = Modifier
                    .height(340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Ajusta el tiempo de inicio (<mm:ss.xx>) de cada palabra:",
                    style = MaterialTheme.typography.labelSmall,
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
                                    it[idx] = w.copy(timestampMs = currentPlaybackMs)
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = "Tiempo actual", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSaveWords(words) }) { Text("Aplicar ELRC") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
