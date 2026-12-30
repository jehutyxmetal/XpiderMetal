package com.jehutyx.apps.xpidermetal.ui.settings

import com.jehutyx.apps.xpidermetal.ui.navigation.MenuButton
import com.jehutyx.apps.xpidermetal.widget.GameShortcut
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddToHomeScreen
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurCircular
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FilterFrames
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.ToggleOn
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AppLanguage
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.data.tasks.BackgroundTask
import com.jehutyx.apps.xpidermetal.glyph.GlyphScreen
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import com.jehutyx.apps.xpidermetal.ui.components.LocalUserProfile
import com.jehutyx.apps.xpidermetal.ui.components.ProfileEditor
import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import com.jehutyx.apps.xpidermetal.ui.components.Stepper
import com.jehutyx.apps.xpidermetal.ui.library.tabLabel
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsSample
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsStylePicker
import com.jehutyx.apps.xpidermetal.ui.lyrics.label
import com.jehutyx.apps.xpidermetal.ui.player.FramePicker
import com.jehutyx.apps.xpidermetal.ui.player.ProgressEffectPicker
import com.jehutyx.apps.xpidermetal.ui.player.label
import com.jehutyx.apps.xpidermetal.ui.tasks.BackgroundTasksContent
import com.jehutyx.apps.xpidermetal.ui.tasks.tasksSummary
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.web.GeminiPage
import com.jehutyx.apps.xpidermetal.ui.youtube.YouTubeSettings

private enum class SettingsGroup(@StringRes val title: Int) {
    INTERFACE(R.string.settings_group_interface),
    MUSIC(R.string.settings_group_music),
    LYRICS(R.string.settings_group_lyrics),
    APP(R.string.settings_group_app)
}

