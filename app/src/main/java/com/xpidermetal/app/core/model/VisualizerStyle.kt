package com.xpidermetal.app.core.model

/** How the sound is drawn over the cover. */
enum class VisualizerStyle {
    /** A dot matrix, like the ones of Nothing OS. */
    MATRIX,
    BARS,
    MIRROR,
    WAVE,
    RADIAL
}

data class VisualizerSettings(
    val isEnabled: Boolean = true,
    val style: VisualizerStyle = VisualizerStyle.MATRIX,
    /** Whether the frame of the cover changes with the music. */
    val isFrameAlive: Boolean = true
)
