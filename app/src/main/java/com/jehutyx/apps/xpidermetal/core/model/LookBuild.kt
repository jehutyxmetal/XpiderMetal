package com.jehutyx.apps.xpidermetal.core.model

import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Everything that decides how the app and its player look. Its names are saved: those that a later version adds are read as the usual ones. */
@Serializable
data class Look(
    val theme: ThemeMode = ThemeMode.NOTHING,
    val darkMode: DarkModePreference = DarkModePreference.DARK,
    /** Only with the custom theme. */
    val palette: CustomThemePalette? = null,
    val frame: FrameStyle = FrameStyle.SPIKES,
    val effect: CoverEffect? = null,
    val motion: CoverMotion = CoverMotion.NONE,
    val hasVisualizer: Boolean = true,
    val visualizer: VisualizerStyle = VisualizerStyle.MATRIX,
    val visualizerOpacity: Float = 1f,
    val visualizerSize: Float = 1f,
    val background: BackgroundEffect = BackgroundEffect.PICTURE,
    val backgroundVisibility: Float = 0.24f,
    val progress: ProgressEffect = ProgressEffect.SEGMENTS,
    val lyricsFont: LyricsFont = LyricsFont.GROTESK,
    val lyricsIcons: LyricsIcons = LyricsIcons(),
    /** Only with the Huichol theme. */
    val titleFont: TitleFont = TitleFont.METAL
) {
    /** Without what is not seen, so that two that look the same are the same one. */
    fun normalized(): Look = copy(
        // The custom palettes already say whether they are dark, and the metal and Huichol ones always are
        darkMode = if (theme == ThemeMode.CUSTOM || theme == ThemeMode.METAL_DARK || theme == ThemeMode.HUICHOL) DarkModePreference.DARK else darkMode,
        palette = if (theme == ThemeMode.CUSTOM) palette ?: CustomThemePalette.Presets.first() else null,
        visualizer = if (hasVisualizer) visualizer else VisualizerStyle.MATRIX,
        visualizerOpacity = if (hasVisualizer) visualizerOpacity.coerceIn(VisualizerSettings.OPACITIES) else 1f,
        visualizerSize = if (hasVisualizer) visualizerSize.coerceIn(VisualizerSettings.SIZES) else 1f,
        backgroundVisibility = if (background.showsPicture) backgroundVisibility.coerceIn(BackgroundSettings.VISIBILITIES) else 0.24f,
        lyricsIcons = lyricsIcons.normalized(),
        titleFont = if (theme == ThemeMode.HUICHOL) titleFont else TitleFont.METAL
    )
}

/** A look that the user made. */
@Serializable
data class OwnBuild(val id: String, val name: String, val look: Look) {
    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
        private val list = ListSerializer(serializer())

        fun encode(builds: List<OwnBuild>): String = json.encodeToString(list, builds)

        /** None if it can't be read. */
        fun decode(text: String?): List<OwnBuild> =
            text?.let { runCatching { json.decodeFromString(list, it) }.getOrNull() }.orEmpty()

        /** Those of [here] and the [saved] ones. One that is in both becomes the saved one. */
        fun merge(here: List<OwnBuild>, saved: List<OwnBuild>): List<OwnBuild> {
            val byId = saved.associateBy { it.id }
            val ids = here.mapTo(HashSet()) { it.id }
            return here.map { byId[it.id] ?: it } + saved.filter { it.id !in ids }
        }
    }
}