/** Each one has its own screen; the settings only list them. */
enum class SettingsSection(
    /** Null for one that is opened from another one. */
    private val group: SettingsGroup?,
    @StringRes val title: Int,
    val icon: ImageVector,
    /** Whether the simple mode leaves it out. */
    val isAdvanced: Boolean = false
) {
    PROFILE(SettingsGroup.INTERFACE, R.string.profile_title, Icons.Outlined.AccountCircle),
    LANGUAGE(SettingsGroup.INTERFACE, R.string.settings_language, Icons.Outlined.Translate),
    APPEARANCE(SettingsGroup.INTERFACE, R.string.settings_theme_section, Icons.Outlined.Palette),
    BUILDS(SettingsGroup.INTERFACE, R.string.builds_title, Icons.Outlined.Style),
    MODE(SettingsGroup.INTERFACE, R.string.settings_mode, Icons.Outlined.ToggleOn),
    HOME(SettingsGroup.INTERFACE, R.string.settings_home, Icons.Outlined.Home),
    TOOLS(SettingsGroup.INTERFACE, R.string.settings_tools, Icons.Outlined.Build),
    GAMES(SettingsGroup.INTERFACE, R.string.games_title, Icons.Outlined.SportsEsports),
    TASKS(SettingsGroup.INTERFACE, R.string.tasks_title, Icons.Outlined.PendingActions),
    TABS(SettingsGroup.INTERFACE, R.string.settings_tabs, Icons.Outlined.Tab),
    PIP(SettingsGroup.INTERFACE, R.string.pip_title, Icons.Outlined.PictureInPictureAlt),
    PLAYBACK(SettingsGroup.MUSIC, R.string.progress_effect, Icons.Outlined.GraphicEq),
    COVER_FRAME(SettingsGroup.MUSIC, R.string.cover_frame, Icons.Outlined.FilterFrames, isAdvanced = true),
    HEADSET(SettingsGroup.MUSIC, R.string.headset_title, Icons.Outlined.Headphones),
    FOLDERS(SettingsGroup.MUSIC, R.string.settings_folders, Icons.Outlined.FolderOpen),
    JELLYFIN(SettingsGroup.MUSIC, R.string.settings_jellyfin, Icons.Outlined.Dns, isAdvanced = true),
    YOUTUBE(SettingsGroup.MUSIC, R.string.youtube_downloads, Icons.Outlined.SmartDisplay, isAdvanced = true),
    GLYPH(SettingsGroup.MUSIC, R.string.glyph_title, Icons.Outlined.BlurCircular),
    LYRICS(SettingsGroup.LYRICS, R.string.settings_lyrics, Icons.Outlined.Lyrics),
    LYRICS_FONT(SettingsGroup.LYRICS, R.string.lyrics_style, Icons.Outlined.TextFields),
    AI_SYNC(SettingsGroup.LYRICS, R.string.settings_ai, Icons.Outlined.AutoAwesome, isAdvanced = true),
    SHARE(SettingsGroup.APP, R.string.settings_share, Icons.Outlined.Share),
    ABOUT(SettingsGroup.APP, R.string.settings_about, Icons.Outlined.Info),
    BACKUP(null, R.string.backup_title, Icons.Outlined.SettingsBackupRestore);

    companion object {
        internal fun byGroup(mode: AppMode): List<Pair<Int, List<SettingsSection>>> = SettingsGroup.entries.map { group ->
            group.title to entries.filter {
                // Only the Phone (3) has the lights for them
                it.group == group && (mode.isAdvanced || !it.isAdvanced) && (it != GLYPH || GlyphScreen.isSupported)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, tasks: List<BackgroundTask>, onOpenSection: (SettingsSection) -> Unit) {
    val update by hiltViewModel<UpdateViewModel>().updater.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.settings_title)) }, navigationIcon = { MenuButton() })
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalXpiderTokens.current.floatingPlayerSpace)
        ) {
            SettingsSection.byGroup(LocalAppMode.current).forEach { (title, sections) ->
                GroupLabel(
                    text = stringResource(title),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                )
                sections.forEach { section ->
                    val activeTasks = if (section == SettingsSection.TASKS) tasks.count { it.isActive } else 0
                    OptionRow(
                        icon = section.icon,
                        title = stringResource(section.title),
                        detail = if (section == SettingsSection.TASKS) tasksSummary(tasks) else sectionSummary(section, viewModel),
                        value = if (activeTasks > 0) "$activeTasks" else null,
                        valueColor = MaterialTheme.colorScheme.primary,
                        chip = update.release?.takeIf { section == SettingsSection.ABOUT }?.let { stringResource(R.string.update_chip, it.version) },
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
    onOpenSection: (SettingsSection) -> Unit,
    onOpenMerge: () -> Unit, onOpenGame: () -> Unit, onOpenPuzzle: () -> Unit, onOpenRecords: () -> Unit, onOpenSkipped: () -> Unit, onOpenMissing: () -> Unit, onOpenLyricsZip: () -> Unit,
    onOpenNewMusic: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenGemini: (GeminiPage) -> Unit,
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
                SettingsSection.TOOLS -> ToolsContent(viewModel, onOpenYouTube, onOpenMerge, onOpenSkipped, onOpenMissing, onOpenLyricsZip, onOpenNewMusic, onOpenBackup = { onOpenSection(SettingsSection.BACKUP) })
                SettingsSection.BUILDS -> BuildsSettings(viewModel)
                SettingsSection.GAMES -> GamesContent(onOpenGame, onOpenPuzzle, onOpenRecords)
                SettingsSection.PROFILE -> ProfileEditor()
                SettingsSection.MODE -> ModeSettings(viewModel)
                SettingsSection.HOME -> HomeLayoutSettings(viewModel)
                SettingsSection.SHARE -> ShareContent()
                SettingsSection.TASKS -> BackgroundTasksContent()
                SettingsSection.BACKUP -> BackupSettings()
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
                SettingsSection.PIP -> PipSettings(viewModel)
                SettingsSection.GLYPH -> GlyphSettings()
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
                    val icons by viewModel.lyricsIcons.collectAsStateWithLifecycle()
                    val sample = stringResource(R.string.lyrics_font_sample)
                    LyricsSample(font, icons, sample)
                    LyricsStylePicker(font, icons, sample, onFont = viewModel::setLyricsFont, onIcons = viewModel::setLyricsIcons)
                }
                SettingsSection.FOLDERS -> FolderSettings(viewModel, onRequestFileAccess, onRequestAddSafFolder)
                SettingsSection.JELLYFIN -> JellyfinSettings()
                SettingsSection.YOUTUBE -> YouTubeSettings()
                SettingsSection.LYRICS -> LyricsSettingsContent(viewModel)
                SettingsSection.AI_SYNC -> AiSettingsContent(viewModel, onOpenGemini)
                SettingsSection.ABOUT -> AboutContent()
            }
        }
    }
}

