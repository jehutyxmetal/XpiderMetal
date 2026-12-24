package com.xpidermetal.app.ui.settings

import com.xpidermetal.app.ui.web.GeminiPage
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.GeminiUsage
import com.xpidermetal.app.data.ai.OllamaModel
import com.xpidermetal.app.ui.library.SelectableChip
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** First which AI, and then only what that one needs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiSettingsContent(viewModel: SettingsViewModel, onOpenGemini: (GeminiPage) -> Unit) {
    val settings by viewModel.aiSyncSettings.collectAsStateWithLifecycle()
    val engine = settings.preferredEngine

    Text(
        text = stringResource(R.string.ai_mode_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AiSyncEngine.entries.forEach { SelectableChip(it == engine, stringResource(it.shortName)) { viewModel.setAiSyncEngine(it) } }
    }
    Column {
        Text(stringResource(engine.nameRes), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(engine.subtitleRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    AiNotice(text = stringResource(engine.notice), isAi = engine != AiSyncEngine.LOCAL_ON_DEVICE)
    AiEngineFields(engine, viewModel, onOpenGemini)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(settings.generateEnhancedWordTimings, role = Role.Switch, onValueChange = viewModel::setAiEnhancedWords)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.settings_enhanced), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Switch(checked = settings.generateEnhancedWordTimings, onCheckedChange = null)
    }
}

/** What [engine] needs to work. */
@Composable
private fun AiEngineFields(engine: AiSyncEngine, viewModel: SettingsViewModel, onOpenGemini: (GeminiPage) -> Unit) {
    val settings by viewModel.aiSyncSettings.collectAsStateWithLifecycle()
    when (engine) {
        AiSyncEngine.GEMINI_AUDIO -> {
            SecretTextField(settings.geminiApiKey, viewModel::setGeminiApiKey, stringResource(R.string.settings_gemini_key))
            SettingTextField(settings.geminiModel, viewModel::setGeminiModel, stringResource(R.string.settings_gemini_model))
            GeminiUsageSection(viewModel, onOpenGemini)
        }
        AiSyncEngine.OPENAI_WHISPER ->
            SecretTextField(settings.openAiApiKey, viewModel::setOpenAiApiKey, stringResource(R.string.settings_openai_key))
        AiSyncEngine.OLLAMA -> OllamaFields(viewModel)
        AiSyncEngine.WHISPERX_SERVER -> {
            SettingTextField(settings.whisperXServerUrl, viewModel::setWhisperXServerUrl, stringResource(R.string.settings_whisperx_url))
            SecretTextField(settings.whisperXAuthToken, viewModel::setWhisperXAuthToken, stringResource(R.string.settings_whisperx_token))
        }
        AiSyncEngine.LOCAL_ON_DEVICE -> {
            GroupLabel(stringResource(R.string.settings_models))
            LocalModelSettings(viewModel)
        }
    }
}

/** The tokens that Gemini has told. The credit left is only on its website: Google documents no API for it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiUsageSection(viewModel: SettingsViewModel, onOpenGemini: (GeminiPage) -> Unit) {
    val usage by viewModel.geminiUsage.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]

    GroupLabel(stringResource(R.string.gemini_usage))
    usage?.let { totals ->
        val last = totals.last
        if (last == null) {
            Text(stringResource(R.string.gemini_usage_none), style = MaterialTheme.typography.bodyMedium)
        } else {
            val since = Instant.ofEpochMilli(totals.sinceMs).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
            TokenCount(stringResource(R.string.gemini_usage_last), last)
            TokenCount(pluralStringResource(R.plurals.gemini_usage_since, totals.requests, totals.requests, since), totals.tokens)
        }
    }
    Text(
        text = stringResource(R.string.gemini_usage_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GeminiPage.entries.forEach { page ->
            OutlinedButton(onClick = { onOpenGemini(page) }) { Text(stringResource(page.title)) }
        }
    }
}

@Composable
private fun TokenCount(label: String, usage: GeminiUsage) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(R.string.gemini_tokens_used, usage.total, usage.input, usage.output),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun OllamaFields(viewModel: SettingsViewModel) {
    val settings by viewModel.aiSyncSettings.collectAsStateWithLifecycle()
    val server by viewModel.ollamaServer.collectAsStateWithLifecycle()
    // To choose a model without having to ask for them each time
    LaunchedEffect(settings.ollamaUrl.isNotBlank()) {
        if (settings.ollamaUrl.isNotBlank() && server == OllamaServerState.Unknown) viewModel.findOllamaModels()
    }

    SettingTextField(
        value = settings.ollamaUrl,
        onValueChange = viewModel::setOllamaUrl,
        label = stringResource(R.string.ollama_url),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
    )
    Text(
        text = stringResource(R.string.ollama_url_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OutlinedButton(
        onClick = viewModel::findOllamaModels,
        enabled = settings.ollamaUrl.isNotBlank() && server != OllamaServerState.Asking,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(if (server == OllamaServerState.Asking) R.string.ollama_connecting else R.string.ollama_connect)) }

    val models = (server as? OllamaServerState.Ready)?.models
    when (val current = server) {
        is OllamaServerState.Failed -> Text(current.message, color = MaterialTheme.colorScheme.error)
        is OllamaServerState.Ready -> Text(
            text = if (current.models.isEmpty()) stringResource(R.string.ollama_no_models) else {
                pluralStringResource(R.plurals.ollama_connected, current.models.size, current.models.size)
            },
            style = MaterialTheme.typography.bodyMedium
        )
        else -> Unit
    }
    ModelPicker(
        label = stringResource(R.string.ollama_lyrics_model),
        selected = settings.ollamaLyricsModel,
        models = models?.filter { it.hears },
        missing = R.string.ollama_no_audio_model,
        onSelect = viewModel::setOllamaLyricsModel
    )
    ModelPicker(
        label = stringResource(R.string.ollama_mood_model),
        selected = settings.ollamaMoodModel,
        models = models?.filter { it.writes },
        missing = R.string.ollama_no_text_model,
        onSelect = viewModel::setOllamaMoodModel
    )
}

/** [models] is null until the server tells them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPicker(
    label: String,
    selected: String,
    models: List<OllamaModel>?,
    @StringRes missing: Int,
    onSelect: (String) -> Unit
) {
    var isOpen by remember { mutableStateOf(false) }
    val options = models.orEmpty()
    ExposedDropdownMenuBox(expanded = isOpen, onExpandedChange = { isOpen = it && options.isNotEmpty() }) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            enabled = options.isNotEmpty() || selected.isNotEmpty(),
            label = { Text(label) },
            supportingText = when {
                models != null && options.isEmpty() -> ({ Text(stringResource(missing)) })
                models != null && selected.isNotEmpty() && options.none { it.name == selected } ->
                    ({ Text(stringResource(R.string.ollama_model_gone), color = MaterialTheme.colorScheme.error) })
                else -> null
            },
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isOpen) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            options.forEach { model ->
                DropdownMenuItem(
                    text = { Text(if (model.isCloud) stringResource(R.string.ollama_cloud_model, model.name) else model.name) },
                    onClick = {
                        onSelect(model.name)
                        isOpen = false
                    }
                )
            }
        }
    }
}

/** Whether there is AI behind something, and what leaves the phone. */
@Composable
internal fun AiNotice(text: String, isAi: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (isAi) colors.onSurface else colors.outlineVariant)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(if (isAi) Icons.Outlined.WarningAmber else Icons.Outlined.Info, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@get:StringRes
internal val AiSyncEngine.shortName: Int
    get() = when (this) {
        AiSyncEngine.GEMINI_AUDIO -> R.string.engine_gemini_short
        AiSyncEngine.OPENAI_WHISPER -> R.string.engine_openai_short
        AiSyncEngine.OLLAMA -> R.string.engine_ollama_short
        AiSyncEngine.WHISPERX_SERVER -> R.string.engine_whisperx_short
        AiSyncEngine.LOCAL_ON_DEVICE -> R.string.engine_local_short
    }

@get:StringRes
private val AiSyncEngine.notice: Int
    get() = when (this) {
        AiSyncEngine.GEMINI_AUDIO -> R.string.engine_gemini_notice
        AiSyncEngine.OPENAI_WHISPER -> R.string.engine_openai_notice
        AiSyncEngine.OLLAMA -> R.string.engine_ollama_notice
        AiSyncEngine.WHISPERX_SERVER -> R.string.engine_whisperx_notice
        AiSyncEngine.LOCAL_ON_DEVICE -> R.string.engine_local_notice
    }
