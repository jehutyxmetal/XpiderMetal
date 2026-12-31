package com.jehutyx.apps.xpidermetal.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Semantic design tokens for XpiderMetal.
 * Values follow the Nothing design system: 8dp rhythm, flat surfaces, status colors only on data.
 */
@Immutable
data class XpiderTokens(
    val spaceXs: Dp = 4.dp,
    val spaceSm: Dp = 8.dp,
    val spaceMd: Dp = 16.dp,
    val spaceLg: Dp = 24.dp,
    val radiusCard: Dp = 16.dp,
    val radiusBadge: Dp = 4.dp,
    val radiusAlbumArt: Dp = 8.dp,
    val badgeSyncedColor: Color = Color(0xFF4A9E5C),
    val badgePlainColor: Color = Color(0xFFD4A843),
    val badgeMissingColor: Color = Color(0xFF999999),
    val badgeLosslessColor: Color = Color(0xFF999999),
    /** The one signal per screen: what is playing now. */
    val signal: Color = Color(0xFFD71921),
    /** Room for the floating player at the end of a list. */
    val floatingPlayerSpace: Dp = 112.dp,
    /** Of the screens, their bars and their rows. Transparent when the theme has a picture behind all of them. */
    val screen: Color = Color.Black,
    /** Whether the controls are those of the Huichol theme. */
    val isHuichol: Boolean = false,
    /** For the names of the songs that are written as titles. Null for the same one as the titles. */
    val songFont: FontFamily? = null
)

val LocalXpiderTokens = staticCompositionLocalOf { XpiderTokens() }

/** A style of the titles, for the name of a song. */
@Composable
fun TextStyle.forSong(): TextStyle = LocalXpiderTokens.current.songFont?.let { copy(fontFamily = it) } ?: this
