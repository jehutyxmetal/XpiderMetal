package com.jehutyx.apps.xpidermetal.core.model

import androidx.annotation.StringRes
import com.jehutyx.apps.xpidermetal.R

enum class EqPreset(
    val displayName: String,
    /** Normalized 5-band millibel offsets (-1500..1500 typical) for ~60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz */
    val bandLevelsMb: List<Int>,
    /** Only set where the name has to be translated. */
    @StringRes val nameRes: Int? = null
) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0), R.string.eq_preset_flat),
    METAL("Heavy Metal", listOf(450, 150, -150, 350, 500)),
    /** NWOBHM and 80s records: thin bass, guitars and vocals up front. */
    CLASSIC_METAL("Classic / NWOBHM", listOf(300, 200, 100, 300, 350)),
    THRASH_DEATH("Thrash / Death", listOf(550, 250, -250, 450, 600)),
    /** Less mud around the low tuned guitars, more kick drum attack. */
    DEATH_METAL("Death Metal", listOf(500, -100, -200, 450, 300)),
    BLACK_METAL("Black Metal", listOf(200, 100, 150, 300, 250)),
    DOOM_SLUDGE("Doom / Stoner", listOf(600, 400, 0, 100, 0)),
    POWER_SYMPHONIC("Power / Symphonic", listOf(300, 0, 150, 350, 450)),
    PROGRESSIVE("Progressive", listOf(300, 0, 0, 200, 300)),
    METALCORE_DJENT("Metalcore / Djent", listOf(500, -200, -100, 500, 350)),
    POP_LATIN("Pop / Latin", listOf(150, 50, 150, 250, 250)),
    ELECTRONIC("Electronic / Dance", listOf(550, 300, -50, 150, 300), R.string.eq_preset_electronic),
    ACOUSTIC("Acoustic / Classical", listOf(100, 50, 0, 100, 200), R.string.eq_preset_acoustic),
    ROCK("Rock / Hard Rock", listOf(400, 200, -100, 250, 400)),
    BASS_BOOST("Bass Boost", listOf(700, 450, 0, 0, 100)),
    VOCAL_CLARITY("Vocals / Lyrics", listOf(-100, 100, 450, 350, 150), R.string.eq_preset_vocals),
    CUSTOM("Custom", listOf(0, 0, 0, 0, 0), R.string.eq_preset_custom)
}

enum class ReplayGainMode(@StringRes val nameRes: Int) {
    OFF(R.string.replay_gain_off),
    TRACK(R.string.replay_gain_track),
    ALBUM(R.string.replay_gain_album)
}

data class AudioSettings(
    /** Each song has its own equalization, whether or not the one by hand is on. */
    val isAuto: Boolean = false,
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.METAL,
    val customBandLevelsMb: List<Int> = EqPreset.METAL.bandLevelsMb,
    val bassBoostStrength: Int = 0, // 0..1000
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val replayGainPreampDb: Float = 0f, // -12f..+12f
    val replayGainFallbackDb: Float = 0f,
    val gaplessEnabled: Boolean = true
)
