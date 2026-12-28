package com.jehutyx.apps.xpidermetal.core.model

import kotlinx.serialization.Serializable

/** Its names are saved, so they can't change. */
enum class LyricsIcon { NONE, SINGER, MIC, VOICE, SKULL, NOTE, EQUALIZER, HEADPHONES, VINYL, SPEAKER, PIANO, GUITAR, BOLT, FIRE, STAR, MOON }

/** What is shown next to the lyrics while it is sung, and in place of them when it is not. */
@Serializable
data class LyricsIcons(
    val voice: LyricsIcon = LyricsIcon.SINGER,
    val music: LyricsIcon = LyricsIcon.NOTE,
    val solo: LyricsIcon = LyricsIcon.GUITAR
) {
    /** The music and the solos have no text, so without an icon nothing would be seen. */
    fun normalized() = copy(
        music = if (music == LyricsIcon.NONE) LyricsIcon.NOTE else music,
        solo = if (solo == LyricsIcon.NONE) LyricsIcon.GUITAR else solo
    )
}
