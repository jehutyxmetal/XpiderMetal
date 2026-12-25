package com.jehutyx.apps.xpidermetal.core.model

/** How the sound is drawn over the cover. */
enum class VisualizerStyle {
    /** A dot matrix, like the ones of Nothing OS. */
    MATRIX,
    BARS,
    MIRROR,
    WAVE,
    RADIAL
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
    RINGS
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
