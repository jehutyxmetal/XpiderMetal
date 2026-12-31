package com.jehutyx.apps.xpidermetal.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jehutyx.apps.xpidermetal.core.game.SavedPuzzle
import com.jehutyx.apps.xpidermetal.core.model.RadioFilter
import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.AppLanguage
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.core.model.AudioSettings
import com.jehutyx.apps.xpidermetal.core.model.BackgroundEffect
import com.jehutyx.apps.xpidermetal.core.model.BackgroundSettings
import com.jehutyx.apps.xpidermetal.core.model.CoverLook
import com.jehutyx.apps.xpidermetal.core.model.CoverMotion
import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.DarkModePreference
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsage
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsageTotals
import com.jehutyx.apps.xpidermetal.core.model.HeadsetAction
import com.jehutyx.apps.xpidermetal.core.model.HeadsetSettings
import com.jehutyx.apps.xpidermetal.core.model.HomeLayout
import com.jehutyx.apps.xpidermetal.core.model.LibrarySource
import com.jehutyx.apps.xpidermetal.core.model.LibraryTab
import com.jehutyx.apps.xpidermetal.core.model.LibraryTabs
import com.jehutyx.apps.xpidermetal.core.model.LocalAiApp
import com.jehutyx.apps.xpidermetal.core.model.Look
import com.jehutyx.apps.xpidermetal.core.model.LookFile
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcons
import com.jehutyx.apps.xpidermetal.core.model.LyricsSaveTarget
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.model.MixSettings
import com.jehutyx.apps.xpidermetal.core.model.MoodSource
import com.jehutyx.apps.xpidermetal.core.model.OwnBuild
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.model.ReplayGainMode
import com.jehutyx.apps.xpidermetal.core.model.ScraperSiteConfig
import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import com.jehutyx.apps.xpidermetal.core.game.GameOptions
import com.jehutyx.apps.xpidermetal.core.game.TapArea
import com.jehutyx.apps.xpidermetal.core.game.TapShape
import com.jehutyx.apps.xpidermetal.core.game.TapSize
import com.jehutyx.apps.xpidermetal.core.model.SleepSettings
import com.jehutyx.apps.xpidermetal.core.model.StreamQuality
import com.jehutyx.apps.xpidermetal.core.model.ThemeConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.core.model.TitleFont
import com.jehutyx.apps.xpidermetal.core.model.VisualizerSettings
import com.jehutyx.apps.xpidermetal.core.model.VisualizerStyle
import com.jehutyx.apps.xpidermetal.core.model.moodSource
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import com.jehutyx.apps.xpidermetal.core.util.FileNamePattern
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.MoveLayout
import com.jehutyx.apps.xpidermetal.core.util.SongSkip
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeAudioQuality
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeQuality
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideoQuality
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "xpidermetal_settings"
)

/** The backup puts those of both phones together. */
internal const val OWN_BUILDS_KEY = "own_builds"

/** Whichever one it is. */
private const val MOOD_WITH_AI = "AI"

