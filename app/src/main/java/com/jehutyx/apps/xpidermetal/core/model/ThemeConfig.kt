package com.jehutyx.apps.xpidermetal.core.model

import kotlinx.serialization.Serializable

enum class ThemeMode {
    NOTHING,
    AMOLED_DYNAMIC,
    MATERIAL_YOU,
    METAL_DARK,

    /** The art of the Wixárika people, with its own controls and background. Always dark. */
    HUICHOL,
    CUSTOM
}

/** Where the ornate typefaces of the Huichol theme are used. The rest is always in a plain one. */
enum class TitleFont {
    METAL,

    /** Also in the names of the songs. */
    METAL_SONGS,
    CINZEL
}

enum class DarkModePreference {
    DARK,
    LIGHT,
    SYSTEM
}

enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    SPANISH("es"),
    ENGLISH("en")
}

@Serializable
data class CustomThemePalette(
    val name: String = "Crimson Abyss",
    val primaryArgb: Long = 0xFFDC2626,
    val secondaryArgb: Long = 0xFF94A3B8,
    val backgroundArgb: Long = 0xFF000000,
    val surfaceArgb: Long = 0xFF121216,
    val isDark: Boolean = true
) {
    companion object {
        val Presets: List<CustomThemePalette> = listOf(
            CustomThemePalette(
                name = "Crimson Abyss",
                primaryArgb = 0xFFDC2626,
                secondaryArgb = 0xFF94A3B8,
                backgroundArgb = 0xFF000000,
                surfaceArgb = 0xFF121216,
                isDark = true
            ),
            CustomThemePalette(
                name = "Frostbitten Black",
                primaryArgb = 0xFF38BDF8,
                secondaryArgb = 0xFFCBD5E1,
                backgroundArgb = 0xFF04070D,
                surfaceArgb = 0xFF0F172A,
                isDark = true
            ),
            CustomThemePalette(
                name = "Toxic Thrash",
                primaryArgb = 0xFF84CC16,
                secondaryArgb = 0xFFFACC15,
                backgroundArgb = 0xFF050805,
                surfaceArgb = 0xFF111711,
                isDark = true
            ),
            CustomThemePalette(
                name = "Doom Violet",
                primaryArgb = 0xFFA855F7,
                secondaryArgb = 0xFFF472B6,
                backgroundArgb = 0xFF07040D,
                surfaceArgb = 0xFF140E1F,
                isDark = true
            ),
            CustomThemePalette(
                name = "Iron & Ash",
                primaryArgb = 0xFFE2E8F0,
                secondaryArgb = 0xFF64748B,
                backgroundArgb = 0xFF09090B,
                surfaceArgb = 0xFF18181B,
                isDark = true
            ),
            CustomThemePalette(
                name = "Parchment Light",
                primaryArgb = 0xFF991B1B,
                secondaryArgb = 0xFF475569,
                backgroundArgb = 0xFFF8FAFC,
                surfaceArgb = 0xFFFFFFFF,
                isDark = false
            )
        )
    }
}

data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.NOTHING,
    val darkMode: DarkModePreference = DarkModePreference.DARK,
    val customPalette: CustomThemePalette = CustomThemePalette.Presets.first(),
    val language: AppLanguage = AppLanguage.SYSTEM,
    /** Only seen with the Huichol theme. */
    val titleFont: TitleFont = TitleFont.METAL
)
