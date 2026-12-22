package com.xpidermetal.app.core.model

enum class EqPreset(
    val displayName: String,
    /** Normalized 5-band millibel offsets (-1500..1500 typical) for ~60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz */
    val bandLevelsMb: List<Int>
) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    METAL("Heavy Metal", listOf(450, 150, -150, 350, 500)),
    THRASH_DEATH("Thrash / Death", listOf(550, 250, -250, 450, 600)),
    BLACK_METAL("Black Metal", listOf(200, 100, 150, 300, 250)),
    ROCK("Rock / Hard Rock", listOf(400, 200, -100, 250, 400)),
    BASS_BOOST("Bass Boost", listOf(700, 450, 0, 0, 100)),
    VOCAL_CLARITY("Vocals / Lyrics", listOf(-100, 100, 450, 350, 150)),
    CUSTOM("Custom", listOf(0, 0, 0, 0, 0))
}

enum class ReplayGainMode(val displayName: String) {
    OFF("Off"),
    TRACK("Track"),
    ALBUM("Album")
}

data class AudioSettings(
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.METAL,
    val customBandLevelsMb: List<Int> = EqPreset.METAL.bandLevelsMb,
    val bassBoostStrength: Int = 0, // 0..1000
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val replayGainPreampDb: Float = 0f, // -12f..+12f
    val replayGainFallbackDb: Float = 0f,
    val gaplessEnabled: Boolean = true
)
