package com.xpidermetal.app.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.BuildConfig
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.AppLanguage
import com.xpidermetal.app.core.model.CustomThemePalette
import com.xpidermetal.app.core.model.DarkModePreference
import com.xpidermetal.app.core.model.ThemeMode

private val AccentSwatches: List<Long> = listOf(
    0xFFDC2626, // Crimson
    0xFFEF4444, // Blood Red
    0xFFF97316, // Ember Orange
    0xFFEAB308, // Brass Gold
    0xFF84CC16, // Toxic Green
    0xFF10B981, // Venom Emerald
    0xFF06B6D4, // Frost Cyan
    0xFF3B82F6, // Steel Blue
    0xFFA855F7, // Doom Violet
    0xFFEC4899, // Neon Magenta
    0xFFE2E8F0  // Bone Silver
)

@Composable
internal fun AppearanceSettings(viewModel: SettingsViewModel) {
    val theme by viewModel.themeConfig.collectAsStateWithLifecycle()

    Column {
        val modes = listOf(
            ThemeMode.NOTHING to stringResource(R.string.theme_nothing),
            ThemeMode.AMOLED_DYNAMIC to stringResource(R.string.theme_amoled_dynamic),
            ThemeMode.MATERIAL_YOU to stringResource(R.string.theme_material_you),
            ThemeMode.METAL_DARK to stringResource(R.string.theme_metal_dark),
            ThemeMode.CUSTOM to stringResource(R.string.theme_custom)
        )
        modes.forEach { (mode, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setThemeMode(mode) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = theme.mode == mode,
                    onClick = { viewModel.setThemeMode(mode) }
                )
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }

        if (theme.mode in setOf(ThemeMode.NOTHING, ThemeMode.AMOLED_DYNAMIC, ThemeMode.MATERIAL_YOU)) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DarkModePreference.entries.forEach { pref ->
                    FilterChip(
                        selected = theme.darkMode == pref,
                        onClick = { viewModel.setDarkMode(pref) },
                        label = {
                            Text(
                                when (pref) {
                                    DarkModePreference.DARK -> stringResource(R.string.dark_mode_dark)
                                    DarkModePreference.LIGHT -> stringResource(R.string.dark_mode_light)
                                    DarkModePreference.SYSTEM -> stringResource(R.string.follow_system)
                                }
                            )
                        }
                    )
                }
            }
        }

        if (theme.mode == ThemeMode.CUSTOM) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.preset_palettes), style = MaterialTheme.typography.labelSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CustomThemePalette.Presets.forEach { preset ->
                    FilterChip(
                        selected = theme.customPalette.name == preset.name,
                        onClick = { viewModel.setCustomPalette(preset) },
                        label = { Text(preset.name) }
                    )
                }
            }

            Text(stringResource(R.string.accent_color), style = MaterialTheme.typography.labelSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentSwatches.forEach { argb ->
                    val selected = theme.customPalette.primaryArgb == argb
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Gray,
                                shape = CircleShape
                            )
                            .clickable {
                                viewModel.setCustomPalette(
                                    theme.customPalette.copy(
                                        name = "Personalizado",
                                        primaryArgb = argb
                                    )
                                )
                            }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.amoled_background), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = theme.customPalette.isDark,
                    onCheckedChange = { dark ->
                        viewModel.setCustomPalette(
                            theme.customPalette.copy(
                                name = "Personalizado",
                                isDark = dark,
                                backgroundArgb = if (dark) 0xFF000000 else 0xFFF8FAFC,
                                surfaceArgb = if (dark) 0xFF121216 else 0xFFFFFFFF
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun LanguageSettings(viewModel: SettingsViewModel) {
    val theme by viewModel.themeConfig.collectAsStateWithLifecycle()

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { lang ->
            FilterChip(
                selected = theme.language == lang,
                onClick = { viewModel.setLanguage(lang) },
                label = {
                    Text(
                        when (lang) {
                            AppLanguage.SYSTEM -> stringResource(R.string.follow_system)
                            AppLanguage.SPANISH -> "Español"
                            AppLanguage.ENGLISH -> "English"
                        }
                    )
                }
            )
        }
    }
}

@Composable
internal fun FolderSettings(viewModel: SettingsViewModel, onRequestFileAccess: () -> Unit, onRequestAddSafFolder: () -> Unit) {
    val safFolders by viewModel.safFolders.collectAsStateWithLifecycle()
    val hasFullAccess by viewModel.hasFullFileAccess.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val scanMessage by viewModel.scanMessage.collectAsStateWithLifecycle()

    Column {
        Text(
            text = stringResource(R.string.scan_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = viewModel::scanLibrary, enabled = !isScanning) {
            Text(stringResource(if (isScanning) R.string.scanning else R.string.scan_library))
        }
        scanMessage?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(24.dp))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Text(
                text = stringResource(if (hasFullAccess) R.string.file_access_on else R.string.file_access_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            if (hasFullAccess) {
                OutlinedButton(onClick = onRequestFileAccess) { Text(stringResource(R.string.file_access_change)) }
            } else {
                Button(onClick = onRequestFileAccess) { Text(stringResource(R.string.file_access_allow)) }
            }
            Spacer(Modifier.height(24.dp))
        }
        Text(
            text = stringResource(R.string.settings_saf_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onRequestAddSafFolder) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_saf_add))
        }

        if (safFolders.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            safFolders.forEach { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(folder.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = folder.relativePathHint.ifBlank { folder.treeUri },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { viewModel.removeSafFolder(folder.treeUri) }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.revoke_folder))
                    }
                }
            }
        }
    }
}

