package com.jehutyx.apps.xpidermetal.core.game

import com.jehutyx.apps.xpidermetal.core.util.SpectrumAnalyzer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A moment of a song in which something begins to sound. */
data class SoundHit(
    val timeMs: Int,
    /** How much the sound grows, compared only with the other hits of the song. More if it is on the beat. */
    val strength: Float,
    /** From 0, for the lowest notes, to 1. */
    val height: Float,
    /** How long it goes on sounding, until another hit takes its place. */
    val sustainMs: Int
)

/**
 * Finds the hits of a whole song, which comes in pieces. It listens to all the instruments together: what counts is that
 * something begins, how strong it is next to the rest of the song, whether it is on the beat, and which note sounds then.
 *
 * @param startMs the moment of the song of the first sample
 */
class HitFinder(sampleRate: Float, private val startMs: Float = 0f) {
    /** Between two samples of an old recording others are put, or its window would last twice as long. */
    private val repeats = (USUAL_RATE / sampleRate).roundToInt().coerceAtLeast(1)
    private val rate = sampleRate * repeats
    private var lastSample = 0f

    private val slow = SpectrumAnalyzer(BANDS, WINDOW, FLOOR_DB, CEILING_DB)
    private val fast = SpectrumAnalyzer(BANDS, WINDOW / 2, FLOOR_DB, CEILING_DB)
    private val ring = FloatArray(WINDOW)
    private val current = FloatArray(BANDS)
    private var written = 0L

    /** The levels of each frame, one byte for each band: a long song has many. */
    private var levels = ByteArray(BANDS * 8_192)

    /** How much each note is heard in each frame. */
    private var notes = ByteArray(NOTES * 8_192)
    private var frames = 0

    /** What is only heard at a frequency, and not around it, as noise is. */
    private val lines = FloatArray(WINDOW / 4)
    private val noteBins = FloatArray(NOTES) { LOWEST_NOTE_HZ * 2f.pow(it / 12f) / (rate / WINDOW) }

    private val hopMs = HOP * 1000f / rate

    /** Mono samples, from -1 to 1. */
    fun add(samples: FloatArray, count: Int) {
        for (index in 0 until count) {
            val sample = samples[index]
            for (step in 1..repeats) {
                ring[(written++ and (ring.size - 1L)).toInt()] = lastSample + (sample - lastSample) * step / repeats
                if (written % HOP == 0L) addFrame()
            }
            lastSample = sample
        }
    }

    private fun addFrame() {
        val from = frames * BANDS
        if (from + BANDS > levels.size) {
            levels = levels.copyOf(levels.size * 2)
            notes = notes.copyOf(notes.size * 2)
        }
        val oldest = (written and (ring.size - 1L)).toInt()
        // Low sounds need the long window, and the others are placed better with the short one
        slow.analyze(ring, oldest, rate, current)
        for (band in 0 until LOW_BANDS) levels[from + band] = byteOf(current[band])
        addNotes()
        fast.analyze(ring, oldest + WINDOW / 2, rate, current)
        for (band in LOW_BANDS until BANDS) levels[from + band] = byteOf(current[band])
        frames++
    }

    private fun byteOf(value: Float) = (value * 255f).roundToInt().coerceIn(0, 255).toByte()

    /** Each note has its overtones, and the ones of a guitar are often louder than the note itself. */
    private fun addNotes() {
        for (bin in lines.indices) lines[bin] = sqrt(slow.amplitude(bin + 1))
        val from = frames * NOTES
        for (note in 0 until NOTES) {
            var sum = 0f
            var weight = 1f
            for (overtone in 1..OVERTONES) {
                val bin = noteBins[note] * overtone - 1f
                val at = bin.toInt()
                if (at + 5 >= lines.size) break
                val here = lines[max(0, at)] + (lines[at + 1] - lines[max(0, at)]) * (bin - at)
                // Halfway to its neighbours there is only noise
                val half = (noteBins[note] / 2).coerceIn(1.5f, 5f).roundToInt()
                sum += weight * (here - (lines[max(0, at - half)] + lines[at + half]) / 2)
                weight *= 0.86f
            }
            notes[from + note] = byteOf((sum * 0.8f).coerceIn(0f, 1f))
        }
    }

    /** All the hits, in order. */
    fun finish(): List<SoundHit> {
        if (frames == 0) return emptyList()
        val top = loudest()
        val growths = FloatArray(frames) { frame ->
            var sum = 0f
            for (band in 0 until BANDS) sum += growth(frame, band, top)
            sum / BANDS
        }
        val peaks = peaks(growths)
        val force = force(top)
        val onBeat = onBeat(force, peaks)
        val heights = heights(peaks, top)
        return peaks.mapIndexed { index, frame ->
            // What is much weaker sounds over it, but does not end it
            val next = (index + 1 until peaks.size).firstOrNull { growths[peaks[it]] >= growths[frame] * REPLACES }?.let { peaks[it] } ?: frames
            SoundHit(
                timeMs = (startMs + (frame + 1 + between(growths, frame)) * hopMs - LATE_MS).roundToInt().coerceAtLeast(0),
                strength = (max(0, frame - 1)..minOf(frames - 1, frame + 1)).maxOf { force[it] } * onBeat[index],
                height = heights[index],
                sustainMs = ((sustainEnd(frame, next, top) - frame) * hopMs).roundToInt()
            )
        }
    }

