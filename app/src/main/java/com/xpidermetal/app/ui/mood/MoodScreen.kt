package com.xpidermetal.app.ui.mood

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.MoodSource
import com.xpidermetal.app.data.ai.OllamaClient
import com.xpidermetal.app.ui.components.SongLabel
import com.xpidermetal.app.ui.library.SectionActions
import com.xpidermetal.app.ui.library.SelectableChip
import com.xpidermetal.app.ui.settings.AiEngineFields
import com.xpidermetal.app.ui.settings.AiNotice
import com.xpidermetal.app.ui.settings.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoodScreen(viewModel: MoodViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current by viewModel.current.collectAsStateWithLifecycle()
    val source by viewModel.source.collectAsStateWithLifecycle()
    val acceptedAis by viewModel.acceptedAis.collectAsStateWithLifecycle()
    val settings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val isReady = settings?.isReadyFor(source) ?: true
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    var askFor by remember { mutableStateOf<MoodSource?>(null) }
    var showSetup by remember { mutableStateOf(false) }
    val playlist = state.playlist
    val mood = playlist?.detected?.mood ?: current?.mood

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.mood_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        )
        LazyColumn(
            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(mood.icon, contentDescription = null, modifier = Modifier.size(56.dp))
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                stringResource(R.string.mood_yours).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(stringResource(mood.label), style = MaterialTheme.typography.displaySmall)
                        }
                    }
                    if (playlist != null) {
                        Text(
                            playlist.reason ?: stringResource(R.string.mood_from, playlist.songsHeard),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoodSource.entries.forEach { option ->
                            SelectableChip(source == option, stringResource(option.label)) {
                                if (!option.usesAi || option in acceptedAis) viewModel.chooseSource(option) else askFor = option
                            }
                        }
                    }
                    MoodNotice(source, settings)
                    if (source.usesAi) {
                        TextButton(onClick = { showSetup = true }) {
                            Text(stringResource(if (source == MoodSource.OLLAMA) R.string.mood_open_ollama else R.string.mood_open_ai_settings))
                        }
                    }
                    Button(
                        onClick = { viewModel.detect(locale) },
                        enabled = !state.isWorking && isReady,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(if (playlist == null) R.string.mood_detect else R.string.mood_again)) }
                    if (state.isWorking) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.mood_working), style = MaterialTheme.typography.bodyMedium)
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    progress?.takeIf { source == MoodSource.PHONE }?.let {
                        Text(
                            stringResource(R.string.mood_measured, it.done, it.total),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.savedAs?.let { Text(stringResource(R.string.mood_saved, it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
            val tracks = playlist?.tracks.orEmpty()
            if (tracks.isNotEmpty()) {
                item {
                    val name = stringResource(mood.label)
                    SectionActions(
                        isEnabled = true,
                        onPlay = { isShuffled ->
                            if (isShuffled) viewModel.playerController.playShuffled(tracks) else viewModel.playerController.playInOrder(tracks)
                            onOpenNowPlaying()
                        }
                    ) {
                        TextButton(onClick = { viewModel.save(name) }, enabled = state.savedAs == null) {
                            Text(stringResource(R.string.mood_save).uppercase(), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    SongLabel(
                        track.title, "${track.artist} · ${track.genre}", track.albumArtUri,
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.playerController.playTracks(tracks, index)
                                onOpenNowPlaying()
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    if (showSetup && source.usesAi) AiSetupSheet(source, onDismiss = { showSetup = false })
    askFor?.let { asked ->
        AlertDialog(
            onDismissRequest = { askFor = null },
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null) },
            title = { Text(stringResource(R.string.mood_ai_dialog_title)) },
            text = { Text(asked.warning()) },
            confirmButton = {
                TextButton(onClick = {
                    askFor = null
                    viewModel.acceptAi(asked)
                }) { Text(stringResource(R.string.mood_ai_accept)) }
            },
            dismissButton = { TextButton(onClick = { askFor = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** The settings of the AI without having to leave, whichever one the lyrics use. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiSetupSheet(source: MoodSource, onDismiss: () -> Unit) {
    val viewModel: SettingsViewModel = hiltViewModel()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AiEngineFields(if (source == MoodSource.OLLAMA) AiSyncEngine.OLLAMA else AiSyncEngine.GEMINI_AUDIO, viewModel)
        }
    }
}

/** Always in sight: whether there is AI behind the result, and what leaves the phone. */
@Composable
private fun MoodNotice(source: MoodSource, settings: AiSyncSettings?) {
    val text = if (source.usesAi) source.warning() else {
        stringResource(R.string.mood_source_phone_desc) + " " + stringResource(R.string.mood_phone_warning)
    }
    val isCloud = source == MoodSource.OLLAMA && OllamaClient.isCloudName(settings?.ollamaMoodModel.orEmpty())
    AiNotice(text = if (isCloud) text + " " + stringResource(R.string.ollama_cloud_warning) else text, isAi = source.usesAi)
}

@Composable
private fun MoodSource.warning(): String =
    stringResource(if (this == MoodSource.OLLAMA) R.string.mood_ollama_warning else R.string.mood_ai_warning)
