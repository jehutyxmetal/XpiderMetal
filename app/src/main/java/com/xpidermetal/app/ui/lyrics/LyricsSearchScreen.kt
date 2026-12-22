package com.xpidermetal.app.ui.lyrics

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.core.model.LyricsCandidate
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.util.DurationFormatter
import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.ui.theme.LocalXpiderTokens
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearchScreen(
    trackId: Long,
    viewModel: LyricsSearchViewModel,
    onBack: () -> Unit,
    onOpenWebBrowser: (Long) -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val state by viewModel.searchState.collectAsStateWithLifecycle()
    val tokens = LocalXpiderTokens.current

    LaunchedEffect(trackId) {
        if (state.track?.id != trackId) {
            viewModel.loadTrackById(trackId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Buscar letras", maxLines = 1)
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
                    IconButton(onClick = { onOpenWebBrowser(trackId) }) {
                        Icon(Icons.Default.Language, contentDescription = "Navegador web integrado")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Editable search fields (helpful for underground metal / split / remastered tags)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.artistQuery,
                    onValueChange = viewModel::updateArtistQuery,
                    label = { Text("Banda / Artista") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.titleQuery,
                    onValueChange = viewModel::updateTitleQuery,
                    label = { Text("Canción") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = viewModel::runSearch,
                    enabled = !state.isSearching,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Buscar en fuentes")
                }
                OutlinedButton(
                    onClick = { onOpenWebBrowser(trackId) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Navegador web")
                }
            }

            if (state.isSearching || state.isSaving) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.statusMessage?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(msg, style = MaterialTheme.typography.bodyMedium)
                        if (state.needsSafFolderPath != null) {
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onRequestAddSafFolder) {
                                Text("Autorizar carpeta SAF ahora")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (state.candidates.isEmpty() && !state.isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No se encontraron coincidencias automáticas.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { onOpenWebBrowser(trackId) }) {
                            Text("Buscar en Genius / Metal-Archives / Web")
                        }
                    }
                }
            } else {
                val trackDurSec = ((state.track?.durationMs ?: 0L) / 1000L).toInt()
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(state.candidates, key = { "${it.source}:${it.id}" }) { candidate ->
                        CandidateCard(
                            candidate = candidate,
                            trackDurationSec = trackDurSec,
                            syncedColor = tokens.badgeSyncedColor,
                            plainColor = tokens.badgePlainColor,
                            onPreview = { viewModel.selectCandidateForPreview(candidate) },
                            onSaveDirect = { viewModel.requestSaveContent(candidate.bestContent) }
                        )
                    }
                }
            }
        }
    }

    // Candidate preview dialog
    state.selectedForPreview?.let { cand ->
        AlertDialog(
            onDismissRequest = { viewModel.selectCandidateForPreview(null) },
            title = {
                Column {
                    Text(cand.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${cand.artist} • ${cand.sourceLabel} (${if (cand.isSynced) "Sincronizada" else "Solo texto"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .height(340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = cand.bestContent,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.requestSaveContent(cand.bestContent) }) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.selectCandidateForPreview(null) }) {
                    Text("Cerrar")
                }
            }
        )
    }

    // Save Target prompt (asked on every download per user specification)
    if (state.pendingSaveContent != null) {
        SaveTargetDialog(
            formatLabel = state.track?.format?.displayLabel ?: "Audio",
            onDismiss = viewModel::cancelPendingSave,
            onSelectTarget = viewModel::confirmSave
        )
    }
}

@Composable
private fun CandidateCard(
    candidate: LyricsCandidate,
    trackDurationSec: Int,
    syncedColor: androidx.compose.ui.graphics.Color,
    plainColor: androidx.compose.ui.graphics.Color,
    onPreview: () -> Unit,
    onSaveDirect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = candidate.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(candidate.artist)
                            if (candidate.album.isNotBlank()) append(" • ${candidate.album}")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onSaveDirect) {
                    Icon(Icons.Default.Save, contentDescription = "Guardar letra")
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = onPreview,
                    label = { Text(candidate.sourceLabel, style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = onPreview,
                    label = {
                        Text(
                            text = if (candidate.isSynced) "SINCRONIZADA" else "SOLO TEXTO",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (candidate.isSynced) syncedColor else plainColor
                        )
                    }
                )
                candidate.durationSec?.takeIf { it > 0 }?.let { dur ->
                    val diff = if (trackDurationSec > 0) abs(dur - trackDurationSec) else 0
                    val ok = MetalQueryNormalizer.isWithinDurationTolerance(trackDurationSec, dur, 5)
                    AssistChip(
                        onClick = onPreview,
                        label = {
                            Text(
                                text = "${DurationFormatter.formatMs(dur * 1000L)}${if (trackDurationSec > 0) " (${if (ok) "±${diff}s" else "⚠${diff}s"})" else ""}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = candidate.bestContent.lines().take(3).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SaveTargetDialog(
    formatLabel: String,
    onDismiss: () -> Unit,
    onSelectTarget: (LyricsSaveTarget) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Cómo deseas guardar esta letra?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSelectTarget(LyricsSaveTarget.LRC_FILE) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar archivo .lrc junto a la canción")
                }
                Button(
                    onClick = { onSelectTarget(LyricsSaveTarget.EMBED_AUDIO) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Incrustar dentro del archivo $formatLabel")
                }
                OutlinedButton(
                    onClick = { onSelectTarget(LyricsSaveTarget.BOTH) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar ambos (.lrc + incrustado)")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