@Composable
internal fun LyricsSettingsContent(viewModel: SettingsViewModel) {
    val lyricsSettings by viewModel.lyricsSettings.collectAsStateWithLifecycle()

    GroupLabel(stringResource(R.string.lyrics_save_where))
    listOf(
        LyricsSaveTarget.BOTH to R.string.lyrics_save_both,
        LyricsSaveTarget.EMBED_AUDIO to R.string.lyrics_save_song,
        LyricsSaveTarget.LRC_FILE to R.string.lyrics_save_file
    ).forEach { (target, label) ->
        Row(
            modifier = Modifier.fillMaxWidth().clickable { viewModel.setLyricsSaveTarget(target) }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = lyricsSettings.saveTarget == target, onClick = { viewModel.setLyricsSaveTarget(target) })
            Spacer(Modifier.width(8.dp))
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        }
    }

    GroupLabel(stringResource(R.string.lyrics_save_search), Modifier.padding(top = 16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_headless), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.settings_headless_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = lyricsSettings.enableHeadlessScraperByDefault,
            onCheckedChange = viewModel::setEnableHeadlessScraper
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_sylt), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.settings_sylt_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = lyricsSettings.writeId3SyltFrame,
            onCheckedChange = viewModel::setWriteId3SyltFrame
        )
    }

    SecretTextField(
        value = lyricsSettings.musixmatchApiKey,
        onValueChange = viewModel::setMusixmatchApiKey,
        label = stringResource(R.string.settings_musixmatch_key)
    )

    SecretTextField(
        value = lyricsSettings.geniusAccessToken,
        onValueChange = viewModel::setGeniusAccessToken,
        label = stringResource(R.string.settings_genius_token)
    )

    GroupLabel(stringResource(R.string.settings_lyrics_sites), Modifier.padding(top = 16.dp))
    LyricsSitesSettings(viewModel)
}

