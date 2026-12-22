package com.xpidermetal.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.AppLanguage
import com.xpidermetal.app.core.model.AudioSettings
import com.xpidermetal.app.core.model.CustomThemePalette
import com.xpidermetal.app.core.model.DarkModePreference
import com.xpidermetal.app.core.model.EqPreset
import com.xpidermetal.app.core.model.LocalAiModelSpec
import com.xpidermetal.app.core.model.LyricsSettings
import com.xpidermetal.app.core.model.ReplayGainMode
import com.xpidermetal.app.core.model.ScraperSiteConfig
import com.xpidermetal.app.core.model.ThemeConfig
import com.xpidermetal.app.core.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "xpidermetal_settings"
)

@Singleton
class AppSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val CUSTOM_PALETTE = stringPreferencesKey("custom_palette_json")
        val LANGUAGE = stringPreferencesKey("app_language")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_CUSTOM_BANDS = stringPreferencesKey("eq_custom_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
        val REPLAY_GAIN_PREAMP = floatPreferencesKey("replay_gain_preamp")
        val REPLAY_GAIN_FALLBACK = floatPreferencesKey("replay_gain_fallback")
        val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")

        // Phase 2: Lyrics sources, API keys, SYLT, and scraper sites
        val MUSIXMATCH_API_KEY = stringPreferencesKey("musixmatch_api_key")
        val GENIUS_ACCESS_TOKEN = stringPreferencesKey("genius_access_token")
        val WRITE_ID3_SYLT = booleanPreferencesKey("write_id3_sylt")
        val ENABLE_HEADLESS_SCRAPER = booleanPreferencesKey("enable_headless_scraper")
        val SCRAPER_SITES_JSON = stringPreferencesKey("scraper_sites_json")

        // Phase 4: AI Auto-Sync (On-device ONNX + Gemini / OpenAI Whisper / WhisperX)
        val AI_ENGINE = stringPreferencesKey("ai_sync_engine")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val OPENAI_API_KEY = stringPreferencesKey("openai_api_key")
        val WHISPERX_URL = stringPreferencesKey("whisperx_server_url")
        val WHISPERX_TOKEN = stringPreferencesKey("whisperx_auth_token")
        val LOCAL_MODEL_ID = stringPreferencesKey("local_ai_model_id")
        val AI_ENHANCED_WORDS = booleanPreferencesKey("ai_generate_enhanced_words")
    }

    val themeConfig: Flow<ThemeConfig> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.THEME_MODE]
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.AMOLED_DYNAMIC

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
            language = language
        )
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

    val lyricsSettings: Flow<LyricsSettings> = context.settingsDataStore.data.map { prefs ->
        val sites = prefs[Keys.SCRAPER_SITES_JSON]
            ?.let { runCatching { json.decodeFromString<List<ScraperSiteConfig>>(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: ScraperSiteConfig.Defaults

        LyricsSettings(
            musixmatchApiKey = prefs[Keys.MUSIXMATCH_API_KEY].orEmpty(),
            geniusAccessToken = prefs[Keys.GENIUS_ACCESS_TOKEN].orEmpty(),
            writeId3SyltFrame = prefs[Keys.WRITE_ID3_SYLT] ?: false,
            enableHeadlessScraperByDefault = prefs[Keys.ENABLE_HEADLESS_SCRAPER] ?: true,
            scraperSites = sites
        )
    }

    val aiSyncSettings: Flow<AiSyncSettings> = context.settingsDataStore.data.map { prefs ->
        val engine = prefs[Keys.AI_ENGINE]
            ?.let { runCatching { AiSyncEngine.valueOf(it) }.getOrNull() }
            ?: AiSyncEngine.GEMINI_AUDIO

        AiSyncSettings(
            preferredEngine = engine,
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty(),
            geminiModel = prefs[Keys.GEMINI_MODEL]?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash",
            openAiApiKey = prefs[Keys.OPENAI_API_KEY].orEmpty(),
            whisperXServerUrl = prefs[Keys.WHISPERX_URL].orEmpty(),
            whisperXAuthToken = prefs[Keys.WHISPERX_TOKEN].orEmpty(),
            selectedLocalModelId = prefs[Keys.LOCAL_MODEL_ID]?.takeIf { it.isNotBlank() }
                ?: LocalAiModelSpec.Catalog.first().id,
            generateEnhancedWordTimings = prefs[Keys.AI_ENHANCED_WORDS] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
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
        context.settingsDataStore.edit { it[Keys.MUSIXMATCH_API_KEY] = key.trim() }
    }

    suspend fun setGeniusAccessToken(token: String) {
        context.settingsDataStore.edit { it[Keys.GENIUS_ACCESS_TOKEN] = token.trim() }
    }

    suspend fun setWriteId3SyltFrame(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WRITE_ID3_SYLT] = enabled }
    }

    suspend fun setEnableHeadlessScraper(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ENABLE_HEADLESS_SCRAPER] = enabled }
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
        context.settingsDataStore.edit { it[Keys.GEMINI_API_KEY] = key.trim() }
    }

    suspend fun setGeminiModel(model: String) {
        context.settingsDataStore.edit { it[Keys.GEMINI_MODEL] = model.trim() }
    }

    suspend fun setOpenAiApiKey(key: String) {
        context.settingsDataStore.edit { it[Keys.OPENAI_API_KEY] = key.trim() }
    }

    suspend fun setWhisperXServerUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.WHISPERX_URL] = url.trim() }
    }

    suspend fun setWhisperXAuthToken(token: String) {
        context.settingsDataStore.edit { it[Keys.WHISPERX_TOKEN] = token.trim() }
    }

    suspend fun setSelectedLocalModelId(modelId: String) {
        context.settingsDataStore.edit { it[Keys.LOCAL_MODEL_ID] = modelId }
    }

    suspend fun setAiEnhancedWords(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AI_ENHANCED_WORDS] = enabled }
    }
}
