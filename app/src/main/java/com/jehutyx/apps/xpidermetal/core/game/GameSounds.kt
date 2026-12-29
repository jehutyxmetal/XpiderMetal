package com.jehutyx.apps.xpidermetal.core.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** The sounds of the game itself, made here so that no recording is needed. */
enum class GameSound {
    /** Each number before the song. */
    COUNT,

    /** The song begins. */
    GO,

    /** The song was left before its end. */
    BOO,

    /** The song was played to its end. */
    CHEER;

    /** One channel of [RATE] samples a second. */
    fun samples(): ShortArray = toSamples(
        when (this) {
            COUNT -> beep(880f, 0.16f)
            GO -> beep(1_320f, 0.34f)
            BOO -> boo()
            CHEER -> cheer()
        },
        peak = if (this == COUNT || this == GO) 0.5f else 0.8f
    )

    companion object {
        const val RATE = 22_050
        private const val TURN = 2f * PI.toFloat()

        private fun toSamples(sound: FloatArray, peak: Float): ShortArray {
            val loudest = sound.maxOf { abs(it) }.coerceAtLeast(1e-6f)
            return ShortArray(sound.size) { (sound[it] / loudest * peak * Short.MAX_VALUE).roundToInt().toShort() }
        }

        private fun beep(pitch: Float, seconds: Float) = FloatArray((seconds * RATE).toInt()) {
            val time = it / RATE.toFloat()
            // Rises at once but not from one sample to the next, which would be a click
            (time / 0.004f).coerceAtMost(1f) * exp(-time * 5f / seconds) * (sin(TURN * pitch * time) + 0.3f * sin(TURN * pitch * 2 * time))
        }

        /** Many low voices with the mouth closed as in an "oo", each one with its own pitch, that go down. */
        private fun boo(): FloatArray {
            val chance = Random(7)
            val seconds = 1.9f
            val sound = FloatArray((seconds * RATE).toInt())
            repeat(14) {
                val pitch = 105f + chance.nextFloat() * 95f
                val begins = chance.nextFloat() * 0.18f
                val shake = 4f + chance.nextFloat() * 2f
                val loudness = 0.6f + chance.nextFloat() * 0.4f
                var phase = chance.nextFloat()
                for (index in (begins * RATE).toInt() until sound.size) {
                    val time = index / RATE.toFloat() - begins
                    val now = pitch * (1f - 0.16f * time / seconds) * (1f + 0.012f * sin(TURN * shake * time))
                    phase += now / RATE
                    var voice = 0f
                    for (harmonic in 1..6) {
                        val off = (now * harmonic - 320f) / 170f
                        voice += (exp(-off * off) + 0.06f) * sin(TURN * phase * harmonic)
                    }
                    sound[index] += voice * loudness * swell(time, 0.07f, seconds - begins, 0.5f)
                }
            }
            return sound
        }

        /** A crowd that goes wild over a few rising notes. */
        private fun cheer(): FloatArray {
            val chance = Random(11)
            val seconds = 3f
            val sound = FloatArray((seconds * RATE).toInt())
            var low = 0f
            var lower = 0f
            for (index in sound.indices) {
                val time = index / RATE.toFloat()
                low += 0.35f * (chance.nextFloat() * 2f - 1f - low)
                lower += 0.08f * (low - lower)
                val waves = 0.75f + 0.25f * sin(TURN * 3.1f * time) * sin(TURN * 0.7f * time)
                sound[index] = (low - lower) * 0.9f * waves * swell(time, 0.35f, seconds, 1.4f)
            }
            listOf(392f, 523.25f, 659.25f, 784f).forEachIndexed { step, pitch ->
                val begins = step * 0.13f
                val lasts = if (step == 3) 1.3f else 0.3f
                for (index in 0 until (lasts * RATE).toInt()) {
                    val time = index / RATE.toFloat()
                    var note = 0f
                    for (harmonic in 1..5) note += sin(TURN * pitch * harmonic * time) / harmonic
                    sound[(begins * RATE).toInt() + index] += note * 0.32f * swell(time, 0.01f, lasts, lasts * 0.7f)
                }
            }
            return sound
        }

        private fun swell(time: Float, rise: Float, lasts: Float, fall: Float): Float =
            (time / rise).coerceIn(0f, 1f) * ((lasts - time) / fall).coerceIn(0f, 1f)
    }
}
