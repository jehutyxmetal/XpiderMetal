package com.jehutyx.apps.xpidermetal.core.model

import com.jehutyx.apps.xpidermetal.core.util.CoverEffect

/** What moves in the cover while the song plays. */
enum class CoverMotion { NONE, BREATH, DRIFT, BEAT, GLITCH, SCAN, FILM, EMBERS, SNOW, RAIN, LIGHTNING }

/** How the cover is shown in Now Playing. Both can be used together. */
data class CoverLook(
    /** Null for the cover as it is. */
    val effect: CoverEffect? = null,
    val motion: CoverMotion = CoverMotion.NONE
)
