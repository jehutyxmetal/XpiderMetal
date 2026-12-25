package com.jehutyx.apps.xpidermetal.data.ai

/** Input windows of the Silero VAD v5 model at 16 kHz, and whether its output can be trusted. */
object SileroVadInput {
    const val FRAME_SAMPLES = 512
    const val CONTEXT_SAMPLES = 64
    const val WINDOW_SAMPLES = CONTEXT_SAMPLES + FRAME_SAMPLES

    private const val VOICE_PROBABILITY = 0.5f
    private const val MIN_VOICED_FRACTION = 0.10f

    /**
     * The model is trained on speech: in metal songs it often finds 0-2 % of voice, and aligning to
     * that would squeeze all the lyrics into a few seconds.
     */
    fun foundEnoughVoice(probabilities: FloatArray): Boolean =
        probabilities.isNotEmpty() &&
            probabilities.count { it >= VOICE_PROBABILITY } >= probabilities.size * MIN_VOICED_FRACTION

    /**
     * Frame [index] preceded by the last [CONTEXT_SAMPLES] of the previous one (silence for the first).
     * The model accepts the bare frame too, but then its probabilities are meaningless.
     */
    fun window(samples: FloatArray, index: Int): FloatArray {
        val start = index * FRAME_SAMPLES
        val from = (start - CONTEXT_SAMPLES).coerceAtLeast(0)
        val window = FloatArray(WINDOW_SAMPLES)
        samples.copyInto(window, WINDOW_SAMPLES - (start + FRAME_SAMPLES - from), from, start + FRAME_SAMPLES)
        return window
    }
}
