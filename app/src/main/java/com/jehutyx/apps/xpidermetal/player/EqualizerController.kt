package com.jehutyx.apps.xpidermetal.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.jehutyx.apps.xpidermetal.core.model.AudioSettings
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class EqualizerBandInfo(
    val index: Int,
    val centerFreqHz: Int
)

data class EqualizerHardwareInfo(
    val available: Boolean = false,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bands: List<EqualizerBandInfo> = listOf(
        EqualizerBandInfo(0, 60),
        EqualizerBandInfo(1, 230),
        EqualizerBandInfo(2, 910),
        EqualizerBandInfo(3, 3600),
        EqualizerBandInfo(4, 14000)
    )
)

@Singleton
class EqualizerController @Inject constructor() {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = 0
    private var latestSettings: AudioSettings = AudioSettings()
    private var autoLevels: List<Int>? = null

    private val _hardwareInfo = MutableStateFlow(EqualizerHardwareInfo())
    val hardwareInfo: StateFlow<EqualizerHardwareInfo> = _hardwareInfo.asStateFlow()

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            val count = eq.numberOfBands.toInt()
            val bands = (0 until count).map { idx ->
                EqualizerBandInfo(
                    index = idx,
                    centerFreqHz = eq.getCenterFreq(idx.toShort()) / 1000
                )
            }
            equalizer = eq
            _hardwareInfo.value = EqualizerHardwareInfo(
                available = true,
                minLevelMb = range[0].toInt(),
                maxLevelMb = range[1].toInt(),
                bands = bands
            )
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
        }

        applySettings(latestSettings)
    }

    /** Those of the song that plays, while the automatic mode is on. */
    @Synchronized
    fun setAutoLevels(levelsMb: List<Int>?) {
        if (levelsMb == autoLevels) return
        autoLevels = levelsMb
        applySettings(latestSettings)
    }

    @Synchronized
    fun applySettings(settings: AudioSettings) {
        latestSettings = settings

        val eq = equalizer
        if (eq != null) {
            runCatching {
                eq.enabled = settings.eqEnabled || settings.isAuto
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                val bandCount = eq.numberOfBands.toInt()
                val sourceLevels = if (settings.isAuto) {
                    autoLevels ?: EqPreset.FLAT.bandLevelsMb
                } else if (settings.eqPreset == EqPreset.CUSTOM) {
                    settings.customBandLevelsMb
                } else {
                    settings.eqPreset.bandLevelsMb
                }

                for (i in 0 until bandCount) {
                    val mappedIdx = if (bandCount <= 1 || sourceLevels.isEmpty()) {
                        0
                    } else {
                        ((i.toFloat() / (bandCount - 1)) * (sourceLevels.size - 1)).toInt()
                            .coerceIn(0, sourceLevels.lastIndex)
                    }
                    val target = sourceLevels.getOrElse(mappedIdx) { 0 }.coerceIn(minMb, maxMb)
                    eq.setBandLevel(i.toShort(), target.toShort())
                }
            }
        }

        val bb = bassBoost
        if (bb != null) {
            runCatching {
                // The automatic one already has its own bass
                val active = settings.eqEnabled && !settings.isAuto && settings.bassBoostStrength > 0
                bb.enabled = active
                if (active && bb.strengthSupported) {
                    bb.setStrength(settings.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    @Synchronized
    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }
}