    /** What is loud in this song. A quiet recording has the same hits as a loud one, but silence is not made louder. */
    private fun loudest(): Float {
        val counts = IntArray(256)
        for (index in 0 until frames * BANDS) counts[levels[index].toInt() and 0xFF]++
        var left = frames * BANDS / 50
        var value = 255
        while (value > 0 && left >= counts[value]) left -= counts[value--]
        return max(value / 255f * RANGE_DB + FLOOR_DB, QUIETEST_DB)
    }

    /** From 0 to 1, or a little more for what is louder than nearly all of the song. */
    private fun level(frame: Int, band: Int, top: Float): Float {
        val db = (levels[frame * BANDS + band].toInt() and 0xFF) / 255f * RANGE_DB + FLOOR_DB
        return ((db - top) / HEARD_DB + 1f).coerceAtLeast(0f)
    }

    /** Next to its neighbours too: a note that shakes goes from one band to another, and that is not a new one. */
    private fun growth(frame: Int, band: Int, top: Float): Float {
        val now = level(frame, band, top)
        if (now == 0f || frame < LAG) return now
        var before = level(frame - LAG, band, top)
        if (band > 0) before = max(before, level(frame - LAG, band - 1, top))
        if (band < BANDS - 1) before = max(before, level(frame - LAG, band + 1, top))
        return max(0f, now - before)
    }

    /**
     * How strong what begins in each frame is. To find a hit all of them count, but a drum or a chord is more than a
     * string that is barely heard.
     */
    private fun force(top: Float): FloatArray {
        val sizes = FloatArray(256) { 10f.pow((it / 255f * RANGE_DB + FLOOR_DB - top) / 40f) }
        fun size(frame: Int, band: Int) = if (frame < 0) 0f else sizes[levels[frame * BANDS + band].toInt() and 0xFF]
        return FloatArray(frames) { frame ->
            var sum = 0f
            for (band in 0 until BANDS) sum += max(0f, size(frame, band) - size(frame - LAG, band))
            sum / BANDS
        }
    }

    /** Where the sound grows more than around it. */
    private fun peaks(growths: FloatArray): List<Int> {
        val sums = DoubleArray(growths.size + 1)
        for (index in growths.indices) sums[index + 1] = sums[index] + growths[index]
        val around = (AROUND_MS / hopMs).roundToInt()
        val apart = (APART_MS / hopMs).roundToInt().coerceAtLeast(1)
        val strong = strongest(growths)
        return growths.indices.filter { frame ->
            val value = growths[frame]
            val from = max(0, frame - around)
            val to = minOf(growths.size, frame + around + 1)
            value >= (sums[to] - sums[from]) / (to - from) * ABOVE + LEAST + strong[frame] * LEAST_OF_STRONG &&
                // The first one, if several are the same
                (max(0, frame - apart) until frame).all { growths[it] < value } &&
                (frame + 1..minOf(growths.size - 1, frame + apart)).all { growths[it] <= value }
        }
    }

    /** What the strong hits around each frame grow, for a quiet part to be compared only with itself. */
    private fun strongest(growths: FloatArray): FloatArray {
        val size = (STRONG_MS / hopMs).roundToInt()
        val pieces = growths.toList().chunked(size).map { piece -> piece.sorted()[(piece.size * 0.97f).toInt().coerceAtMost(piece.size - 1)] }
        return FloatArray(growths.size) { frame ->
            val piece = frame / size
            maxOf(pieces[piece], pieces.getOrElse(piece - 1) { 0f } * 0.7f, pieces.getOrElse(piece + 1) { 0f } * 0.7f)
        }
    }

    /** The top of a peak is between two frames: this is how far it is from [frame], in frames. */
    private fun between(growths: FloatArray, frame: Int): Float {
        if (frame == 0 || frame == growths.size - 1) return 0f
        val before = growths[frame - 1]
        val after = growths[frame + 1]
        val bend = before - 2 * growths[frame] + after
        return if (bend >= -1e-6f) 0f else ((before - after) / (2 * bend)).coerceIn(-0.5f, 0.5f)
    }

