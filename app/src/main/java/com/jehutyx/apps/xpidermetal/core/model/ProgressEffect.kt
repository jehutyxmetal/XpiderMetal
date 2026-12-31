package com.jehutyx.apps.xpidermetal.core.model

/** How the progress of the current song is drawn. */
enum class ProgressEffect {
    LINE,
    SEGMENTS,
    WAVE,
    BARS,
    DOTS,
    CAPSULE,
    TICKS,
    PULSE,
    ZIGZAG,

    /** A trail that fades behind the head. */
    COMET,

    /** One of a guitar, which vibrates up to where the song goes. */
    STRING,
    DIAMONDS,

    /** The two reels of a cassette: one gives its tape to the other. */
    TAPE,

    /** A dot matrix with a red playhead, in the style of Nothing OS. */
    NOTHING,

    /** A string of beads of the Huichol art, with their own colors. */
    BEADS
}
