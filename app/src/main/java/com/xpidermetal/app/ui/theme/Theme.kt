package com.xpidermetal.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.xpidermetal.app.core.model.CustomThemePalette
import com.xpidermetal.app.core.model.DarkModePreference
import com.xpidermetal.app.core.model.ThemeConfig
import com.xpidermetal.app.core.model.ThemeMode

private val MetalFixedDarkScheme = darkColorScheme(
    primary = Color(0xFFDC2626),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF450A0A),
    onPrimaryContainer = Color(0xFFFECACA),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0D0D11),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A1A22),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2E2E3A)
)

private val CleanLightScheme = lightColorScheme(
    primary = Color(0xFFB91C1C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFEE2E2),
    onPrimaryContainer = Color(0xFF7F1D1D),
    secondary = Color(0xFF475569),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569)
)

fun buildCustomColorScheme(palette: CustomThemePalette): ColorScheme {
    val primary = Color(palette.primaryArgb)
    val secondary = Color(palette.secondaryArgb)
    val background = Color(palette.backgroundArgb)
    val surface = Color(palette.surfaceArgb)
    val onPrimary = if (primary.luminance() > 0.5f) Color(0xFF09090B) else Color(0xFFFFFFFF)

    return if (palette.isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.24f),
            onPrimaryContainer = Color(0xFFF8FAFC),
            secondary = secondary,
            background = background,
            onBackground = Color(0xFFF1F5F9),
            surface = surface,
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = surface.copy(alpha = 0.85f),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF334155)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = secondary,
            background = background,
            onBackground = Color(0xFF0F172A),
            surface = surface,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE2E8F0),
            onSurfaceVariant = Color(0xFF475569)
        )
    }
}

@Composable
fun XpiderMetalTheme(
    themeConfig: ThemeConfig,
    dynamicArtColors: DynamicArtColors? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeConfig.darkMode) {
        DarkModePreference.DARK -> true
        DarkModePreference.LIGHT -> false
        DarkModePreference.SYSTEM -> systemDark
    }

    val colorScheme: ColorScheme = when (themeConfig.mode) {
        ThemeMode.AMOLED_DYNAMIC -> {
            if (!useDark) {
                val base = CleanLightScheme
                if (dynamicArtColors != null) {
                    base.copy(
                        primary = dynamicArtColors.primary,
                        secondary = dynamicArtColors.secondary
                    )
                } else {
                    base
                }
            } else {
                val accent = dynamicArtColors?.primary ?: MetalFixedDarkScheme.primary
                val accentSec = dynamicArtColors?.secondary ?: MetalFixedDarkScheme.secondary
                val onAcc = if (accent.luminance() > 0.5f) Color.Black else Color.White
                MetalFixedDarkScheme.copy(
                    primary = accent,
                    onPrimary = onAcc,
                    primaryContainer = accent.copy(alpha = 0.22f),
                    secondary = accentSec,
                    background = Color(0xFF000000),
                    surface = Color(0xFF0B0B0F)
                )
            }
        }
        ThemeMode.MATERIAL_YOU -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (useDark) MetalFixedDarkScheme else CleanLightScheme
            }
        }
        ThemeMode.METAL_DARK -> MetalFixedDarkScheme
        ThemeMode.CUSTOM -> buildCustomColorScheme(themeConfig.customPalette)
    }

    CompositionLocalProvider(LocalXpiderTokens provides XpiderTokens()) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = XpiderTypography,
            content = content
        )
    }
}
