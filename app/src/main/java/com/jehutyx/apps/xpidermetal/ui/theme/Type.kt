@file:OptIn(ExperimentalTextApi::class)

package com.jehutyx.apps.xpidermetal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jehutyx.apps.xpidermetal.R

private fun variable(resId: Int, weight: FontWeight) = Font(
    resId = resId,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

/** Dot matrix, only for one hero number per screen (36sp or larger). */
val Doto = FontFamily(variable(R.font.doto, FontWeight.Bold))

val SpaceGrotesk = FontFamily(
    variable(R.font.space_grotesk, FontWeight.Normal),
    variable(R.font.space_grotesk, FontWeight.Medium)
)

/** Labels, usually in capitals, and data. */
val SpaceMono = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold)
)

private fun grotesk(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) =
    TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.em
    )

private fun mono(size: Int, lineHeight: Int, tracking: Float) = TextStyle(
    fontFamily = SpaceMono,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.em
)

val XpiderTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.02).em
    ),
    headlineMedium = grotesk(24, 29, FontWeight.Medium, -0.01f),
    headlineSmall = grotesk(24, 29, FontWeight.Medium, -0.01f),
    titleLarge = grotesk(18, 24, FontWeight.Medium),
    titleMedium = grotesk(16, 22, FontWeight.Medium),
    titleSmall = grotesk(14, 20, FontWeight.Medium),
    bodyLarge = grotesk(16, 24),
    bodyMedium = grotesk(14, 20, tracking = 0.01f),
    bodySmall = grotesk(12, 17, tracking = 0.02f),
    labelLarge = mono(13, 18, 0.04f),
    labelMedium = mono(11, 14, 0.08f),
    labelSmall = mono(11, 14, 0.06f)
)
