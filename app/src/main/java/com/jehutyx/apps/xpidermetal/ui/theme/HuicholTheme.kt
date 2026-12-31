package com.jehutyx.apps.xpidermetal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.TitleFont

/** The beads of the Huichol art, bright over the black wax that holds them. */
object Beads {
    val Obsidian = Color(0xFF07040A)
    val Panel = Color(0xFF0D0614)
    val Turquoise = Color(0xFF00F0FF)
    val Peyote = Color(0xFFFF007F)
    val Sun = Color(0xFFFFD700)
    val Marigold = Color(0xFFFF6600)
    val Crimson = Color(0xFFE60026)
    val Cobalt = Color(0xFF0044FF)
    val Green = Color(0xFF00E676)

    /** [Crimson] is too dark to be read as small text on black. */
    val CrimsonText = Color(0xFFFF5C74)

    /** One after another, as they are sewn around something. */
    val Row = listOf(Turquoise, Peyote, Sun, Marigold, Cobalt, Crimson)

    /** The yarn of the titles. All of its colors can be read on black. */
    val Yarn = Brush.verticalGradient(0f to Sun, 0.4f to Marigold, 0.75f to Peyote, 1f to Turquoise)
}

internal val HuicholScheme = darkColorScheme(
    primary = Beads.Turquoise,
    onPrimary = Beads.Obsidian,
    primaryContainer = Color(0xFF06323A),
    onPrimaryContainer = Color.White,
    secondary = Beads.Sun,
    onSecondary = Beads.Obsidian,
    secondaryContainer = Color(0xFF3A2F06),
    onSecondaryContainer = Color.White,
    tertiary = Beads.Peyote,
    onTertiary = Beads.Obsidian,
    tertiaryContainer = Color(0xFF4A0628),
    onTertiaryContainer = Color.White,
    background = Beads.Obsidian,
    onBackground = Color.White,
    surface = Color(0xFF0B0612),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1129),
    onSurfaceVariant = Color(0xFFD1D5DB),
    surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF241734),
    surfaceDim = Beads.Obsidian,
    surfaceContainerLowest = Beads.Obsidian,
    surfaceContainerLow = Beads.Panel,
    surfaceContainer = Beads.Panel,
    surfaceContainerHigh = Color(0xFF140A1F),
    surfaceContainerHighest = Color(0xFF1C1129),
    outline = Color(0xFF7A6A8E),
    outlineVariant = Color(0xFF34254A),
    error = Beads.CrimsonText,
    onError = Beads.Obsidian,
    errorContainer = Beads.Crimson,
    onErrorContainer = Color.White
)

private val MetalMania = FontFamily(Font(R.font.metal_mania))
private val CinzelDecorative = FontFamily(Font(R.font.cinzel_decorative_bold, FontWeight.Bold))
private val Rajdhani = FontFamily(Font(R.font.rajdhani_semibold, FontWeight.SemiBold), Font(R.font.rajdhani_bold, FontWeight.Bold))

internal fun huicholTokens(font: TitleFont) = XpiderTokens(
    badgeSyncedColor = Beads.Green,
    badgePlainColor = Beads.Sun,
    badgeMissingColor = Color(0xFFD1D5DB),
    badgeLosslessColor = Beads.Turquoise,
    signal = Beads.Peyote,
    screen = Color.Transparent,
    isHuichol = true,
    songFont = if (font == TitleFont.METAL_SONGS) null else Rajdhani
)

internal fun huicholTypography(font: TitleFont): Typography {
    val isCinzel = font == TitleFont.CINZEL
    // Cinzel is much wider, so it is made smaller to take the same room
    fun title(size: Int, line: Int) = TextStyle(
        fontFamily = if (isCinzel) CinzelDecorative else MetalMania,
        fontWeight = if (isCinzel) FontWeight.Bold else FontWeight.Normal,
        fontSize = (if (isCinzel) size * 0.8f else size.toFloat()).sp,
        lineHeight = line.sp,
        letterSpacing = (if (isCinzel) 0f else 0.04f).em
    )

    // It is smaller than others of the same size
    fun text(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold, tracking: Float = 0.01f) =
        TextStyle(fontFamily = Rajdhani, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em)

    return Typography(
        displaySmall = title(42, 46),
        headlineMedium = title(28, 32),
        headlineSmall = title(26, 30),
        titleLarge = title(22, 26),
        titleMedium = text(18, 22, FontWeight.Bold),
        titleSmall = text(16, 20, FontWeight.Bold),
        bodyLarge = text(18, 24),
        bodyMedium = text(16, 20),
        bodySmall = text(14, 18),
        labelLarge = text(15, 18, FontWeight.Bold, 0.06f),
        labelMedium = text(13, 16, FontWeight.Bold, 0.1f),
        labelSmall = text(13, 16, FontWeight.Bold, 0.08f)
    )
}