    /** How much each hit is worth for the beat, since the levels with fewer notes have to choose. */
    private fun onBeat(force: FloatArray, peaks: List<Int>): FloatArray {
        val beats = BeatTracker.beats(force, 1000f / hopMs)
        if (beats.size < 4) return FloatArray(peaks.size) { 1f }
        // Of each two beats, the ones that sound more around there
        fun loud(beat: Int): Float = (max(0, beats[beat] - 2)..minOf(frames - 1, beats[beat] + 2)).maxOf { force[it] }
        val louds = FloatArray(beats.size, ::loud)
        fun isMain(beat: Int): Boolean {
            var same = 0f
            var other = 0f
            for (at in max(0, beat - 16)..minOf(beats.lastIndex, beat + 16)) if ((at - beat) % 2 == 0) same += louds[at] else other += louds[at]
            return if (abs(same - other) < 0.05f * (same + other)) beat % 2 == 0 else same > other
        }
        val off = OFF_BEAT_MS / hopMs
        return FloatArray(peaks.size) { index ->
            val frame = peaks[index]
            val found = beats.binarySearch(frame)
            val after = (if (found >= 0) found else -found - 1).coerceIn(1, beats.lastIndex)
            val length = (beats[after] - beats[after - 1]).toFloat()
            val place = (frame - beats[after - 1]) / length
            fun isAt(part: Float) = abs(place - part) * length <= off
            when {
                isAt(0f) -> if (isMain(after - 1)) MAIN_BEAT else BEAT
                isAt(1f) -> if (isMain(after)) MAIN_BEAT else BEAT
                isAt(0.5f) -> HALF_BEAT
                else -> 1f
            }
        }
    }

    /**
     * From the lowest sound to the highest one: the note that is heard once the blow of the drums is over, or without a
     * clear one, where most of the sound begins.
     */
    private fun heights(peaks: List<Int>, top: Float): FloatArray {
        val heights = FloatArray(peaks.size) { index ->
            var weighted = 0f
            var grown = 0f
            for (band in 0 until BANDS) {
                val growth = growth(peaks[index], band, top)
                weighted += growth * band
                grown += growth
            }
            weighted / (grown * (BANDS - 1))
        }
        for (index in peaks.indices) {
            val note = note(peaks[index], peaks.getOrElse(index + 1) { frames }) ?: continue
            heights[index] = ln(LOWEST_NOTE_HZ * 2f.pow(note / 12f) / LOWEST_HZ) / WHOLE_RANGE
        }
        return heights
    }

    /** The note that is heard best from [frame] to [next]. Null if there is only noise. */
    private fun note(frame: Int, next: Int): Int? {
        val from = minOf(frame + 2, frames - 1)
        val to = minOf(next, frame + NOTE_FRAMES, frames).coerceAtLeast(from + 1)
        val sums = FloatArray(NOTES)
        for (at in from until to) for (note in 0 until NOTES) sums[note] += (notes[at * NOTES + note].toInt() and 0xFF).toFloat()
        val best = sums.indices.maxBy { sums[it] }
        return best.takeIf { sums[best] / (to - from) >= CLEAR && sums[best] >= sums.average() * STANDS_OUT }
    }

    /** Until when what begins at [frame] is heard, not later than [limit]. */
    private fun sustainEnd(frame: Int, limit: Int, top: Float): Int {
        // Only in the bands where it began
        val weights = FloatArray(BANDS) { growth(frame, it, top) }
        fun loudness(at: Int): Float {
            var sum = 0f
            for (band in 0 until BANDS) sum += weights[band] * level(at, band, top)
            return sum
        }
        val last = minOf(limit, frames, frame + (MAX_SUSTAIN_MS / hopMs).toInt())
        // The window needs some frames to be full of the new sound
        val full = frame + WINDOW / HOP
        if (full >= last) return last
        val enough = loudness(full) * STILL_SOUNDS
        var quiet = 0
        for (at in full until last) {
            quiet = if (loudness(at) < enough) quiet + 1 else 0
            if (quiet == MAX_QUIET) return at - MAX_QUIET + 1
        }
        return last
    }

    private companion object {
        const val USUAL_RATE = 44_100f
        const val WINDOW = SpectrumAnalyzer.WINDOW
        const val BANDS = 32
        const val HOP = 512

        /** Up to 230 Hz. */
        const val LOW_BANDS = 9

        /** All that a song can have, so that nothing is cut in the ones that are very loud. */
        const val FLOOR_DB = -80f
        const val CEILING_DB = 22f
        const val RANGE_DB = CEILING_DB - FLOOR_DB

        /** Under the loudest of the song, what is heard. */
        const val HEARD_DB = 42f
        const val QUIETEST_DB = -30f

        /** From a very low guitar, for four octaves and a half. */
        const val LOWEST_NOTE_HZ = 55f
        const val NOTES = 54
        const val OVERTONES = 8
        const val NOTE_FRAMES = 12
        const val CLEAR = 12f
        const val STANDS_OUT = 2.2f
        const val LOWEST_HZ = 45f
        val WHOLE_RANGE = ln(14_000f / LOWEST_HZ)

        /** In frames. A sound takes more than one to grow. */
        const val LAG = 2

        /** A hit is noticed when this much of it is already in the window, as measured with sounds of known times. */
        const val LATE_MS = 18f

        const val AROUND_MS = 110f
        const val APART_MS = 38f
        const val ABOVE = 1.4f
        const val LEAST = 0.012f
        const val STRONG_MS = 3_000f
        const val LEAST_OF_STRONG = 0.05f

        const val OFF_BEAT_MS = 45f
        const val MAIN_BEAT = 2.2f
        const val BEAT = 1.7f
        const val HALF_BEAT = 1.3f

        const val REPLACES = 0.5f
        const val STILL_SOUNDS = 0.75f
        const val MAX_QUIET = 4
        const val MAX_SUSTAIN_MS = 4_000f
    }
}