@Singleton
class AppSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secretStore: SecretStore
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TITLE_FONT = stringPreferencesKey("title_font")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val CUSTOM_PALETTE = stringPreferencesKey("custom_palette_json")
        val LANGUAGE = stringPreferencesKey("app_language")

        /** The first one, from when the favorites were at the end. */
        val OLD_LIBRARY_TABS = stringPreferencesKey("library_tabs")
        val LIBRARY_TABS = stringPreferencesKey("library_tabs_order")
        val FILE_ACCESS_ASKED = booleanPreferencesKey("file_access_asked")
        val FILE_NAME_PATTERN = stringPreferencesKey("file_name_pattern")
        val GRID_TABS = stringSetPreferencesKey("library_grid_tabs")
        val PROGRESS_EFFECT = stringPreferencesKey("progress_effect")
        val VISUALIZER_ENABLED = booleanPreferencesKey("visualizer_enabled")
        /** Before there were styles. */
        val COVER_FRAME_ALIVE = booleanPreferencesKey("cover_frame_alive")
        val COVER_FRAME = stringPreferencesKey("cover_frame_style")
        val COVER_EFFECT = stringPreferencesKey("cover_effect")
        val COVER_MOTION = stringPreferencesKey("cover_motion")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val VISUALIZER_OPACITY = floatPreferencesKey("visualizer_opacity")
        val VISUALIZER_SIZE = floatPreferencesKey("visualizer_size")
        val BACKGROUND_EFFECT = stringPreferencesKey("player_background_effect")
        val BACKGROUND_VISIBILITY = floatPreferencesKey("player_background_visibility")
        val PIP = booleanPreferencesKey("picture_in_picture")
        val AUTO_TRANSLATE = booleanPreferencesKey("lyrics_auto_translate")
        val LYRICS_FONT = stringPreferencesKey("lyrics_font")
        val LYRICS_ICONS = stringPreferencesKey("lyrics_icons")
        val OWN_BUILDS = stringPreferencesKey(OWN_BUILDS_KEY)
        val NEW_MUSIC_PLACE = stringPreferencesKey("new_music_place")
        val NEW_MUSIC_DESTINATION = stringPreferencesKey("new_music_destination")
        val NEW_MUSIC_GRID = booleanPreferencesKey("new_music_grid")
        val NEW_MUSIC_LAYOUT = stringPreferencesKey("new_music_layout")
        val PUZZLE_SAVED = stringPreferencesKey("puzzle_saved")
        val PUZZLE_AUTO_SOLVES = intPreferencesKey("puzzle_auto_solves")
        val PUZZLE_NUMBERS = booleanPreferencesKey("puzzle_numbers")
        val GAME_DELAY = intPreferencesKey("game_delay_ms")
        val GAME_DELAY_BLUETOOTH = intPreferencesKey("game_delay_bluetooth_ms")
        val GAME_TAP_SHAPE = stringPreferencesKey("game_tap_shape")
        val GAME_TAP_SIZE = stringPreferencesKey("game_tap_size")
        val GAME_TAP_AREA = stringPreferencesKey("game_tap_area")
        val GAME_BREAKS_NOTES = booleanPreferencesKey("game_breaks_notes")
        val GAME_RECENT = stringPreferencesKey("game_recent_songs")
        val TAG_SUGGESTIONS = booleanPreferencesKey("tag_suggestions")
        val TAG_ADVANCED = booleanPreferencesKey("tag_editor_advanced")

        val HEADSET_PAUSE = booleanPreferencesKey("headset_pause_on_disconnect")
        val HEADSET_RESUME_BLUETOOTH = booleanPreferencesKey("headset_resume_bluetooth")
        val HEADSET_RESUME_WIRED = booleanPreferencesKey("headset_resume_wired")
        val HEADSET_RESUME_ONLY_AFTER_DISCONNECT = booleanPreferencesKey("headset_resume_only_after_disconnect")
        val HEADSET_IGNORE_PLAY = intPreferencesKey("headset_ignore_play_seconds")
        val HEADSET_DOUBLE_PRESS = stringPreferencesKey("headset_double_press")
        val HEADSET_TRIPLE_PRESS = stringPreferencesKey("headset_triple_press")

        val SHUFFLE_ROUND_START = longPreferencesKey("shuffle_round_start_ms")
        val SHUFFLE_METHOD = stringPreferencesKey("shuffle_method")
        val SLEEP_BY_SONGS = booleanPreferencesKey("sleep_by_songs")
        val SLEEP_MINUTES = intPreferencesKey("sleep_minutes")
        val SLEEP_SONGS = intPreferencesKey("sleep_songs")
        val SLEEP_FINISHES_SONG = booleanPreferencesKey("sleep_finishes_song")
        val SLEEP_CHANGES_VOLUME = booleanPreferencesKey("sleep_changes_volume")
        val SLEEP_VOLUME = intPreferencesKey("sleep_volume_percent")
        val WELCOME_SEEN = booleanPreferencesKey("welcome_seen")
        val APP_MODE = stringPreferencesKey("app_mode")
        val BIRTHDAY = stringPreferencesKey("birthday")
        val HOME_LAYOUT = stringPreferencesKey("home_layout")
        val DRIVE_FILE = stringPreferencesKey("drive_backup_file")
        val DRIVE_BACKUP_MS = longPreferencesKey("drive_backup_ms")
        val RECAP_CLOSED = stringPreferencesKey("recap_closed_month")
        val LIBRARY_SOURCE = stringPreferencesKey("library_source")
        val AWAY_QUALITY = stringPreferencesKey("jellyfin_away_quality")
        val REMOVED_FOLDERS = stringSetPreferencesKey("removed_folders")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val YOUTUBE_FOLDER = stringPreferencesKey("youtube_folder")
        val YTDLP_CHECKED_MS = longPreferencesKey("ytdlp_checked_ms")
        val RADIO_COUNTRY = stringPreferencesKey("radio_country")
        val RADIO_LANGUAGE = stringPreferencesKey("radio_language")
        val RADIO_MIN_KBPS = intPreferencesKey("radio_min_kbps")
        val PODCAST_SPEED = floatPreferencesKey("podcast_speed")
        val BROADCAST_DATA_ACCEPTED = booleanPreferencesKey("broadcast_data_accepted")
        val YOUTUBE_VIDEO_QUALITY = stringPreferencesKey("youtube_video_quality")
        val YOUTUBE_AUDIO_QUALITY = stringPreferencesKey("youtube_audio_quality")
        val BAND_CHOICES = stringPreferencesKey("band_choices")
        val EQ_AUTO = booleanPreferencesKey("eq_auto")
        val EQ_OF_GENRES = stringPreferencesKey("eq_of_genres")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_CUSTOM_BANDS = stringPreferencesKey("eq_custom_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
        val REPLAY_GAIN_PREAMP = floatPreferencesKey("replay_gain_preamp")
        val REPLAY_GAIN_FALLBACK = floatPreferencesKey("replay_gain_fallback")
        val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")

        val MIX_FADE = intPreferencesKey("mix_fade_seconds")
        val MIX_MATCH_TEMPO = booleanPreferencesKey("mix_match_tempo")
        val MOOD_SOURCE = stringPreferencesKey("mood_source")
        val AI_MOOD_ACCEPTED = stringSetPreferencesKey("ai_moods_accepted")
        val ANALYZE_LIBRARY = booleanPreferencesKey("analyze_library")

        // Phase 2: Lyrics sources, SYLT, and scraper sites (API keys are in SecretStore)
        val LYRICS_SAVE_TARGET = stringPreferencesKey("lyrics_save_target")
        val WRITE_ID3_SYLT = booleanPreferencesKey("write_id3_sylt")
        val ENABLE_HEADLESS_SCRAPER = booleanPreferencesKey("enable_headless_scraper")
        val SKIP_LIMIT = intPreferencesKey("skipped_songs_limit")
        val CHOOSE_LYRICS = booleanPreferencesKey("lyrics_choose_by_hand")
        val SCRAPER_SITES_JSON = stringPreferencesKey("scraper_sites_json")

        // Phase 4: AI Auto-Sync (On-device ONNX + Gemini / OpenAI Whisper / WhisperX)
        val AI_ENGINE = stringPreferencesKey("ai_sync_engine")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GEMINI_REQUESTS = intPreferencesKey("gemini_usage_requests")
        val GEMINI_INPUT = longPreferencesKey("gemini_usage_input")
        val GEMINI_OUTPUT = longPreferencesKey("gemini_usage_output")
        val GEMINI_TOTAL = longPreferencesKey("gemini_usage_total")
        val GEMINI_LAST_INPUT = longPreferencesKey("gemini_usage_last_input")
        val GEMINI_LAST_OUTPUT = longPreferencesKey("gemini_usage_last_output")
        val GEMINI_LAST_TOTAL = longPreferencesKey("gemini_usage_last_total")
        val GEMINI_SINCE = longPreferencesKey("gemini_usage_since_ms")
        val OLLAMA_URL = stringPreferencesKey("ollama_url")
        val OLLAMA_LYRICS_MODEL = stringPreferencesKey("ollama_lyrics_model")
        val OLLAMA_MOOD_MODEL = stringPreferencesKey("ollama_mood_model")
        val LOCAL_AI_APP = stringPreferencesKey("local_ai_app")
        val LOCAL_AI_URL = stringPreferencesKey("local_ai_url")
        val LOCAL_AI_MODEL = stringPreferencesKey("local_ai_model")
        val LOCAL_IMAGE_URL = stringPreferencesKey("local_image_url")
        val WHISPERX_URL = stringPreferencesKey("whisperx_server_url")
        val AI_ENHANCED_WORDS = booleanPreferencesKey("ai_generate_enhanced_words")
    }

    val themeConfig: Flow<ThemeConfig> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.THEME_MODE]
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.NOTHING

        val darkMode = prefs[Keys.DARK_MODE]
            ?.let { runCatching { DarkModePreference.valueOf(it) }.getOrNull() }
            ?: DarkModePreference.DARK

        val customPalette = prefs[Keys.CUSTOM_PALETTE]
            ?.let { runCatching { json.decodeFromString<CustomThemePalette>(it) }.getOrNull() }
            ?: CustomThemePalette.Presets.first()

        val language = prefs[Keys.LANGUAGE]
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.SYSTEM

        ThemeConfig(
            mode = mode,
            darkMode = darkMode,
            customPalette = customPalette,
            language = language,
            titleFont = prefs[Keys.TITLE_FONT]?.let { runCatching { TitleFont.valueOf(it) }.getOrNull() } ?: TitleFont.METAL
        )
    }

    /** Folders the user took out of the library, see [com.jehutyx.apps.xpidermetal.core.util.FolderVisibility]. */
    val removedFolders: Flow<Set<String>> = context.settingsDataStore.data
        .map { it[Keys.REMOVED_FOLDERS].orEmpty() }
        .distinctUntilChanged()

    suspend fun updateRemovedFolders(transform: (Set<String>) -> Set<String>) {
        context.settingsDataStore.edit {
            it[Keys.REMOVED_FOLDERS] = transform(it[Keys.REMOVED_FOLDERS].orEmpty())
        }
    }

    val libraryTabs: Flow<LibraryTabs> = context.settingsDataStore.data
        .map { it[Keys.LIBRARY_TABS]?.let(LibraryTabs::decode) ?: LibraryTabs.decodeOld(it[Keys.OLD_LIBRARY_TABS].orEmpty()) }
        .distinctUntilChanged()

    suspend fun setLibraryTabs(tabs: LibraryTabs) {
        context.settingsDataStore.edit { it[Keys.LIBRARY_TABS] = tabs.encode() }
    }

    /** The sections of the library that are shown as covers instead of a list. */
    val gridTabs: Flow<Set<LibraryTab>> = context.settingsDataStore.data
        .map { prefs -> LibraryTab.entries.filterTo(HashSet()) { it.name in prefs[Keys.GRID_TABS].orEmpty() } }
        .distinctUntilChanged()

    suspend fun setGrid(tab: LibraryTab, isGrid: Boolean) {
        context.settingsDataStore.edit {
            val tabs = it[Keys.GRID_TABS].orEmpty()
            it[Keys.GRID_TABS] = if (isGrid) tabs + tab.name else tabs - tab.name
        }
    }

    val librarySource: Flow<LibrarySource> = context.settingsDataStore.data
        .map { prefs -> LibrarySource.entries.find { it.name == prefs[Keys.LIBRARY_SOURCE] } ?: LibrarySource.ALL }
        .distinctUntilChanged()

    suspend fun setLibrarySource(source: LibrarySource) {
        context.settingsDataStore.edit { it[Keys.LIBRARY_SOURCE] = source.name }
    }

    val awayQuality: Flow<StreamQuality> = context.settingsDataStore.data
        .map { prefs -> StreamQuality.entries.find { it.name == prefs[Keys.AWAY_QUALITY] } ?: StreamQuality.ASK }
        .distinctUntilChanged()

    suspend fun setAwayQuality(quality: StreamQuality) {
        context.settingsDataStore.edit { it[Keys.AWAY_QUALITY] = quality.name }
    }

    val progressEffect: Flow<ProgressEffect> = context.settingsDataStore.data
        .map { prefs ->
            prefs[Keys.PROGRESS_EFFECT]
                ?.let { runCatching { ProgressEffect.valueOf(it) }.getOrNull() }
                ?: ProgressEffect.SEGMENTS
        }
        .distinctUntilChanged()

    suspend fun setProgressEffect(effect: ProgressEffect) {
        context.settingsDataStore.edit { it[Keys.PROGRESS_EFFECT] = effect.name }
    }

    val visualizer: Flow<VisualizerSettings> = context.settingsDataStore.data
        .map { prefs ->
            val default = VisualizerSettings()
            VisualizerSettings(
                isEnabled = prefs[Keys.VISUALIZER_ENABLED] ?: default.isEnabled,
                style = VisualizerStyle.entries.find { it.name == prefs[Keys.VISUALIZER_STYLE] } ?: default.style,
                opacity = (prefs[Keys.VISUALIZER_OPACITY] ?: default.opacity).coerceIn(VisualizerSettings.OPACITIES),
                size = (prefs[Keys.VISUALIZER_SIZE] ?: default.size).coerceIn(VisualizerSettings.SIZES),
                frame = FrameStyle.entries.find { it.name == prefs[Keys.COVER_FRAME] }
                    ?: if (prefs[Keys.COVER_FRAME_ALIVE] == false) FrameStyle.PLAIN else default.frame
            )
        }
        .distinctUntilChanged()

    val coverLook: Flow<CoverLook> = context.settingsDataStore.data
        .map { prefs ->
            CoverLook(
                effect = CoverEffect.entries.find { it.name == prefs[Keys.COVER_EFFECT] },
                motion = CoverMotion.entries.find { it.name == prefs[Keys.COVER_MOTION] } ?: CoverMotion.NONE
            )
        }
        .distinctUntilChanged()

    suspend fun setCoverLook(look: CoverLook) {
        context.settingsDataStore.edit {
            it[Keys.COVER_EFFECT] = look.effect?.name.orEmpty()
            it[Keys.COVER_MOTION] = look.motion.name
        }
    }

    /** Behind Now Playing. */
    val playerBackground: Flow<BackgroundSettings> = context.settingsDataStore.data
        .map { prefs ->
            val default = BackgroundSettings()
            BackgroundSettings(
                effect = BackgroundEffect.entries.find { it.name == prefs[Keys.BACKGROUND_EFFECT] } ?: default.effect,
                visibility = (prefs[Keys.BACKGROUND_VISIBILITY] ?: default.visibility).coerceIn(BackgroundSettings.VISIBILITIES)
            )
        }
        .distinctUntilChanged()

    suspend fun setPlayerBackground(settings: BackgroundSettings) {
        context.settingsDataStore.edit {
            it[Keys.BACKGROUND_EFFECT] = settings.effect.name
            it[Keys.BACKGROUND_VISIBILITY] = settings.visibility
        }
    }

    suspend fun setVisualizer(settings: VisualizerSettings) {
        context.settingsDataStore.edit {
            it[Keys.VISUALIZER_ENABLED] = settings.isEnabled
            it[Keys.VISUALIZER_STYLE] = settings.style.name
            it[Keys.VISUALIZER_OPACITY] = settings.opacity
            it[Keys.VISUALIZER_SIZE] = settings.size
            it[Keys.COVER_FRAME] = settings.frame.name
        }
    }

    /** Whether lyrics in other languages are shown with their translation. */
    val autoTranslate: Flow<Boolean> = context.settingsDataStore.data
        .map { it[Keys.AUTO_TRANSLATE] ?: true }
        .distinctUntilChanged()

    suspend fun setAutoTranslate(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_TRANSLATE] = isOn }
    }

    /** Whether a small window stays when the user leaves the app while it plays. */
    val isPipOn: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.PIP] ?: true }.distinctUntilChanged()

    suspend fun setPipOn(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.PIP] = isOn }
    }

    /** Whether the tag editor suggests what the library already has. */
    val tagSuggestions: Flow<Boolean> = context.settingsDataStore.data
        .map { it[Keys.TAG_SUGGESTIONS] ?: true }
        .distinctUntilChanged()

    suspend fun setTagSuggestions(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.TAG_SUGGESTIONS] = isOn }
    }

    /** Whether the tag editor shows everything that a file can have. In the simple mode of the app it never does. */
    val tagEditorAdvanced: Flow<Boolean> = context.settingsDataStore.data
        .map { it[Keys.TAG_ADVANCED] ?: false }
        .distinctUntilChanged()

    suspend fun setTagEditorAdvanced(isAdvanced: Boolean) {
        context.settingsDataStore.edit { it[Keys.TAG_ADVANCED] = isAdvanced }
    }

    val lyricsFont: Flow<LyricsFont> = context.settingsDataStore.data
        .map { prefs -> LyricsFont.entries.find { it.name == prefs[Keys.LYRICS_FONT] } ?: LyricsFont.GROTESK }
        .distinctUntilChanged()

    suspend fun setLyricsFont(font: LyricsFont) {
        context.settingsDataStore.edit { it[Keys.LYRICS_FONT] = font.name }
    }

    val lyricsIcons: Flow<LyricsIcons> = context.settingsDataStore.data
        .map { prefs -> prefs[Keys.LYRICS_ICONS]?.let { runCatching { json.decodeFromString<LyricsIcons>(it) }.getOrNull() }?.normalized() ?: LyricsIcons() }
        .distinctUntilChanged()

    suspend fun setLyricsIcons(icons: LyricsIcons) {
        context.settingsDataStore.edit { it[Keys.LYRICS_ICONS] = json.encodeToString(icons.normalized()) }
    }

    /** How everything looks now. */
    val look: Flow<Look> = combine(
        combine(themeConfig, visualizer, ::Pair), coverLook, playerBackground, progressEffect, combine(lyricsFont, lyricsIcons, ::Pair)
    ) { (theme, visualizer), cover, background, progress, (font, icons) ->
        Look(
            theme = theme.mode, darkMode = theme.darkMode, palette = theme.customPalette, frame = visualizer.frame, effect = cover.effect,
            motion = cover.motion, hasVisualizer = visualizer.isEnabled, visualizer = visualizer.style, visualizerOpacity = visualizer.opacity,
            visualizerSize = visualizer.size, background = background.effect, backgroundVisibility = background.visibility,
            progress = progress, lyricsFont = font, lyricsIcons = icons, titleFont = theme.titleFont
        ).normalized()
    }.distinctUntilChanged()

    /** All at once, so that nothing is seen half changed. */
    suspend fun setLook(look: Look) {
        val shown = look.normalized()
        context.settingsDataStore.edit {
            it[Keys.THEME_MODE] = shown.theme.name
            it[Keys.DARK_MODE] = shown.darkMode.name
            if (shown.theme == ThemeMode.HUICHOL) it[Keys.TITLE_FONT] = shown.titleFont.name
            shown.palette?.let { palette -> it[Keys.CUSTOM_PALETTE] = json.encodeToString(palette) }
            it[Keys.COVER_FRAME] = shown.frame.name
            it[Keys.COVER_EFFECT] = shown.effect?.name.orEmpty()
            it[Keys.COVER_MOTION] = shown.motion.name
            it[Keys.VISUALIZER_ENABLED] = shown.hasVisualizer
            it[Keys.VISUALIZER_STYLE] = shown.visualizer.name
            it[Keys.VISUALIZER_OPACITY] = shown.visualizerOpacity
            it[Keys.VISUALIZER_SIZE] = shown.visualizerSize
            it[Keys.BACKGROUND_EFFECT] = shown.background.name
            it[Keys.BACKGROUND_VISIBILITY] = shown.backgroundVisibility
            it[Keys.PROGRESS_EFFECT] = shown.progress.name
            it[Keys.LYRICS_FONT] = shown.lyricsFont.name
            it[Keys.LYRICS_ICONS] = json.encodeToString(shown.lyricsIcons)
        }
    }

    val ownBuilds: Flow<List<OwnBuild>> = context.settingsDataStore.data.map { OwnBuild.decode(it[Keys.OWN_BUILDS]) }.distinctUntilChanged()

    /** A new one, or another version of one that is there. */
    suspend fun saveBuild(build: OwnBuild) = updateBuilds { OwnBuild.merge(it, listOf(build)) }

    /** How many of the [files] were new. */
    suspend fun addBuilds(files: List<LookFile>, unnamed: String): Int {
        var added = 0
        updateBuilds { here ->
            val builds = LookFile.newBuilds(files, here, unnamed)
            added = builds.size
            here + builds
        }
        return added
    }

    suspend fun deleteBuild(id: String) = updateBuilds { builds -> builds.filter { it.id != id } }

    private suspend fun updateBuilds(change: (List<OwnBuild>) -> List<OwnBuild>) {
        context.settingsDataStore.edit { it[Keys.OWN_BUILDS] = OwnBuild.encode(change(OwnBuild.decode(it[Keys.OWN_BUILDS]))) }
    }

    /** Where the new music is until it is organized. Null while the user has not chosen it. */
    val newMusicPlace: Flow<FolderPlace?> = context.settingsDataStore.data.map { FolderPlace.decode(it[Keys.NEW_MUSIC_PLACE]) }.distinctUntilChanged()

    /** The last one to which it was moved. */
    val newMusicDestination: Flow<FolderPlace?> =
        context.settingsDataStore.data.map { FolderPlace.decode(it[Keys.NEW_MUSIC_DESTINATION]) }.distinctUntilChanged()

    val newMusicGrid: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.NEW_MUSIC_GRID] ?: true }.distinctUntilChanged()

    suspend fun setNewMusicGrid(isGrid: Boolean) {
        context.settingsDataStore.edit { it[Keys.NEW_MUSIC_GRID] = isGrid }
    }

    val newMusicLayout: Flow<MoveLayout> =
        context.settingsDataStore.data.map { prefs -> MoveLayout.entries.find { it.name == prefs[Keys.NEW_MUSIC_LAYOUT] } ?: MoveLayout.ARTIST_ALBUM }.distinctUntilChanged()

    suspend fun setNewMusicPlace(place: FolderPlace?) {
        context.settingsDataStore.edit { if (place == null) it -= Keys.NEW_MUSIC_PLACE else it[Keys.NEW_MUSIC_PLACE] = place.encode() }
    }

    suspend fun setNewMusicMove(destination: FolderPlace, layout: MoveLayout) {
        context.settingsDataStore.edit {
            it[Keys.NEW_MUSIC_DESTINATION] = destination.encode()
            it[Keys.NEW_MUSIC_LAYOUT] = layout.name
        }
    }

    /** How much later than the player says the song is heard in the game. Bluetooth has its own. */
    fun gameDelayMs(isBluetooth: Boolean): Flow<Int> = context.settingsDataStore.data
        .map { prefs -> prefs[if (isBluetooth) Keys.GAME_DELAY_BLUETOOTH else Keys.GAME_DELAY] ?: 0 }
        .distinctUntilChanged()

    suspend fun setGameDelayMs(isBluetooth: Boolean, delayMs: Int) {
        context.settingsDataStore.edit { it[if (isBluetooth) Keys.GAME_DELAY_BLUETOOTH else Keys.GAME_DELAY] = delayMs }
    }

    val gameOptions: Flow<GameOptions> = context.settingsDataStore.data.map { prefs ->
        val usual = GameOptions()
        GameOptions(
            shape = TapShape.entries.find { it.name == prefs[Keys.GAME_TAP_SHAPE] } ?: usual.shape,
            size = TapSize.entries.find { it.name == prefs[Keys.GAME_TAP_SIZE] } ?: usual.size,
            area = TapArea.entries.find { it.name == prefs[Keys.GAME_TAP_AREA] } ?: usual.area,
            breaksNotes = prefs[Keys.GAME_BREAKS_NOTES] ?: usual.breaksNotes
        )
    }.distinctUntilChanged()

    /** The ids of the last songs that were played in the game, the last one first. Also those that were left before their end. */
    val gameRecent: Flow<List<Long>> = context.settingsDataStore.data.map { it.gameRecent() }.distinctUntilChanged()

    suspend fun addGameRecent(trackId: Long) {
        context.settingsDataStore.edit { it[Keys.GAME_RECENT] = (listOf(trackId) + it.gameRecent()).distinct().take(MAX_GAME_RECENT).joinToString(",") }
    }

    private fun Preferences.gameRecent(): List<Long> = this[Keys.GAME_RECENT]?.split(',')?.mapNotNull(String::toLongOrNull).orEmpty()

    suspend fun setGameOptions(options: GameOptions) {
        context.settingsDataStore.edit {
            it[Keys.GAME_TAP_SHAPE] = options.shape.name
            it[Keys.GAME_TAP_SIZE] = options.size.name
            it[Keys.GAME_TAP_AREA] = options.area.name
            it[Keys.GAME_BREAKS_NOTES] = options.breaksNotes
        }
    }

    /** The puzzle that was left before its end. */
    val savedPuzzle: Flow<SavedPuzzle?> = context.settingsDataStore.data
        .map { prefs -> prefs[Keys.PUZZLE_SAVED]?.let(SavedPuzzle::decode) }
        .distinctUntilChanged()

    suspend fun setSavedPuzzle(saved: SavedPuzzle?) {
        context.settingsDataStore.edit { if (saved == null) it -= Keys.PUZZLE_SAVED else it[Keys.PUZZLE_SAVED] = saved.encode() }
    }

    /** How many puzzles the app was asked to solve. */
    val puzzleAutoSolves: Flow<Int> = context.settingsDataStore.data.map { it[Keys.PUZZLE_AUTO_SOLVES] ?: 0 }.distinctUntilChanged()

    suspend fun countPuzzleAutoSolve() {
        context.settingsDataStore.edit { it[Keys.PUZZLE_AUTO_SOLVES] = (it[Keys.PUZZLE_AUTO_SOLVES] ?: 0) + 1 }
    }

    /** Whether the pieces of the puzzle have their number. */
    val puzzleNumbers: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.PUZZLE_NUMBERS] ?: false }.distinctUntilChanged()

    suspend fun setPuzzleNumbers(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.PUZZLE_NUMBERS] = isOn }
    }

    val headsetSettings: Flow<HeadsetSettings> = context.settingsDataStore.data
        .map(::readHeadsetSettings)
        .distinctUntilChanged()

    private fun readHeadsetSettings(prefs: Preferences): HeadsetSettings {
        val default = HeadsetSettings()
        fun action(key: Preferences.Key<String>, fallback: HeadsetAction) =
            HeadsetAction.entries.find { it.name == prefs[key] } ?: fallback
        return HeadsetSettings(
            pauseOnDisconnect = prefs[Keys.HEADSET_PAUSE] ?: default.pauseOnDisconnect,
            resumeOnBluetooth = prefs[Keys.HEADSET_RESUME_BLUETOOTH] ?: default.resumeOnBluetooth,
            resumeOnWired = prefs[Keys.HEADSET_RESUME_WIRED] ?: default.resumeOnWired,
            resumeOnlyAfterDisconnect = prefs[Keys.HEADSET_RESUME_ONLY_AFTER_DISCONNECT] ?: default.resumeOnlyAfterDisconnect,
            ignorePlaySeconds = prefs[Keys.HEADSET_IGNORE_PLAY] ?: default.ignorePlaySeconds,
            doublePress = action(Keys.HEADSET_DOUBLE_PRESS, default.doublePress),
            triplePress = action(Keys.HEADSET_TRIPLE_PRESS, default.triplePress)
        )
    }

    suspend fun updateHeadsetSettings(transform: (HeadsetSettings) -> HeadsetSettings) {
        context.settingsDataStore.edit {
            val settings = transform(readHeadsetSettings(it))
            it[Keys.HEADSET_PAUSE] = settings.pauseOnDisconnect
            it[Keys.HEADSET_RESUME_BLUETOOTH] = settings.resumeOnBluetooth
            it[Keys.HEADSET_RESUME_WIRED] = settings.resumeOnWired
            it[Keys.HEADSET_RESUME_ONLY_AFTER_DISCONNECT] = settings.resumeOnlyAfterDisconnect
            it[Keys.HEADSET_IGNORE_PLAY] = settings.ignorePlaySeconds
            it[Keys.HEADSET_DOUBLE_PRESS] = settings.doublePress.name
            it[Keys.HEADSET_TRIPLE_PRESS] = settings.triplePress.name
        }
    }

    /** See [com.jehutyx.apps.xpidermetal.core.util.FairShuffle]. */
    suspend fun getShuffleRoundStart(): Long =
        context.settingsDataStore.data.first()[Keys.SHUFFLE_ROUND_START] ?: 0L

    suspend fun setShuffleRoundStart(timeMs: Long) {
        context.settingsDataStore.edit { it[Keys.SHUFFLE_ROUND_START] = timeMs }
    }

    val shuffleMethod: Flow<ShuffleMethod> = context.settingsDataStore.data
        .map { prefs -> ShuffleMethod.entries.find { it.name == prefs[Keys.SHUFFLE_METHOD] } ?: ShuffleMethod.ROUNDS }
        .distinctUntilChanged()

    suspend fun setShuffleMethod(method: ShuffleMethod) {
        context.settingsDataStore.edit { it[Keys.SHUFFLE_METHOD] = method.name }
    }

    val sleepSettings: Flow<SleepSettings> = context.settingsDataStore.data
        .map { prefs ->
            val default = SleepSettings()
            SleepSettings(
                bySongs = prefs[Keys.SLEEP_BY_SONGS] ?: default.bySongs,
                minutes = (prefs[Keys.SLEEP_MINUTES] ?: default.minutes).coerceIn(SleepSettings.MINUTE_STEP, SleepSettings.MAX_MINUTES),
                songs = (prefs[Keys.SLEEP_SONGS] ?: default.songs).coerceIn(1, SleepSettings.MAX_SONGS),
                finishesSong = prefs[Keys.SLEEP_FINISHES_SONG] ?: default.finishesSong,
                changesVolume = prefs[Keys.SLEEP_CHANGES_VOLUME] ?: default.changesVolume,
                volumePercent = (prefs[Keys.SLEEP_VOLUME] ?: default.volumePercent).coerceIn(SleepSettings.VOLUMES)
            )
        }
        .distinctUntilChanged()

    suspend fun setSleepSettings(settings: SleepSettings) {
        context.settingsDataStore.edit {
            it[Keys.SLEEP_BY_SONGS] = settings.bySongs
            it[Keys.SLEEP_MINUTES] = settings.minutes
            it[Keys.SLEEP_SONGS] = settings.songs
            it[Keys.SLEEP_FINISHES_SONG] = settings.finishesSong
            it[Keys.SLEEP_CHANGES_VOLUME] = settings.changesVolume
            it[Keys.SLEEP_VOLUME] = settings.volumePercent
        }
    }

    /** Whether the user went through the welcome, or skipped it. */
    val wasWelcomeSeen: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.WELCOME_SEEN] ?: false }.distinctUntilChanged()

    suspend fun setWelcomeSeen(wasSeen: Boolean) {
        context.settingsDataStore.edit { it[Keys.WELCOME_SEEN] = wasSeen }
    }

    val appMode: Flow<AppMode> = context.settingsDataStore.data
        .map { prefs -> AppMode.entries.find { it.name == prefs[Keys.APP_MODE] } ?: AppMode.ADVANCED }
        .distinctUntilChanged()

    suspend fun setAppMode(mode: AppMode) {
        context.settingsDataStore.edit { it[Keys.APP_MODE] = mode.name }
    }

    /** Null if the user didn't tell it. */
    val birthday: Flow<LocalDate?> = context.settingsDataStore.data
        .map { prefs -> prefs[Keys.BIRTHDAY]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
        .distinctUntilChanged()

    suspend fun setBirthday(day: LocalDate?) {
        context.settingsDataStore.edit { if (day == null) it -= Keys.BIRTHDAY else it[Keys.BIRTHDAY] = day.toString() }
    }

    val homeLayout: Flow<HomeLayout> = context.settingsDataStore.data
        .map { prefs -> prefs[Keys.HOME_LAYOUT]?.let(HomeLayout::decode) ?: HomeLayout() }
        .distinctUntilChanged()

    suspend fun setHomeLayout(layout: HomeLayout) {
        context.settingsDataStore.edit { it[Keys.HOME_LAYOUT] = layout.encode() }
    }

    /** The backup that is kept in Drive, and when it was last written. Only this phone has the permission for it. */
    val driveBackup: Flow<Pair<String, Long>?> = context.settingsDataStore.data
        .map { prefs -> prefs[Keys.DRIVE_FILE]?.let { it to (prefs[Keys.DRIVE_BACKUP_MS] ?: 0L) } }
        .distinctUntilChanged()

    suspend fun setDriveBackup(file: String?, atMs: Long) {
        context.settingsDataStore.edit {
            if (file == null) it -= Keys.DRIVE_FILE else it[Keys.DRIVE_FILE] = file
            it[Keys.DRIVE_BACKUP_MS] = atMs
        }
    }

    /** The last month whose summary was closed in Home, such as 2026-12. */
    val closedRecap: Flow<String?> = context.settingsDataStore.data.map { it[Keys.RECAP_CLOSED] }.distinctUntilChanged()

    suspend fun setClosedRecap(month: String) {
        context.settingsDataStore.edit { it[Keys.RECAP_CLOSED] = month }
    }

    val audioSettings: Flow<AudioSettings> = context.settingsDataStore.data.map { prefs ->
        val eqPreset = prefs[Keys.EQ_PRESET]
            ?.let { runCatching { EqPreset.valueOf(it) }.getOrNull() }
            ?: EqPreset.METAL

        val customBands = prefs[Keys.EQ_CUSTOM_BANDS]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: EqPreset.METAL.bandLevelsMb

        val rgMode = prefs[Keys.REPLAY_GAIN_MODE]
            ?.let { runCatching { ReplayGainMode.valueOf(it) }.getOrNull() }
            ?: ReplayGainMode.TRACK

        AudioSettings(
            isAuto = prefs[Keys.EQ_AUTO] ?: false,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPreset = eqPreset,
            customBandLevelsMb = customBands,
            bassBoostStrength = (prefs[Keys.BASS_BOOST] ?: 0).coerceIn(0, 1000),
            replayGainMode = rgMode,
            replayGainPreampDb = (prefs[Keys.REPLAY_GAIN_PREAMP] ?: 0f).coerceIn(-12f, 12f),
            replayGainFallbackDb = (prefs[Keys.REPLAY_GAIN_FALLBACK] ?: 0f).coerceIn(-12f, 12f),
            gaplessEnabled = prefs[Keys.GAPLESS_ENABLED] ?: true
        )
    }

    val mixSettings: Flow<MixSettings> = context.settingsDataStore.data
        .map { prefs ->
            val default = MixSettings()
            MixSettings(
                fadeSeconds = (prefs[Keys.MIX_FADE] ?: default.fadeSeconds).coerceIn(MixSettings.FADES),
                matchesTempo = prefs[Keys.MIX_MATCH_TEMPO] ?: default.matchesTempo
            )
        }
        .distinctUntilChanged()

    suspend fun setMixSettings(settings: MixSettings) {
        context.settingsDataStore.edit {
            it[Keys.MIX_FADE] = settings.fadeSeconds
            it[Keys.MIX_MATCH_TEMPO] = settings.matchesTempo
        }
    }

    /** With AI, the one that is chosen in Settings. Null if that one can't tell a mood. */
    val moodSource: Flow<MoodSource?> = context.settingsDataStore.data
        .map { prefs ->
            // Before, the name of the AI was here
            val usesAi = prefs[Keys.MOOD_SOURCE].let { it != null && it != MoodSource.PHONE.name }
            if (usesAi) engineOf(prefs).moodSource else MoodSource.PHONE
        }
        .distinctUntilChanged()

    suspend fun setUsesAiForMood(usesAi: Boolean) {
        context.settingsDataStore.edit { it[Keys.MOOD_SOURCE] = if (usesAi) MOOD_WITH_AI else MoodSource.PHONE.name }
    }

    private fun engineOf(prefs: Preferences): AiSyncEngine =
        AiSyncEngine.entries.find { it.name == prefs[Keys.AI_ENGINE] } ?: AiSyncEngine.GEMINI_AUDIO

    /** Each AI has its own. */
    fun lastAiMood(source: MoodSource): Flow<Mood?> = context.settingsDataStore.data
        .map { prefs -> Mood.entries.find { it.name == prefs[lastAiMoodKey(source)] } }
        .distinctUntilChanged()

    suspend fun setLastAiMood(source: MoodSource, mood: Mood) {
        context.settingsDataStore.edit { it[lastAiMoodKey(source)] = mood.name }
    }

    private fun lastAiMoodKey(source: MoodSource) = stringPreferencesKey("last_ai_mood_${source.name}")

    /** Those of which the user knows that they are AI and what is sent to them. */
    val acceptedAiMoods: Flow<Set<MoodSource>> = context.settingsDataStore.data
        .map { prefs -> prefs[Keys.AI_MOOD_ACCEPTED].orEmpty().mapNotNullTo(HashSet()) { name -> MoodSource.entries.find { it.name == name } } }
        .distinctUntilChanged()

    suspend fun acceptAiMood(source: MoodSource) {
        context.settingsDataStore.edit { it[Keys.AI_MOOD_ACCEPTED] = it[Keys.AI_MOOD_ACCEPTED].orEmpty() + source.name }
    }

    /** Whether the whole library has to be measured, once the user has asked for a mood that needs it. */
    val analyzesLibrary: Flow<Boolean> = context.settingsDataStore.data
        .map { it[Keys.ANALYZE_LIBRARY] ?: false }
        .distinctUntilChanged()

    suspend fun setAnalyzesLibrary(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.ANALYZE_LIBRARY] = isOn }
    }

    val lyricsSettings: Flow<LyricsSettings> = combine(
        context.settingsDataStore.data,
        secretStore.secrets
    ) { prefs, secrets ->
        val sites = prefs[Keys.SCRAPER_SITES_JSON]
            ?.let { runCatching { json.decodeFromString<List<ScraperSiteConfig>>(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: ScraperSiteConfig.Defaults

        LyricsSettings(
            musixmatchApiKey = secrets[Secret.MUSIXMATCH_API_KEY].orEmpty(),
            geniusAccessToken = secrets[Secret.GENIUS_ACCESS_TOKEN].orEmpty(),
            writeId3SyltFrame = prefs[Keys.WRITE_ID3_SYLT] ?: false,
            saveTarget = LyricsSaveTarget.entries.find { it.name == prefs[Keys.LYRICS_SAVE_TARGET] } ?: LyricsSaveTarget.BOTH,
            enableHeadlessScraperByDefault = prefs[Keys.ENABLE_HEADLESS_SCRAPER] ?: true,
            scraperSites = sites,
            letsChoose = prefs[Keys.CHOOSE_LYRICS] ?: true
        )
    }

    val aiSyncSettings: Flow<AiSyncSettings> = combine(
        context.settingsDataStore.data,
        secretStore.secrets
    ) { prefs, secrets ->
        val engine = engineOf(prefs)
        val localApp = LocalAiApp.entries.find { it.name == prefs[Keys.LOCAL_AI_APP] } ?: LocalAiApp.POCKETPAL

        AiSyncSettings(
            preferredEngine = engine,
            geminiApiKey = secrets[Secret.GEMINI_API_KEY].orEmpty(),
            geminiModel = prefs[Keys.GEMINI_MODEL]?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash",
            openAiApiKey = secrets[Secret.OPENAI_API_KEY].orEmpty(),
            ollamaUrl = prefs[Keys.OLLAMA_URL].orEmpty(),
            ollamaLyricsModel = prefs[Keys.OLLAMA_LYRICS_MODEL].orEmpty(),
            ollamaMoodModel = prefs[Keys.OLLAMA_MOOD_MODEL].orEmpty(),
            localApp = localApp,
            localUrl = prefs[Keys.LOCAL_AI_URL] ?: localApp.address,
            localModel = prefs[Keys.LOCAL_AI_MODEL].orEmpty(),
            localApiKey = secrets[Secret.LOCAL_AI_KEY].orEmpty(),
            localImageUrl = prefs[Keys.LOCAL_IMAGE_URL].orEmpty(),
            localImageKey = secrets[Secret.LOCAL_IMAGE_KEY].orEmpty(),
            whisperXServerUrl = prefs[Keys.WHISPERX_URL].orEmpty(),
            whisperXAuthToken = secrets[Secret.WHISPERX_AUTH_TOKEN].orEmpty(),
            generateEnhancedWordTimings = prefs[Keys.AI_ENHANCED_WORDS] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setTitleFont(font: TitleFont) {
        context.settingsDataStore.edit { it[Keys.TITLE_FONT] = font.name }
    }

    suspend fun setDarkMode(pref: DarkModePreference) {
        context.settingsDataStore.edit { it[Keys.DARK_MODE] = pref.name }
    }

    suspend fun setCustomPalette(palette: CustomThemePalette) {
        context.settingsDataStore.edit {
            it[Keys.CUSTOM_PALETTE] = json.encodeToString(palette)
            it[Keys.THEME_MODE] = ThemeMode.CUSTOM.name
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun setAutoEq(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.EQ_AUTO] = isOn }
    }

    /** The tree that the user chose for what is downloaded from YouTube. Only this phone has the permission for it. */
    val youTubeFolder: Flow<String?> = context.settingsDataStore.data.map { it[Keys.YOUTUBE_FOLDER] }.distinctUntilChanged()

    suspend fun setYouTubeFolder(tree: String) {
        context.settingsDataStore.edit { it[Keys.YOUTUBE_FOLDER] = tree }
    }

    val youTubeQuality: Flow<YouTubeQuality> = context.settingsDataStore.data
        .map { prefs ->
            val default = YouTubeQuality()
            YouTubeQuality(
                video = YouTubeVideoQuality.entries.find { it.name == prefs[Keys.YOUTUBE_VIDEO_QUALITY] } ?: default.video,
                audio = YouTubeAudioQuality.entries.find { it.name == prefs[Keys.YOUTUBE_AUDIO_QUALITY] } ?: default.audio
            )
        }
        .distinctUntilChanged()

    suspend fun setYouTubeQuality(quality: YouTubeQuality) {
        context.settingsDataStore.edit {
            it[Keys.YOUTUBE_VIDEO_QUALITY] = quality.video.name
            it[Keys.YOUTUBE_AUDIO_QUALITY] = quality.audio.name
        }
    }

    /** Which stations are shown. Everything is empty at first, which is the whole world. */
    val radioFilter: Flow<RadioFilter> = context.settingsDataStore.data.map { prefs ->
        RadioFilter(prefs[Keys.RADIO_COUNTRY].orEmpty(), prefs[Keys.RADIO_LANGUAGE].orEmpty(), prefs[Keys.RADIO_MIN_KBPS] ?: 0)
    }.distinctUntilChanged()

    suspend fun setRadioFilter(filter: RadioFilter) {
        context.settingsDataStore.edit {
            it[Keys.RADIO_COUNTRY] = filter.countryCode
            it[Keys.RADIO_LANGUAGE] = filter.language
            it[Keys.RADIO_MIN_KBPS] = filter.minKbps
        }
    }

    val podcastSpeed: Flow<Float> = context.settingsDataStore.data.map { (it[Keys.PODCAST_SPEED] ?: 1f).coerceIn(0.5f, 3f) }.distinctUntilChanged()

    suspend fun setPodcastSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.PODCAST_SPEED] = speed }
    }

    /** Whether the user already said that the radio and the podcasts can use mobile data. */
    val isBroadcastDataAccepted: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.BROADCAST_DATA_ACCEPTED] ?: false }

    suspend fun setBroadcastDataAccepted() {
        context.settingsDataStore.edit { it[Keys.BROADCAST_DATA_ACCEPTED] = true }
    }

    /** When a newer yt-dlp was looked for. */
    val ytDlpCheckedMs: Flow<Long> = context.settingsDataStore.data.map { it[Keys.YTDLP_CHECKED_MS] ?: 0L }

    suspend fun setYtDlpCheckedMs(atMs: Long) {
        context.settingsDataStore.edit { it[Keys.YTDLP_CHECKED_MS] = atMs }
    }

    /** Which page of each source is the one of [artist], where the user said so. By the name of the source. */
    fun bandChoices(artist: String): Flow<Map<String, String>> = context.settingsDataStore.data
        .map { choicesOf(it)[bandKey(artist)].orEmpty() }
        .distinctUntilChanged()

    suspend fun setBandChoice(artist: String, source: String, page: String) {
        context.settingsDataStore.edit { prefs ->
            val all = choicesOf(prefs)
            val ofArtist = all[bandKey(artist)].orEmpty() + (source to page)
            prefs[Keys.BAND_CHOICES] = Json.encodeToString(all + (bandKey(artist) to ofArtist))
        }
    }

    private fun bandKey(artist: String) = artist.trim().lowercase()

    private fun choicesOf(prefs: Preferences): Map<String, Map<String, String>> = prefs[Keys.BAND_CHOICES]
        ?.let { runCatching { Json.decodeFromString<Map<String, Map<String, String>>>(it) }.getOrNull() }.orEmpty()

    /** The presets that the user chose for some genres. The automatic equalizer uses them. */
    val genreEqualizers: Flow<Map<String, EqPreset>> = context.settingsDataStore.data
        .map { genresOf(it).mapNotNull { (genre, name) -> EqPreset.entries.find { it.name == name }?.let { genre to it } }.toMap() }
        .distinctUntilChanged()

    /** @param preset null to leave it to the automatic one */
    suspend fun setGenreEqualizer(genre: String, preset: EqPreset?) {
        context.settingsDataStore.edit { prefs ->
            val others = genresOf(prefs) - genre
            prefs[Keys.EQ_OF_GENRES] = Json.encodeToString(if (preset == null) others else others + (genre to preset.name))
        }
    }

    private fun genresOf(prefs: Preferences): Map<String, String> =
        prefs[Keys.EQ_OF_GENRES]?.let { runCatching { Json.decodeFromString<Map<String, String>>(it) }.getOrNull() }.orEmpty()

    suspend fun setEqPreset(preset: EqPreset) {
        context.settingsDataStore.edit {
            it[Keys.EQ_PRESET] = preset.name
            if (preset != EqPreset.CUSTOM) {
                it[Keys.EQ_CUSTOM_BANDS] = preset.bandLevelsMb.joinToString(",")
            }
        }
    }

    suspend fun setCustomBandLevels(levelsMb: List<Int>) {
        context.settingsDataStore.edit {
            it[Keys.EQ_PRESET] = EqPreset.CUSTOM.name
            it[Keys.EQ_CUSTOM_BANDS] = levelsMb.joinToString(",")
        }
    }

    suspend fun setBassBoost(strength: Int) {
        context.settingsDataStore.edit { it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    }

    suspend fun setReplayGainMode(mode: ReplayGainMode) {
        context.settingsDataStore.edit { it[Keys.REPLAY_GAIN_MODE] = mode.name }
    }

    suspend fun setReplayGainPreamp(db: Float) {
        context.settingsDataStore.edit { it[Keys.REPLAY_GAIN_PREAMP] = db.coerceIn(-12f, 12f) }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.GAPLESS_ENABLED] = enabled }
    }

    suspend fun setMusixmatchApiKey(key: String) {
        secretStore.set(Secret.MUSIXMATCH_API_KEY, key)
    }

    suspend fun setGeniusAccessToken(token: String) {
        secretStore.set(Secret.GENIUS_ACCESS_TOKEN, token)
    }

    suspend fun setLyricsSaveTarget(target: LyricsSaveTarget) {
        context.settingsDataStore.edit { it[Keys.LYRICS_SAVE_TARGET] = target.name }
    }

    suspend fun setWriteId3SyltFrame(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WRITE_ID3_SYLT] = enabled }
    }

    suspend fun setEnableHeadlessScraper(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ENABLE_HEADLESS_SCRAPER] = enabled }
    }

    /** After how many skips in a row a song is asked about. */
    val skipLimit: Flow<Int> = context.settingsDataStore.data
        .map { (it[Keys.SKIP_LIMIT] ?: SongSkip.DEFAULT_TIMES).coerceIn(SongSkip.TIMES) }
        .distinctUntilChanged()

    suspend fun setSkipLimit(times: Int) {
        context.settingsDataStore.edit { it[Keys.SKIP_LIMIT] = times.coerceIn(SongSkip.TIMES) }
    }

    suspend fun setChooseLyrics(isOn: Boolean) {
        context.settingsDataStore.edit { it[Keys.CHOOSE_LYRICS] = isOn }
    }

    suspend fun setScraperSites(sites: List<ScraperSiteConfig>) {
        context.settingsDataStore.edit {
            it[Keys.SCRAPER_SITES_JSON] = json.encodeToString(sites)
        }
    }

    suspend fun setAiSyncEngine(engine: AiSyncEngine) {
        context.settingsDataStore.edit { it[Keys.AI_ENGINE] = engine.name }
    }

    suspend fun setGeminiApiKey(key: String) {
        secretStore.set(Secret.GEMINI_API_KEY, key)
    }

    suspend fun setGeminiModel(model: String) {
        context.settingsDataStore.edit { it[Keys.GEMINI_MODEL] = model.trim() }
    }

    val geminiUsage: Flow<GeminiUsageTotals> = context.settingsDataStore.data
        .map { it.geminiUsage() }
        .distinctUntilChanged()

    suspend fun addGeminiUsage(usage: GeminiUsage) {
        context.settingsDataStore.edit {
            val totals = it.geminiUsage().plus(usage, System.currentTimeMillis())
            it[Keys.GEMINI_REQUESTS] = totals.requests
            it[Keys.GEMINI_INPUT] = totals.tokens.input
            it[Keys.GEMINI_OUTPUT] = totals.tokens.output
            it[Keys.GEMINI_TOTAL] = totals.tokens.total
            it[Keys.GEMINI_LAST_INPUT] = usage.input
            it[Keys.GEMINI_LAST_OUTPUT] = usage.output
            it[Keys.GEMINI_LAST_TOTAL] = usage.total
            it[Keys.GEMINI_SINCE] = totals.sinceMs
        }
    }

    private fun Preferences.geminiUsage() = GeminiUsageTotals(
        requests = this[Keys.GEMINI_REQUESTS] ?: 0,
        tokens = GeminiUsage(this[Keys.GEMINI_INPUT] ?: 0L, this[Keys.GEMINI_OUTPUT] ?: 0L, this[Keys.GEMINI_TOTAL] ?: 0L),
        last = this[Keys.GEMINI_LAST_TOTAL]?.let {
            GeminiUsage(this[Keys.GEMINI_LAST_INPUT] ?: 0L, this[Keys.GEMINI_LAST_OUTPUT] ?: 0L, it)
        },
        sinceMs = this[Keys.GEMINI_SINCE] ?: 0L
    )

    suspend fun setOpenAiApiKey(key: String) {
        secretStore.set(Secret.OPENAI_API_KEY, key)
    }

    suspend fun setOllamaUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.OLLAMA_URL] = url.trim() }
    }

    suspend fun setOllamaLyricsModel(model: String) {
        context.settingsDataStore.edit { it[Keys.OLLAMA_LYRICS_MODEL] = model }
    }

    suspend fun setOllamaMoodModel(model: String) {
        context.settingsDataStore.edit { it[Keys.OLLAMA_MOOD_MODEL] = model }
    }

    /** Each one listens somewhere else and has its own models. */
    suspend fun setLocalAiApp(app: LocalAiApp) {
        context.settingsDataStore.edit {
            it[Keys.LOCAL_AI_APP] = app.name
            it[Keys.LOCAL_AI_URL] = app.address
            it[Keys.LOCAL_AI_MODEL] = ""
        }
    }

    suspend fun setLocalAiUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.LOCAL_AI_URL] = url.trim() }
    }

    suspend fun setLocalAiModel(model: String) {
        context.settingsDataStore.edit { it[Keys.LOCAL_AI_MODEL] = model }
    }

    suspend fun setLocalAiKey(key: String) {
        secretStore.set(Secret.LOCAL_AI_KEY, key)
    }

    suspend fun setLocalImageKey(key: String) {
        secretStore.set(Secret.LOCAL_IMAGE_KEY, key)
    }

    suspend fun setLocalImageUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.LOCAL_IMAGE_URL] = url.trim() }
    }

    suspend fun setWhisperXServerUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.WHISPERX_URL] = url.trim() }
    }

    suspend fun setWhisperXAuthToken(token: String) {
        secretStore.set(Secret.WHISPERX_AUTH_TOKEN, token)
    }

    suspend fun setAiEnhancedWords(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AI_ENHANCED_WORDS] = enabled }
    }

    /** The last one that was used, see [FileNamePattern]. */
    val fileNamePattern: Flow<String> = context.settingsDataStore.data
        .map { it[Keys.FILE_NAME_PATTERN] ?: FileNamePattern.EXAMPLES.first() }

    suspend fun setFileNamePattern(pattern: String) {
        context.settingsDataStore.edit { it[Keys.FILE_NAME_PATTERN] = pattern }
    }

    /** Whether the access to all the files was already asked for, to not insist each time that the app opens. */
    val wasFileAccessAsked: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.FILE_ACCESS_ASKED] ?: false }

    suspend fun setFileAccessAsked() {
        context.settingsDataStore.edit { it[Keys.FILE_ACCESS_ASKED] = true }
    }
}

/** More than are shown, since some may not be in the phone any more. */
private const val MAX_GAME_RECENT = 60
