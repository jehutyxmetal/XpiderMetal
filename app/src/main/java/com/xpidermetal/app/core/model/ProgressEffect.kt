package com.xpidermetal.app.core.model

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

    /** A dot matrix with a red playhead, in the style of Nothing OS. */
    NOTHING
}