@Composable
private fun LyricsSitesSettings(viewModel: SettingsViewModel) {
    val lyricsSettings by viewModel.lyricsSettings.collectAsStateWithLifecycle()

    var showAddSiteDialog by remember { mutableStateOf(false) }

    lyricsSettings.scraperSites.forEach { site ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(site.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = site.searchUrlTemplate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (!site.isBuiltIn) {
                IconButton(onClick = { viewModel.removeCustomScraperSite(site.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.settings_delete_site))
                }
            }
            Switch(
                checked = site.enabled,
                onCheckedChange = { viewModel.toggleScraperSite(site.id, it) }
            )
        }
    }

    OutlinedButton(onClick = { showAddSiteDialog = true }) {
        Icon(Icons.Default.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.settings_add_site))
    }

    if (showAddSiteDialog) {
        var siteName by remember { mutableStateOf("") }
        var urlTemplate by remember { mutableStateOf("https://") }
        var cssSelector by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            title = { Text(stringResource(R.string.site_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = siteName,
                        onValueChange = { siteName = it },
                        label = { Text(stringResource(R.string.site_name)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = urlTemplate,
                        onValueChange = { urlTemplate = it },
                        label = { Text(stringResource(R.string.site_url)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = cssSelector,
                        onValueChange = { cssSelector = it },
                        label = { Text(stringResource(R.string.site_css)) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCustomScraperSite(siteName, urlTemplate, cssSelector)
                        showAddSiteDialog = false
                    },
                    enabled = siteName.isNotBlank() && urlTemplate.startsWith("http")
                ) {
                    Text(stringResource(R.string.add))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
internal fun AiSyncSettingsContent(viewModel: SettingsViewModel) {
    val aiSettings by viewModel.aiSyncSettings.collectAsStateWithLifecycle()

    GroupLabel(stringResource(R.string.settings_default_engine))
    AiSyncEngine.entries.forEach { engine ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.setAiSyncEngine(engine) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = aiSettings.preferredEngine == engine,
                onClick = { viewModel.setAiSyncEngine(engine) }
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(engine.nameRes), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(engine.subtitleRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.settings_enhanced),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = aiSettings.generateEnhancedWordTimings,
            onCheckedChange = viewModel::setAiEnhancedWords
        )
    }

    GroupLabel("Gemini")
    SecretTextField(
        value = aiSettings.geminiApiKey,
        onValueChange = viewModel::setGeminiApiKey,
        label = stringResource(R.string.settings_gemini_key)
    )
    SettingTextField(
        value = aiSettings.geminiModel,
        onValueChange = viewModel::setGeminiModel,
        label = stringResource(R.string.settings_gemini_model)
    )
    GroupLabel("OpenAI")
    SecretTextField(
        value = aiSettings.openAiApiKey,
        onValueChange = viewModel::setOpenAiApiKey,
        label = stringResource(R.string.settings_openai_key)
    )
    GroupLabel("WhisperX")
    SettingTextField(
        value = aiSettings.whisperXServerUrl,
        onValueChange = viewModel::setWhisperXServerUrl,
        label = stringResource(R.string.settings_whisperx_url)
    )
    SecretTextField(
        value = aiSettings.whisperXAuthToken,
        onValueChange = viewModel::setWhisperXAuthToken,
        label = stringResource(R.string.settings_whisperx_token)
    )
}

@Composable
internal fun LocalModelSettings(viewModel: SettingsViewModel) {
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()

    localModels.forEach { model ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(model.spec.displayName, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (model.isInstalled) {
                            stringResource(R.string.model_installed, model.installedSizeBytes / (1024 * 1024))
                        } else {
                            "~${model.spec.approxSizeMb} MB • ${stringResource(model.spec.descriptionRes)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (model.isInstalled) {
                    IconButton(onClick = { viewModel.deleteLocalModel(model.spec.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete_model))
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.downloadLocalModel(model.spec.id) },
                        enabled = !model.isDownloading
                    ) {
                        Icon(Icons.Default.Download, contentDescription = stringResource(R.string.download_model))
                    }
                }
            }
            if (model.isDownloading) {
                LinearProgressIndicator(
                    progress = { model.downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                )
            }
            model.error?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

@Composable
internal fun AboutContent() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.about_logo),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        ComponentList()
    }
}

@Composable
internal fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 12.dp)
    )
}

/**
 * Shows what is being typed instead of waiting for it to come back from storage, which would move
 * the cursor or lose letters.
 */
@Composable
internal fun SettingTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    var draft by remember { mutableStateOf<String?>(null) }
    OutlinedTextField(
        value = draft ?: value,
        onValueChange = {
            draft = it
            onValueChange(it)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun SecretTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String
) {
    var isVisible by remember { mutableStateOf(false) }
    SettingTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        // Also keeps the key out of the keyboard's suggestions
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { isVisible = !isVisible }) {
                Icon(
                    imageVector = if (isVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(if (isVisible) R.string.hide_key else R.string.show_key)
                )
            }
        }
    )
}
