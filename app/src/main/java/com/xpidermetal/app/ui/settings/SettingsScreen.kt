package com.xpidermetal.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FilterFrames
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.BuildConfig
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AppLanguage
import com.xpidermetal.app.core.model.ThemeMode
import com.xpidermetal.app.ui.components.OptionRow
import com.xpidermetal.app.ui.library.tabLabel
import com.xpidermetal.app.ui.lyrics.LyricsFontPicker
import com.xpidermetal.app.ui.lyrics.label
import com.xpidermetal.app.ui.player.FramePicker
import com.xpidermetal.app.ui.player.ProgressEffectPicker
import com.xpidermetal.app.ui.player.label
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

private enum class SettingsGroup(@StringRes val title: Int) {
    INTERFACE(R.string.settings_group_interface),
    MUSIC(R.string.settings_group_music),
    LYRICS(R.string.settings_group_lyrics),
    APP(R.string.settings_group_app)
}

/** Each one has its own screen; the settings only list them. */
enum class SettingsSection(
    private val group: SettingsGroup,
    @StringRes val title: Int,
    val icon: ImageVector
) {
    APPEARANCE(SettingsGroup.INTERFACE, R.string.settings_theme_section, Icons.Outlined.Palette),
    TABS(SettingsGroup.INTERFACE, R.string.settings_tabs, Icons.Outlined.Tab),
    LANGUAGE(SettingsGroup.INTERFACE, R.string.settings_language, Icons.Outlined.Translate),
    PLAYBACK(SettingsGroup.MUSIC, R.string.progress_effect, Icons.Outlined.GraphicEq),
    COVER_FRAME(SettingsGroup.MUSIC, R.string.cover_frame, Icons.Outlined.FilterFrames),
    HEADSET(SettingsGroup.MUSIC, R.string.headset_title, Icons.Outlined.Headphones),
    FOLDERS(SettingsGroup.MUSIC, R.string.settings_folders, Icons.Outlined.FolderOpen),
    JELLYFIN(SettingsGroup.MUSIC, R.string.settings_jellyfin, Icons.Outlined.Dns),
    LYRICS(SettingsGroup.LYRICS, R.string.settings_lyrics, Icons.Outlined.Lyrics),
    LYRICS_FONT(SettingsGroup.LYRICS, R.string.lyrics_font, Icons.Outlined.TextFields),
    AI_SYNC(SettingsGroup.LYRICS, R.string.settings_ai, Icons.Outlined.AutoAwesome),
    ABOUT(SettingsGroup.APP, R.string.settings_about, Icons.Outlined.Info);

    companion object {
        internal fun byGroup(): List<Pair<Int, List<SettingsSection>>> =
            entries.groupBy { it.group }.map { (group, sections) -> group.title to sections }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onOpenSection: (SettingsSection) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.settings_title)) })
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalXpiderTokens.current.floatingPlayerSpace)
        ) {
            SettingsSection.byGroup().forEach { (title, sections) ->
                GroupLabel(
                    text = stringResource(title),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                )
                sections.forEach { section ->
                    OptionRow(
                        icon = section.icon,
                        title = stringResource(section.title),
                        detail = sectionSummary(section, viewModel),
                        onClick = { onOpenSection(section) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    viewModel: SettingsViewModel,
    onRequestFileAccess: () -> Unit,
    onRequestAddSafFolder: () -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(section.title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                SettingsSection.APPEARANCE -> AppearanceSettings(viewModel)
                SettingsSection.TABS -> {
                    val tabs by viewModel.libraryTabs.collectAsStateWithLifecycle()
                    Text(
                        text = stringResource(R.string.settings_tabs_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    tabs?.let { LibraryTabsEditor(tabs = it, onChange = viewModel::setLibraryTabs) }
                }
                SettingsSection.LANGUAGE -> LanguageSettings(viewModel)
                SettingsSection.PLAYBACK -> {
                    val effect by viewModel.progressEffect.collectAsStateWithLifecycle()
                    ProgressEffectPicker(selected = effect, animate = true, onSelect = viewModel::setProgressEffect)
                }
                SettingsSection.COVER_FRAME -> {
                    val visualizer by viewModel.visualizer.collectAsStateWithLifecycle()
                    Text(
                        text = stringResource(R.string.cover_frame_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    visualizer?.let { current -> FramePicker(current.frame) { viewModel.setFrame(it) } }
                }
                SettingsSection.HEADSET -> HeadsetSettingsContent(viewModel)
                SettingsSection.LYRICS_FONT -> {
                    val font by viewModel.lyricsFont.collectAsStateWithLifecycle()
                    LyricsFontPicker(selected = font, sample = stringResource(R.string.lyrics_font_sample), onSelect = viewModel::setLyricsFont)
                }
                SettingsSection.FOLDERS -> FolderSettings(viewModel, onRequestFileAccess, onRequestAddSafFolder)
                SettingsSection.JELLYFIN -> JellyfinSettings()
                SettingsSection.LYRICS -> LyricsSettingsContent(viewModel)
                SettingsSection.AI_SYNC -> {
                    AiSyncSettingsContent(viewModel)
                    GroupLabel(stringResource(R.string.settings_models), Modifier.padding(top = 16.dp))
                    LocalModelSettings(viewModel)
                }
                SettingsSection.ABOUT -> AboutContent()
            }
        }
    }
}

/** How the section is set now, to know it without opening it. */
@Composable
private fun sectionSummary(section: SettingsSection, viewModel: SettingsViewModel): String {
    val theme by viewModel.themeConfig.collectAsStateWithLifecycle()
    return when (section) {
        SettingsSection.APPEARANCE -> stringResource(
            when (theme.mode) {
                ThemeMode.NOTHING -> R.string.theme_nothing
                ThemeMode.AMOLED_DYNAMIC -> R.string.theme_amoled_dynamic
                ThemeMode.MATERIAL_YOU -> R.string.theme_material_you
                ThemeMode.METAL_DARK -> R.string.theme_metal_dark
                ThemeMode.CUSTOM -> R.string.theme_custom
            }
        )
        SettingsSection.TABS -> {
            val tabs by viewModel.libraryTabs.collectAsStateWithLifecycle()
            val names = tabs?.visible.orEmpty().map { tabLabel(it) }
            names.joinToString(", ")
        }
        SettingsSection.LANGUAGE -> when (theme.language) {
            AppLanguage.SYSTEM -> stringResource(R.string.follow_system)
            AppLanguage.SPANISH -> "Español"
            AppLanguage.ENGLISH -> "English"
        }
        SettingsSection.PLAYBACK -> {
            val effect by viewModel.progressEffect.collectAsStateWithLifecycle()
            stringResource(effect.label)
        }
        SettingsSection.COVER_FRAME -> {
            val visualizer by viewModel.visualizer.collectAsStateWithLifecycle()
            visualizer?.let { stringResource(it.frame.label) }.orEmpty()
        }
        SettingsSection.HEADSET -> stringResource(R.string.headset_summary)
        SettingsSection.LYRICS_FONT -> {
            val font by viewModel.lyricsFont.collectAsStateWithLifecycle()
            stringResource(font.label)
        }
        SettingsSection.FOLDERS -> {
            val folders by viewModel.safFolders.collectAsStateWithLifecycle()
            val hasFullAccess by viewModel.hasFullFileAccess.collectAsStateWithLifecycle()
            if (hasFullAccess) stringResource(R.string.file_access_on) else pluralStringResource(R.plurals.folders, folders.size, folders.size)
        }
        SettingsSection.JELLYFIN -> {
            val account by viewModel.jellyfinAccount.collectAsStateWithLifecycle()
            account.let {
                when {
                    it == null -> stringResource(R.string.jellyfin_not_connected)
                    !it.isSignedIn -> stringResource(R.string.jellyfin_session_ended)
                    else -> stringResource(R.string.jellyfin_summary, it.userName, it.serverName)
                }
            }
        }
        SettingsSection.LYRICS -> stringResource(R.string.settings_lyrics_summary)
        SettingsSection.AI_SYNC -> {
            val ai by viewModel.aiSyncSettings.collectAsStateWithLifecycle()
            stringResource(ai.preferredEngine.nameRes)
        }
        SettingsSection.ABOUT -> stringResource(R.string.about_version, BuildConfig.VERSION_NAME)
    }
}
