package com.jehutyx.apps.xpidermetal.core.model

/** How the sound is drawn over the cover. */
enum class VisualizerStyle {
    /** A dot matrix, like the ones of Nothing OS. */
    MATRIX,
    BARS,
    MIRROR,
    WAVE,
    RADIAL,

    /** Stacked lights, like those of a stereo. */
    LEDS,

    /** Teeth that close from above and from below. */
    FANGS,

    /** A closed shape that swells with the sound. */
    BLOB,
    SPIRAL,
    RINGS,

    /** An eye of God: yarn of many colors around a cross. */
    TSIKURI
}

/** What goes around the cover. */
enum class FrameStyle {
    /** It doesn't move. */
    PLAIN,
    GRADIENT,
    SPIKES,
    BARS,
    WAVE,
    DOTS,
    RINGS,
    BARBED_WIRE,
    CORNERS,
    DIAMONDS,
    NEON,

    /** Rows of beads of the Huichol art, always with their own colors. */
    BEADS
}

data class VisualizerSettings(
    val isEnabled: Boolean = true,
    val style: VisualizerStyle = VisualizerStyle.MATRIX,
    /** Of all of it, also of what darkens the cover. */
    val opacity: Float = 1f,
    /** 1 is the usual size. */
    val size: Float = 1f,
    val frame: FrameStyle = FrameStyle.SPIKES
) {
    companion object {
        val OPACITIES = 0.2f..1f
        val SIZES = 0.5f..1.5f
    }
}
