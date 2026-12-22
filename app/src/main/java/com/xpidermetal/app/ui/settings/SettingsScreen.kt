package com.xpidermetal.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncEngine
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onRequestAddSafFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme by viewModel.themeConfig.collectAsStateWithLifecycle()
    val safFolders by viewModel.safFolders.collectAsStateWithLifecycle()
    val lyricsSettings by viewModel.lyricsSettings.collectAsStateWithLifecycle()
    val aiSettings by viewModel.aiSyncSettings.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()

    var showAddSiteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopAppBar(title = { Text(stringResource(R.string.settings_title)) })

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Theme Mode & Custom Color Picker
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_theme_section), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    val modes = listOf(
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

                    if (theme.mode == ThemeMode.AMOLED_DYNAMIC || theme.mode == ThemeMode.MATERIAL_YOU) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DarkModePreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = theme.darkMode == pref,
                                    onClick = { viewModel.setDarkMode(pref) },
                                    label = {
                                        Text(
                                            when (pref) {
                                                DarkModePreference.DARK -> "Oscuro"
                                                DarkModePreference.LIGHT -> "Claro"
                                                DarkModePreference.SYSTEM -> "Sistema"
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (theme.mode == ThemeMode.CUSTOM) {
                        Spacer(Modifier.height(12.dp))
                        Text("Paletas predefinidas", style = MaterialTheme.typography.labelSmall)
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

                        Text("Color principal (Acento)", style = MaterialTheme.typography.labelSmall)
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
                            Text("Fondo oscuro AMOLED", style = MaterialTheme.typography.bodyMedium)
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

            // Phase 2: Lyrics Sources, API Keys, SYLT & Custom Scraper Sites
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Letras, APIs y Scraper Web", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scraper headless automático", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Busca en segundo plano en Metal-Archives, Genius, DarkLyrics, AZLyrics y tus sitios.",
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
                            Text("Escribir frame binario SYLT en MP3", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Además de USLT con timestamps LRC (compatibilidad extra con reproductores clásicos).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lyricsSettings.writeId3SyltFrame,
                            onCheckedChange = viewModel::setWriteId3SyltFrame
                        )
                    }

                    OutlinedTextField(
                        value = lyricsSettings.musixmatchApiKey,
                        onValueChange = viewModel::setMusixmatchApiKey,
                        label = { Text("Musixmatch API Key (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = lyricsSettings.geniusAccessToken,
                        onValueChange = viewModel::setGeniusAccessToken,
                        label = { Text("Genius Access Token (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Sitios web del scraper y accesos rápidos", style = MaterialTheme.typography.labelSmall)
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
                                    Icon(Icons.Default.Delete, contentDescription = "Eliminar sitio")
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
                        Text("Agregar página web personalizada")
                    }
                }
            }

            // Phase 4: AI Auto-Sync (Local On-Device ONNX + Gemini / OpenAI Whisper / WhisperX)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Autosincronización IA (Local y Nube)", style = MaterialTheme.typography.titleMedium)

                    Text("Motor predeterminado", style = MaterialTheme.typography.labelSmall)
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
                                Text(engine.displayName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    engine.subtitle,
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
                            "Generar Enhanced LRC (palabra por palabra)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = aiSettings.generateEnhancedWordTimings,
                            onCheckedChange = viewModel::setAiEnhancedWords
                        )
                    }

                    OutlinedTextField(
                        value = aiSettings.geminiApiKey,
                        onValueChange = viewModel::setGeminiApiKey,
                        label = { Text("Gemini API Key (nube)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiSettings.geminiModel,
                        onValueChange = viewModel::setGeminiModel,
                        label = { Text("Modelo Gemini (ej. gemini-2.5-flash)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiSettings.openAiApiKey,
                        onValueChange = viewModel::setOpenAiApiKey,
                        label = { Text("OpenAI Whisper API Key (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiSettings.whisperXServerUrl,
                        onValueChange = viewModel::setWhisperXServerUrl,
                        label = { Text("URL servidor propio WhisperX (ej. http://192.168.1.50:8000/align)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiSettings.whisperXAuthToken,
                        onValueChange = viewModel::setWhisperXAuthToken,
                        label = { Text("Token Bearer WhisperX (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Modelos On-Device (descarga bajo demanda, no inflan el APK)",
                        style = MaterialTheme.typography.labelSmall
                    )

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
                                RadioButton(
                                    selected = aiSettings.selectedLocalModelId == model.spec.id,
                                    onClick = { viewModel.setSelectedLocalModelId(model.spec.id) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(model.spec.displayName, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = if (model.isInstalled) {
                                            "Instalado (${model.installedSizeBytes / (1024 * 1024)} MB)"
                                        } else {
                                            "~${model.spec.approxSizeMb} MB • ${model.spec.description}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (model.isInstalled) {
                                    IconButton(onClick = { viewModel.deleteLocalModel(model.spec.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Eliminar modelo")
                                    }
                                } else {
                                    IconButton(
                                        onClick = { viewModel.downloadLocalModel(model.spec.id) },
                                        enabled = !model.isDownloading
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = "Descargar modelo")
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
            }

            // SAF Folders section
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_saf_section), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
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
                                    Icon(Icons.Default.Delete, contentDescription = "Revocar carpeta")
                                }
                            }
                        }
                    }
                }
            }

            // Language section
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = theme.language == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = {
                                    Text(
                                        when (lang) {
                                            AppLanguage.SYSTEM -> "Sistema"
                                            AppLanguage.SPANISH -> "Español"
                                            AppLanguage.ENGLISH -> "English"
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(84.dp))
        }
    }

    if (showAddSiteDialog) {
        var siteName by remember { mutableStateOf("") }
        var urlTemplate by remember { mutableStateOf("https://") }
        var cssSelector by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            title = { Text("Agregar sitio web de letras") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = siteName,
                        onValueChange = { siteName = it },
                        label = { Text("Nombre (ej. Letras.com)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = urlTemplate,
                        onValueChange = { urlTemplate = it },
                        label = { Text("URL con {query}, {artist} o {title}") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = cssSelector,
                        onValueChange = { cssSelector = it },
                        label = { Text("Selector CSS (opcional)") },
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
                    Text("Agregar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
