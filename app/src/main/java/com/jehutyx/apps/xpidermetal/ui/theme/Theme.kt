package com.jehutyx.apps.xpidermetal.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.DarkModePreference
import com.jehutyx.apps.xpidermetal.core.model.ThemeConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode

private val NothingRed = Color(0xFFD71921)

/** OLED black with white data: an instrument panel in a dark room. */
internal val NothingDarkScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF999999),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF333333),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFE8E8E8),
    onTertiary = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFE8E8E8),
    surface = Color.Black,
    onSurface = Color(0xFFE8E8E8),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF999999),
    surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF1A1A1A),
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF111111),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF111111),
    surfaceContainerHighest = Color(0xFF111111),
    outline = Color(0xFF333333),
    outlineVariant = Color(0xFF222222),
    error = NothingRed,
    onError = Color.White
)

/** Off-white paper with black ink: a printed manual. */
private val NothingLightScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E8E8),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFF666666),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCCCCC),
    onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF1A1A1A),
    onTertiary = Color.White,
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFF5F5F5),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFE8E8E8),
    onSurfaceVariant = Color(0xFF666666),
    surfaceTint = Color.Transparent,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFF0F0F0),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFCCCCCC),
    outlineVariant = Color(0xFFE8E8E8),
    error = NothingRed,
    onError = Color.White
)

/** The usual one can hardly be seen over pure black or white. */
@OptIn(ExperimentalMaterial3Api::class)
private val XpiderRipple = RippleConfiguration(
    rippleAlpha = RippleAlpha(draggedAlpha = 0.24f, focusedAlpha = 0.20f, hoveredAlpha = 0.12f, pressedAlpha = 0.36f)
)

private val XpiderShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(50),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

internal val MetalFixedDarkScheme = darkColorScheme(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XpiderMetalTheme(
    themeConfig: ThemeConfig,
    dynamicArtColors: DynamicArtColors? = null,
    /** Not for a sample of a theme inside of another one. */
    ownsSystemBars: Boolean = true,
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
        ThemeMode.NOTHING -> if (useDark) NothingDarkScheme else NothingLightScheme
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
        ThemeMode.HUICHOL -> HuicholScheme
        ThemeMode.CUSTOM -> buildCustomColorScheme(themeConfig.customPalette)
    }

    val isHuichol = themeConfig.mode == ThemeMode.HUICHOL
    val tokens = when (themeConfig.mode) {
        ThemeMode.NOTHING -> XpiderTokens(
            badgeMissingColor = colorScheme.onSurfaceVariant,
            badgeLosslessColor = colorScheme.onSurfaceVariant,
            screen = colorScheme.background
        )
        ThemeMode.HUICHOL -> huicholTokens(themeConfig.titleFont)
        else -> XpiderTokens(signal = colorScheme.primary, screen = colorScheme.background)
    }
    val typography = if (isHuichol) remember(themeConfig.titleFont) { huicholTypography(themeConfig.titleFont) } else XpiderTypography

    // The app picks its own mode, so the system bar icons can't follow the system's
    val view = LocalView.current
    val lightBars = colorScheme.background.luminance() > 0.5f
    if (ownsSystemBars) SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }

    MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = XpiderShapes) {
        CompositionLocalProvider(
            LocalXpiderTokens provides tokens,
            LocalRippleConfiguration provides XpiderRipple,
            content = content
        )
    }
}
