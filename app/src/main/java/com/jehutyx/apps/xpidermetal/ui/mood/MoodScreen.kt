package com.jehutyx.apps.xpidermetal.ui.mood

import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.web.GeminiPage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.MoodSource
import com.jehutyx.apps.xpidermetal.core.model.moodSource
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.data.ai.OllamaClient
import com.jehutyx.apps.xpidermetal.ui.components.SongLabel
import com.jehutyx.apps.xpidermetal.ui.library.SectionActions
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.settings.AiSettingsContent
import com.jehutyx.apps.xpidermetal.ui.settings.shortName
import com.jehutyx.apps.xpidermetal.ui.settings.AiNotice
import com.jehutyx.apps.xpidermetal.ui.settings.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoodScreen(
    viewModel: MoodViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenGemini: (GeminiPage) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current by viewModel.current.collectAsStateWithLifecycle()
    val source by viewModel.source.collectAsStateWithLifecycle()
    val acceptedAis by viewModel.acceptedAis.collectAsStateWithLifecycle()
    val settings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val asked = source
    val isReady = asked != null && settings?.isReadyFor(asked) ?: true
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    var askFor by remember { mutableStateOf<MoodSource?>(null) }
    var showSetup by remember { mutableStateOf(false) }
    val playlist = state.playlist
    val mood = playlist?.detected?.mood ?: current?.mood
    val engine = settings?.preferredEngine ?: AiSyncEngine.GEMINI_AUDIO

    // With another screen or another app in front, the user is told when it is ready
    LifecycleStartEffect(Unit) {
        viewModel.setScreenShown(true)
        onStopOrDispose { viewModel.setScreenShown(false) }
    }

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
                    MoodHeader(mood)
                    if (playlist != null) {
                        Text(
                            playlist.reason ?: stringResource(R.string.mood_from, playlist.songsHeard),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        playlist.usage?.let {
                            Text(
                                stringResource(R.string.gemini_tokens_used, it.total, it.input, it.output),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectableChip(source == MoodSource.PHONE, stringResource(R.string.mood_source_phone)) { viewModel.chooseAi(false) }
                        // Only one: the AI that is chosen in Settings
                        SelectableChip(source != MoodSource.PHONE, stringResource(R.string.mood_source_ai, stringResource(engine.shortName))) {
                            val ai = engine.moodSource
                            if (ai == null || ai in acceptedAis) viewModel.chooseAi(true) else askFor = ai
                        }
                    }
                    MoodNotice(source, settings)
                    if (source != MoodSource.PHONE) {
                        TextButton(onClick = { showSetup = true }) {
                            Text(stringResource(R.string.mood_open_ai_settings))
                        }
                    }
                    Button(
                        onClick = {
                            // It may be another one than the one that was accepted
                            if (asked != null && asked.usesAi && asked !in acceptedAis) askFor = asked
                            else if (asked != null) viewModel.detect(asked, locale)
                        },
                        enabled = !state.isWorking && isReady,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(if (playlist == null) R.string.mood_detect else R.string.mood_again)) }
                    if (state.isWorking) {
                        if (state.total > 0) {
                            LinearProgressIndicator(progress = { state.done / state.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            stringResource(R.string.mood_working) + " " + stringResource(R.string.mood_can_leave),
                            style = MaterialTheme.typography.bodyMedium
                        )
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

    if (showSetup) AiSetupSheet(onOpenGemini, onDismiss = { showSetup = false })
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

/** The same settings of the AI, without having to leave. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiSetupSheet(onOpenGemini: (GeminiPage) -> Unit, onDismiss: () -> Unit) {
    val viewModel: SettingsViewModel = hiltViewModel()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AiSettingsContent(viewModel, onOpenGemini)
        }
    }
}

@Composable
private fun MoodHeader(mood: Mood?) {
    Box(modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp))) {
        MoodScene(mood, Modifier.fillMaxSize())
        // The scenes have any color, and the text has to be read on all of them
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text(stringResource(R.string.mood_yours).uppercase(), style = MaterialTheme.typography.labelMedium, color = Color.White)
            Text(stringResource(mood.label), style = MaterialTheme.typography.displaySmall, color = Color.White)
        }
    }
}

/** Always in sight: whether there is AI behind the result, and what leaves the phone. */
@Composable
private fun MoodNotice(source: MoodSource?, settings: AiSyncSettings?) {
    val text = if (source == null) stringResource(R.string.mood_ai_only_listens) else if (source.usesAi) source.warning() else {
        stringResource(R.string.mood_source_phone_desc) + " " + stringResource(R.string.mood_phone_warning)
    }
    val isCloud = source == MoodSource.OLLAMA && OllamaClient.isCloudName(settings?.ollamaMoodModel.orEmpty())
    AiNotice(text = if (isCloud) text + " " + stringResource(R.string.ollama_cloud_warning) else text, isAi = source != MoodSource.PHONE)
}

@Composable
private fun MoodSource.warning(): String =
    stringResource(
        when (this) {
            MoodSource.OLLAMA -> R.string.mood_ollama_warning
            MoodSource.LOCAL_APP -> R.string.mood_local_app_warning
            MoodSource.OPENAI -> R.string.mood_openai_warning
            else -> R.string.mood_ai_warning
        }
    )
