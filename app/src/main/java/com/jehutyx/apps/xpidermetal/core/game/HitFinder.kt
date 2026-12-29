package com.jehutyx.apps.xpidermetal.core.game

import com.jehutyx.apps.xpidermetal.core.util.SpectrumAnalyzer
import kotlin.math.max
import kotlin.math.roundToInt

/** A moment of a song in which something begins to sound. */
data class SoundHit(
    val timeMs: Int,
    /** How much the sound grows, compared only with the other hits of the song. */
    val strength: Float,
    /** From 0, where only low sounds begin, to 1. */
    val height: Float,
    /** How long it goes on sounding, until another hit takes its place. */
    val sustainMs: Int
)

/** All that is found in a song. [lead] are the hits of a guitar that plays in the middle, for its solos. */
class FoundHits(val parts: Map<GameInstrument, List<SoundHit>>, val lead: List<SoundHit>, val solos: Map<GameInstrument, List<GameSolo>>)

/**
 * Finds the hits of a whole song, which comes in pieces. It listens to all the instruments together, so in a dense song
 * the drums count as much as the guitar. Each instrument is then guessed from what tells it apart: how low it sounds, whether
 * it lasts, and whether it is in the middle or at the sides, where the guitars of metal usually are.
 *
 * @param startMs the moment of the song of the first sample
 */
class HitFinder(private val sampleRate: Float, private val startMs: Float = 0f) {
    private val analyzer = SpectrumAnalyzer(BANDS)
    private val ring = FloatArray(SpectrumAnalyzer.WINDOW)
    private val sideRing = FloatArray(SpectrumAnalyzer.WINDOW)
    private val current = FloatArray(BANDS)
    private var written = 0L

    /** The levels of each frame, one byte for each band: a long song has many. */
    private var levels = ByteArray(BANDS * 8_192)

    /** The same of what is different at each side. Null until there is something. */
    private var sides: ByteArray? = null
    private var frames = 0

    private val hopMs = HOP * 1000f / sampleRate

    /**
     * Mono samples, from -1 to 1.
     *
     * @param side half of what the left has and the right doesn't. Null for a song that is the same at both
     */
    fun add(samples: FloatArray, count: Int, side: FloatArray? = null) {
        if (side != null && sides == null) sides = ByteArray(levels.size)
        for (index in 0 until count) {
            val place = (written++ and (ring.size - 1L)).toInt()
            ring[place] = samples[index]
            if (side != null) sideRing[place] = side[index]
            if (written % HOP == 0L) addFrame()
        }
    }

    private fun addFrame() {
        val from = frames * BANDS
        if (from + BANDS > levels.size) {
            levels = levels.copyOf(levels.size * 2)
            sides = sides?.copyOf(levels.size)
        }
        measure(ring, levels, from)
        sides?.let { measure(sideRing, it, from) }
        frames++
    }

    private fun measure(ring: FloatArray, into: ByteArray, from: Int) {
        analyzer.analyze(ring, (written and (ring.size - 1L)).toInt(), sampleRate, current)
        for (band in 0 until BANDS) into[from + band] = (current[band] * 255f).roundToInt().toByte()
    }

    /** All the hits, in order. */
    fun finish(): List<SoundHit> = Sound(levels, 0 until BANDS).hits()

    fun finishAll(): FoundHits {
        val lasting = lasting(levels)
        val sideLasting = sides?.let(::lasting)
        // What goes away at once
        val passing = combine(levels, lasting) { all, long -> all - long }
        val isWide = sideLasting != null && Sound(sideLasting, GUITAR).mean() > Sound(lasting, GUITAR).mean() * WIDE
        val middle = if (sideLasting == null) lasting else combine(lasting, sideLasting) { all, side -> all - side * 4 / 5 }

        val drums = Sound(passing, 0 until BANDS)
        val bass = Sound(lasting, BASS)
        val high = Sound(lasting, LEAD)
        return FoundHits(
            parts = mapOf(
                GameInstrument.ALL to finish(),
                GameInstrument.GUITAR to Sound(if (isWide) sideLasting!! else lasting, GUITAR).hits(),
                GameInstrument.BASS to bass.hits(),
                // Nobody holds a drum
                GameInstrument.DRUMS to drums.hits().map { it.copy(sustainMs = 0) },
                GameInstrument.VOICE to Sound(middle, VOICE).hits(),
                GameInstrument.OTHERS to Sound(lasting, OTHERS).hits()
            ),
            lead = Sound(middle, LEAD).hits(),
            solos = mapOf(
                GameInstrument.GUITAR to solos(if (isWide) Sound(middle, LEAD) else high, Sound(sideLasting ?: lasting, RHYTHM), 8_000),
                GameInstrument.BASS to solos(bass, Sound(lasting, ABOVE_BASS), 5_000),
                GameInstrument.DRUMS to solos(drums, Sound(lasting, ABOVE_BASS), 4_000)
            )
        )
    }

    private fun solos(own: Sound, rest: Sound, minMs: Int): List<GameSolo> =
        SoloFinder.find(own.steps(), rest.steps(), stepMs = hopMs * FRAMES_IN_STEP, minMs = minMs, startMs = startMs)

    private inline fun combine(one: ByteArray, other: ByteArray, how: (Int, Int) -> Int): ByteArray =
        ByteArray(frames * BANDS) { how(one[it].toInt() and 0xFF, other[it].toInt() and 0xFF).coerceIn(0, 255).toByte() }

