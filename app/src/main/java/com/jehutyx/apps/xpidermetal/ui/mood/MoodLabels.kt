package com.jehutyx.apps.xpidermetal.ui.mood

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Castle
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.SentimentNeutral
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.Mood

/** Without a mood, a neutral one. */
@get:StringRes
internal val Mood?.label: Int
    get() = when (this) {
        null -> R.string.mood_neutral
        Mood.RAGE -> R.string.mood_rage
        Mood.EPIC -> R.string.mood_epic
        Mood.ENERGY -> R.string.mood_energy
        Mood.DARK -> R.string.mood_dark
        Mood.MELANCHOLY -> R.string.mood_melancholy
        Mood.CALM -> R.string.mood_calm
        Mood.PARTY -> R.string.mood_party
    }

internal val Mood?.icon: ImageVector
    get() = when (this) {
        null -> Icons.Outlined.SentimentNeutral
        Mood.RAGE -> Icons.Outlined.LocalFireDepartment
        Mood.EPIC -> Icons.Outlined.Castle
        Mood.ENERGY -> Icons.Outlined.Bolt
        Mood.DARK -> Icons.Outlined.DarkMode
        Mood.MELANCHOLY -> Icons.Outlined.WaterDrop
        Mood.CALM -> Icons.Outlined.Spa
        Mood.PARTY -> Icons.Outlined.Celebration
    }
