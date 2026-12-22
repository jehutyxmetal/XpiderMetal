package com.xpidermetal.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Semantic design tokens for XpiderMetal.
 * Isolated from feature ViewModels so a future UI Design Specification skill can restyle
 * the entire application cleanly by updating tokens and theme definitions here.
 */
@Immutable
data class XpiderTokens(
    val spaceXs: Dp = 4.dp,
    val spaceSm: Dp = 8.dp,
    val spaceMd: Dp = 16.dp,
    val spaceLg: Dp = 24.dp,
    val radiusCard: Dp = 14.dp,
    val radiusBadge: Dp = 6.dp,
    val radiusAlbumArt: Dp = 10.dp,
    val badgeSyncedColor: Color = Color(0xFF22C55E),
    val badgePlainColor: Color = Color(0xFFF59E0B),
    val badgeMissingColor: Color = Color(0xFF64748B),
    val badgeLosslessColor: Color = Color(0xFF38BDF8)
)

val LocalXpiderTokens = staticCompositionLocalOf { XpiderTokens() }