@Composable
private fun GamesContent(onOpenGame: () -> Unit, onOpenPuzzle: () -> Unit, onOpenRecords: () -> Unit) {
    val none = PaddingValues(0.dp)
    Column {
        OptionRow(Icons.Outlined.MusicNote, stringResource(R.string.game_title), detail = stringResource(R.string.game_desc), onClick = onOpenGame, contentPadding = none)
        OptionRow(Icons.Outlined.Extension, stringResource(R.string.puzzle_title), detail = stringResource(R.string.puzzle_desc), onClick = onOpenPuzzle, contentPadding = none)
        OptionRow(Icons.Outlined.EmojiEvents, stringResource(R.string.records_title), detail = stringResource(R.string.records_desc), onClick = onOpenRecords, contentPadding = none)
    }
    Text(
        text = stringResource(R.string.games_profile),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    GameShortcuts()
}

/** Puts the games in the home screen of Android. */
@Composable
private fun GameShortcuts() {
    val context = LocalContext.current
    val canPin = remember { GameShortcut.canPin(context) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(stringResource(R.string.shortcuts_title).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
    Text(stringResource(if (canPin) R.string.shortcuts_desc else R.string.shortcuts_unsupported), style = MaterialTheme.typography.bodyMedium, color = quiet)
    if (canPin) Column {
        GameShortcut.entries.forEach { shortcut ->
            OptionRow(
                Icons.Outlined.AddToHomeScreen, stringResource(R.string.shortcuts_add, stringResource(shortcut.label)),
                onClick = {
                    if (!shortcut.pin(context)) Toast.makeText(context, context.getString(R.string.shortcuts_unsupported), Toast.LENGTH_LONG).show()
                },
                contentPadding = PaddingValues(0.dp)
            )
        }
    }
}

@Composable
private fun ToolsContent(
    viewModel: SettingsViewModel,
    onOpenYouTube: () -> Unit,
    onOpenMerge: () -> Unit,
    onOpenSkipped: () -> Unit,
    onOpenMissing: () -> Unit,
    onOpenLyricsZip: () -> Unit,
    onOpenNewMusic: () -> Unit,
    onOpenBackup: () -> Unit
) {
    val skipLimit by viewModel.skipLimit.collectAsStateWithLifecycle()
    Column {
        if (LocalAppMode.current.isAdvanced) {
            OptionRow(
                icon = Icons.Outlined.CreateNewFolder,
                title = stringResource(R.string.new_music_title),
                detail = stringResource(R.string.new_music_short),
                onClick = onOpenNewMusic,
                contentPadding = PaddingValues(0.dp)
            )
            OptionRow(
                icon = SettingsSection.YOUTUBE.icon,
                title = stringResource(R.string.tool_youtube),
                detail = stringResource(R.string.tool_youtube_desc),
                onClick = onOpenYouTube,
                contentPadding = PaddingValues(0.dp)
            )
            OptionRow(
                icon = Icons.AutoMirrored.Outlined.CallMerge,
                title = stringResource(R.string.merge_title),
                detail = stringResource(R.string.merge_desc),
                onClick = onOpenMerge,
                contentPadding = PaddingValues(0.dp)
            )
        }
        OptionRow(
            icon = Icons.Outlined.ImageSearch,
            title = stringResource(R.string.missing_title),
            detail = stringResource(R.string.missing_short),
            onClick = onOpenMissing,
            contentPadding = PaddingValues(0.dp)
        )
        OptionRow(
            icon = Icons.Outlined.FolderZip,
            title = stringResource(R.string.lyrics_zip_title),
            detail = stringResource(R.string.lyrics_zip_short),
            onClick = onOpenLyricsZip,
            contentPadding = PaddingValues(0.dp)
        )
        OptionRow(
            icon = Icons.Outlined.FastForward,
            title = stringResource(R.string.skipped_title),
            detail = stringResource(R.string.skipped_short),
            onClick = onOpenSkipped,
            contentPadding = PaddingValues(0.dp)
        )
        Stepper(
            value = skipLimit.toString(),
            label = stringResource(R.string.skipped_limit),
            onLess = { viewModel.changeSkipLimit(-1) },
            onMore = { viewModel.changeSkipLimit(1) }
        )
        OptionRow(
            icon = SettingsSection.BACKUP.icon,
            title = stringResource(SettingsSection.BACKUP.title),
            detail = stringResource(R.string.backup_desc),
            onClick = onOpenBackup,
            contentPadding = PaddingValues(0.dp)
        )
    }
}

/** How the section is set now, to know it without opening it. */
@Composable
private fun sectionSummary(section: SettingsSection, viewModel: SettingsViewModel): String {
    val theme by viewModel.themeConfig.collectAsStateWithLifecycle()
    return when (section) {
        SettingsSection.TOOLS -> stringResource(if (LocalAppMode.current.isAdvanced) R.string.settings_tools_desc else R.string.backup_title)
        SettingsSection.BUILDS -> {
            val look by viewModel.look.collectAsStateWithLifecycle()
            val own by viewModel.ownBuilds.collectAsStateWithLifecycle()
            look?.let { nameOf(it, own) } ?: stringResource(R.string.builds_summary)
        }
        SettingsSection.PROFILE -> LocalUserProfile.current.name.ifEmpty { stringResource(R.string.profile_summary) }
        SettingsSection.GAMES -> stringResource(R.string.games_summary)
        SettingsSection.MODE -> stringResource(if (LocalAppMode.current.isAdvanced) R.string.mode_advanced else R.string.mode_simple)
        SettingsSection.HOME -> stringResource(R.string.settings_home_summary)
        SettingsSection.SHARE -> stringResource(R.string.share_summary)
        SettingsSection.TASKS -> stringResource(R.string.tasks_none)
        SettingsSection.BACKUP -> stringResource(R.string.backup_desc)
        SettingsSection.APPEARANCE -> stringResource(theme.mode.label)
        SettingsSection.TABS -> {
            val tabs by viewModel.libraryTabs.collectAsStateWithLifecycle()
            val names = tabs?.visible.orEmpty().map { tabLabel(it) }
            names.joinToString(", ")
        }
        SettingsSection.PIP -> {
            val isOn by viewModel.isPipOn.collectAsStateWithLifecycle()
            isOn?.let { stringResource(if (it) R.string.pip_on else R.string.pip_off) }.orEmpty()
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
        SettingsSection.GLYPH -> stringResource(R.string.glyph_summary)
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
        SettingsSection.YOUTUBE -> stringResource(R.string.youtube_downloads_desc)
        SettingsSection.LYRICS -> stringResource(R.string.settings_lyrics_summary)
        SettingsSection.AI_SYNC -> {
            val ai by viewModel.aiSyncSettings.collectAsStateWithLifecycle()
            stringResource(ai.preferredEngine.nameRes)
        }
        SettingsSection.ABOUT -> stringResource(R.string.about_version, BuildConfig.VERSION_NAME)
    }
}
