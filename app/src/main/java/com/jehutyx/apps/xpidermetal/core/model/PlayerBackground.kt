package com.jehutyx.apps.xpidermetal.core.model

/** What is done with the cover behind Now Playing. */
enum class BackgroundEffect {
    PICTURE,
    BLUR,
    MONOCHROME,
    DOTS,

    /** The cover at the top, fading downwards. */
    FADE,

    /** The dark color of the cover, without the picture. */
    COLOR,
    NONE;

    val showsPicture: Boolean get() = this != COLOR && this != NONE
}

data class BackgroundSettings(
    val effect: BackgroundEffect = BackgroundEffect.PICTURE,
    /** How much of the picture is seen. The rest is the color of the theme, which keeps the text readable. */
    val visibility: Float = 0.24f
) {
    companion object {
        val VISIBILITIES = 0.1f..0.6f
    }
}