/** The looks that come with the app. */
enum class PresetBuild(val look: Look) {
    XPIDER(Look()),
    BLACK_FROST(
        Look(
            theme = ThemeMode.CUSTOM, palette = palette("Frostbitten Black"), frame = FrameStyle.BARBED_WIRE, effect = CoverEffect.FROST,
            motion = CoverMotion.SNOW, visualizer = VisualizerStyle.FANGS, background = BackgroundEffect.MONOCHROME,
            progress = ProgressEffect.ZIGZAG, lyricsFont = LyricsFont.CONDENSED, lyricsIcons = LyricsIcons(voice = LyricsIcon.SKULL)
        )
    ),
    DOOM_RITUAL(
        Look(
            theme = ThemeMode.CUSTOM, palette = palette("Doom Violet"), frame = FrameStyle.RINGS, effect = CoverEffect.VIGNETTE,
            motion = CoverMotion.EMBERS, visualizer = VisualizerStyle.WAVE, background = BackgroundEffect.BLUR,
            progress = ProgressEffect.PULSE, lyricsFont = LyricsFont.SERIF, lyricsIcons = LyricsIcons(LyricsIcon.SKULL, LyricsIcon.MOON, LyricsIcon.FIRE)
        )
    ),
    TOXIC_THRASH(
        Look(
            theme = ThemeMode.CUSTOM, palette = palette("Toxic Thrash"), frame = FrameStyle.SPIKES, motion = CoverMotion.GLITCH,
            visualizer = VisualizerStyle.BARS, background = BackgroundEffect.COLOR, progress = ProgressEffect.STRING,
            lyricsFont = LyricsFont.CONDENSED, lyricsIcons = LyricsIcons(LyricsIcon.MIC, LyricsIcon.EQUALIZER, LyricsIcon.BOLT)
        )
    ),
    BLOOD_STORM(
        Look(
            theme = ThemeMode.CUSTOM, palette = palette("Crimson Abyss"), frame = FrameStyle.DIAMONDS, effect = CoverEffect.BLOOD,
            motion = CoverMotion.LIGHTNING, visualizer = VisualizerStyle.BLOB, background = BackgroundEffect.FADE,
            progress = ProgressEffect.COMET, lyricsFont = LyricsFont.TYPEWRITER, lyricsIcons = LyricsIcons(voice = LyricsIcon.SKULL, solo = LyricsIcon.BOLT)
        )
    ),
    DEMO_TAPE(
        Look(
            theme = ThemeMode.METAL_DARK, frame = FrameStyle.CORNERS, effect = CoverEffect.SEPIA, motion = CoverMotion.FILM,
            visualizer = VisualizerStyle.LEDS, background = BackgroundEffect.COLOR, progress = ProgressEffect.TAPE,
            lyricsFont = LyricsFont.TYPEWRITER, lyricsIcons = LyricsIcons(voice = LyricsIcon.MIC, music = LyricsIcon.VINYL)
        )
    ),
    NEON_NIGHT(
        Look(
            theme = ThemeMode.AMOLED_DYNAMIC, frame = FrameStyle.NEON, motion = CoverMotion.BEAT, visualizer = VisualizerStyle.MIRROR,
            background = BackgroundEffect.BLUR, progress = ProgressEffect.CAPSULE, lyricsFont = LyricsFont.MONO, lyricsIcons = LyricsIcons(LyricsIcon.MIC, LyricsIcon.EQUALIZER, LyricsIcon.STAR)
        )
    ),
    PARCHMENT(
        Look(
            theme = ThemeMode.CUSTOM, palette = palette("Parchment Light"), frame = FrameStyle.PLAIN, hasVisualizer = false,
            background = BackgroundEffect.NONE, progress = ProgressEffect.LINE, lyricsFont = LyricsFont.SERIF
        )
    ),
    WIXARIKA(
        Look(
            theme = ThemeMode.HUICHOL, frame = FrameStyle.BEADS, visualizer = VisualizerStyle.TSIKURI, background = BackgroundEffect.NONE,
            progress = ProgressEffect.BEADS, lyricsFont = LyricsFont.CONDENSED, lyricsIcons = LyricsIcons(LyricsIcon.MIC, LyricsIcon.EQUALIZER, LyricsIcon.FIRE)
        )
    )
}

private fun palette(name: String) = CustomThemePalette.Presets.first { it.name == name }
