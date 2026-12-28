package com.jehutyx.apps.xpidermetal.ui.vis

import androidx.annotation.StringRes
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.PlayTrait
import com.jehutyx.apps.xpidermetal.core.util.VisTheme
import com.jehutyx.apps.xpidermetal.core.util.VisTrait

/** What somebody is called whose most important songs are of this mood. */
@get:StringRes
internal val Mood.visName: Int
    get() = when (this) {
        Mood.RAGE -> R.string.vis_rage
        Mood.EPIC -> R.string.vis_epic
        Mood.ENERGY -> R.string.vis_energy
        Mood.DARK -> R.string.vis_dark
        Mood.MELANCHOLY -> R.string.vis_melancholy
        Mood.CALM -> R.string.vis_calm
        Mood.PARTY -> R.string.vis_party
    }

@get:StringRes
internal val Mood.visDescription: Int
    get() = when (this) {
        Mood.RAGE -> R.string.vis_rage_desc
        Mood.EPIC -> R.string.vis_epic_desc
        Mood.ENERGY -> R.string.vis_energy_desc
        Mood.DARK -> R.string.vis_dark_desc
        Mood.MELANCHOLY -> R.string.vis_melancholy_desc
        Mood.CALM -> R.string.vis_calm_desc
        Mood.PARTY -> R.string.vis_party_desc
    }

@get:StringRes
internal val VisTrait.label: Int
    get() = when (this) {
        VisTrait.INTENSITY -> R.string.vis_trait_intensity
        VisTrait.INTROSPECTION -> R.string.vis_trait_introspection
        VisTrait.IMAGINATION -> R.string.vis_trait_imagination
        VisTrait.CURIOSITY -> R.string.vis_trait_curiosity
        VisTrait.LOYALTY -> R.string.vis_trait_loyalty
        VisTrait.NOSTALGIA -> R.string.vis_trait_nostalgia
    }

@get:StringRes
internal val PlayTrait.label: Int
    get() = when (this) {
        PlayTrait.PRECISION -> R.string.vis_play_precision
        PlayTrait.FOCUS -> R.string.vis_play_focus
        PlayTrait.DARING -> R.string.vis_play_daring
        PlayTrait.STRATEGY -> R.string.vis_play_strategy
        PlayTrait.AUTONOMY -> R.string.vis_play_autonomy
    }

/** What is said of whoever stands out for it. */
@get:StringRes
internal val PlayTrait.description: Int
    get() = when (this) {
        PlayTrait.PRECISION -> R.string.vis_play_precision_desc
        PlayTrait.FOCUS -> R.string.vis_play_focus_desc
        PlayTrait.DARING -> R.string.vis_play_daring_desc
        PlayTrait.STRATEGY -> R.string.vis_play_strategy_desc
        PlayTrait.AUTONOMY -> R.string.vis_play_autonomy_desc
    }

@get:StringRes
internal val VisTheme.label: Int
    get() = when (this) {
        VisTheme.LOVE -> R.string.vis_theme_love
        VisTheme.FAMILY -> R.string.vis_theme_family
        VisTheme.FRIENDSHIP -> R.string.vis_theme_friendship
        VisTheme.LOSS -> R.string.vis_theme_loss
        VisTheme.STRENGTH -> R.string.vis_theme_strength
        VisTheme.MEMORIES -> R.string.vis_theme_memories
        VisTheme.FREEDOM -> R.string.vis_theme_freedom
    }