    /** Without what sounds only for a moment, as the drums do: in each band, the middle one of those that are near in time. */
    private fun lasting(of: ByteArray): ByteArray {
        val result = ByteArray(frames * BANDS)
        val near = IntArray(NEAR * 2 + 1)
        for (band in 0 until BANDS) for (frame in 0 until frames) {
            var size = 0
            for (at in max(0, frame - NEAR)..minOf(frames - 1, frame + NEAR)) {
                val value = of[at * BANDS + band].toInt() and 0xFF
                var place = size++
                while (place > 0 && near[place - 1] > value) {
                    near[place] = near[place - 1]
                    place--
                }
                near[place] = value
            }
            result[frame * BANDS + band] = near[size / 2].toByte()
        }
        return result
    }

    /** Some of the [bands] of some levels. */
    private inner class Sound(private val levels: ByteArray, private val bands: IntRange) {
        private val count = bands.last - bands.first + 1

        private fun level(frame: Int, band: Int): Float = (levels[frame * BANDS + band].toInt() and 0xFF) / 255f

        private fun growth(frame: Int, band: Int): Float =
            max(0f, level(frame, band) - if (frame < LAG) 0f else level(frame - LAG, band))

        fun mean(): Float = if (frames == 0) 0f else steps().average().toFloat()

        /** How loud it is, a few frames at a time. */
        fun steps(): FloatArray = FloatArray(frames / FRAMES_IN_STEP) { step ->
            var sum = 0f
            for (frame in step * FRAMES_IN_STEP until (step + 1) * FRAMES_IN_STEP) for (band in bands) sum += level(frame, band)
            sum / (FRAMES_IN_STEP * count)
        }

        fun hits(): List<SoundHit> {
            val growths = FloatArray(frames) { frame ->
                var sum = 0f
                for (band in bands) sum += growth(frame, band)
                sum / count
            }
            val peaks = peaks(growths)
            return peaks.mapIndexed { index, frame ->
                var weighted = 0f
                for (band in bands) weighted += growth(frame, band) * (band - bands.first)
                // What is much weaker sounds over it, but does not end it
                val next = (index + 1 until peaks.size).firstOrNull { growths[peaks[it]] >= growths[frame] * REPLACES }
                SoundHit(
                    timeMs = (startMs + (frame + 1) * hopMs - LATE_MS).roundToInt().coerceAtLeast(0),
                    strength = growths[frame],
                    height = weighted / (growths[frame] * count * (count - 1)),
                    sustainMs = ((sustainEnd(frame, next?.let { peaks[it] } ?: frames) - frame) * hopMs).roundToInt()
                )
            }
        }

        /** Where the sound grows more than around it. */
        private fun peaks(growths: FloatArray): List<Int> {
            val sums = DoubleArray(growths.size + 1)
            for (index in growths.indices) sums[index + 1] = sums[index] + growths[index]
            val around = (AROUND_MS / hopMs).roundToInt()
            val apart = (APART_MS / hopMs).roundToInt().coerceAtLeast(1)
            val peaks = ArrayList<Int>()
            for (frame in growths.indices) {
                val value = growths[frame]
                val from = max(0, frame - around)
                val to = minOf(growths.size, frame + around + 1)
                if (value < (sums[to] - sums[from]) / (to - from) * ABOVE + LEAST) continue
                // The first one, if several are the same
                val isHighest = (max(0, frame - apart) until frame).all { growths[it] < value } &&
                    (frame + 1..minOf(growths.size - 1, frame + apart)).all { growths[it] <= value }
                if (isHighest) peaks += frame
            }
            return peaks
        }

        /** Until when what begins at [frame] is heard, not later than [limit]. */
        private fun sustainEnd(frame: Int, limit: Int): Int {
            // Only in the bands where it began
            val weights = FloatArray(BANDS) { if (it in bands) growth(frame, it) else 0f }
            fun loudness(at: Int): Float {
                var sum = 0f
                for (band in bands) sum += weights[band] * level(at, band)
                return sum
            }
            val last = minOf(limit, frames, frame + (MAX_SUSTAIN_MS / hopMs).toInt())
            // The window needs some frames to be full of the new sound
            val full = frame + SpectrumAnalyzer.WINDOW / HOP
            if (full >= last) return last
            val enough = loudness(full) * STILL_SOUNDS
            var quiet = 0
            for (at in full until last) {
                quiet = if (loudness(at) < enough) quiet + 1 else 0
                if (quiet == MAX_QUIET) return at - MAX_QUIET + 1
            }
            return last
        }
    }

    private companion object {
        const val BANDS = 32
        const val HOP = 512

        // Each band begins 1.2 times higher than the one before: 45, 230, 1100, 3300 and 14000 Hz are the 0, 9, 18, 24 and 32
        val BASS = 0..8
        val ABOVE_BASS = 9..31
        val GUITAR = 8..24
        val RHYTHM = 8..20
        val LEAD = 14..26
        val VOICE = 10..24
        val OTHERS = 19..31

        /** How loud the sides have to be, next to all of it, to have the guitars. */
        const val WIDE = 0.35f

        /** In frames, at each side. What lasts less than half of all of them is a drum. */
        const val NEAR = 6
        const val FRAMES_IN_STEP = 16

        /** In frames. A sound takes more than one to grow. */
        const val LAG = 2

        /** A hit is noticed when this much of it is already in the window, as measured with sounds of known times. */
        const val LATE_MS = 22f

        const val AROUND_MS = 750f
        const val APART_MS = 45f
        const val ABOVE = 1.5f
        const val LEAST = 0.015f

        const val REPLACES = 0.5f
        const val STILL_SOUNDS = 0.75f
        const val MAX_QUIET = 4
        const val MAX_SUSTAIN_MS = 4_000f
    }
}
