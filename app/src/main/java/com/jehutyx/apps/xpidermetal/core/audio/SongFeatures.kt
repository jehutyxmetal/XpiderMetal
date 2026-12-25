package com.jehutyx.apps.xpidermetal.core.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** What a song sounds like, measured in the phone. The beats are in the time of the song. */
data class SongFeatures(
    val bpm: Float?,
    /** From 0, quiet, to 1, loud, dense and full of cymbals. */
    val energy: Float,
    /** From 0, only low sounds, to 1. */
    val brightness: Float,
    /** Without the silence around the song. */
    val audibleStartMs: Long,
    val audibleEndMs: Long,
    val intro: BeatGrid?,
    val outro: BeatGrid?
)

object SoundMeter {
    private const val SILENCE_DB = -50f
    private const val FRAME_MS = 20

    data class Character(val energy: Float, val brightness: Float)

    fun character(sound: MonoSound): Character {
        val samples = sound.samples
        if (samples.isEmpty()) return Character(0f, 0f)
        var squares = 0.0
        var changes = 0.0
        for (index in samples.indices) {
            squares += samples[index] * samples[index]
            if (index > 0) changes += abs(samples[index] - samples[index - 1])
        }
        val rms = sqrt(squares / samples.size).toFloat()
        val loudness = ((decibels(rms) + 32f) / 24f).coerceIn(0f, 1f)
        // How much it moves for how loud it is: the higher the sounds, the more
        val movement = (changes / samples.size).toFloat() / (rms + 1e-5f)
        val brightness = ((movement - 0.1f) / 0.7f).coerceIn(0f, 1f)
        val hop = sound.sampleRate / 100
        val onsets = if (hop > 0) TempoDetector.onsets(samples, sound.sampleRate, hop) else FloatArray(0)
        val density = if (onsets.isEmpty()) 0f else (onsets.average().toFloat() / 0.15f).coerceIn(0f, 1f)
        return Character(energy = 0.6f * loudness + 0.2f * density + 0.2f * brightness, brightness = brightness)
    }

    /** From the beginning of [sound] to the first moment that can be heard, or null if there is none. */
    fun firstAudibleMs(sound: MonoSound): Long? =
        frames(sound).firstOrNull { isAudible(sound, it) }?.let { it * FRAME_MS.toLong() }

    /** Until the end of the last moment that can be heard. */
    fun lastAudibleMs(sound: MonoSound): Long? =
        frames(sound).lastOrNull { isAudible(sound, it) }?.let { (it + 1) * FRAME_MS.toLong() }

    private fun frames(sound: MonoSound): IntRange = 0 until sound.samples.size / frameSize(sound)

    private fun frameSize(sound: MonoSound) = (sound.sampleRate * FRAME_MS / 1000).coerceAtLeast(1)

    private fun isAudible(sound: MonoSound, frame: Int): Boolean {
        val size = frameSize(sound)
        var squares = 0f
        for (index in frame * size until (frame + 1) * size) squares += sound.samples[index] * sound.samples[index]
        return decibels(sqrt(squares / size)) > SILENCE_DB
    }

    private fun decibels(amplitude: Float): Float = 20f * log10(amplitude + 1e-7f)
}
