package com.jehutyx.apps.xpidermetal.data.ai

/** From the numbers of TinyASR to words with their time. All of it belongs to its pack `en-es-it-pt`. */
object TinyAsrDecoding {
    /** Their place in the model. */
    private val LANGUAGES = listOf("en", "es", "it", "pt")

    private const val BLANK = 0
    private const val END_OF_TURN = 12
    private const val SHARED_TOKENS = 32
    private const val LANGUAGE_TOKENS = 1_024
    private const val MOST_TOKENS_PER_STEP = 3
    private const val STEP_MS = 40L
    private const val WORD_START = '▁'

    const val WINDOW_MS = 20_000L
    private const val STRIDE_MS = 15_000L

    /** Under this, what it has recognized is mostly chance: harsh vocals gave up to 8 %, and mixed ones from 10 %. */
    private const val LEAST_RECOGNIZED = 0.10f

    /** Its number for the model, or null if it doesn't know the language [code]. */
    fun languageId(code: String): Int? = LANGUAGES.indexOf(code.substringBefore('-')).takeIf { it >= 0 }

    fun recognizedEnough(fraction: Float): Boolean = fraction >= LEAST_RECOGNIZED

    /** A piece of the song, of which only the words that begin from [keepFromMs] until [keepToMs] count. */
    data class Window(val startMs: Long, val endMs: Long, val keepFromMs: Long, val keepToMs: Long)

    /** They overlap, since the words at the edges are cut. */
    fun windows(durationMs: Long): List<Window> {
        val margin = (WINDOW_MS - STRIDE_MS) / 2
        val result = mutableListOf<Window>()
        var start = 0L
        while (durationMs > 0) {
            val isLast = start + WINDOW_MS >= durationMs
            result += Window(
                startMs = start,
                endMs = minOf(start + WINDOW_MS, durationMs),
                keepFromMs = if (start == 0L) 0L else start + margin,
                keepToMs = if (isLast) Long.MAX_VALUE else start + WINDOW_MS - margin
            )
            if (isLast) break
            start += STRIDE_MS
        }
        return result
    }

    data class Token(val id: Int, val step: Int)

    /**
     * Takes the most likely token of each step. [predict] prepares the next one from the two last tokens, and [join]
     * scores all the tokens for a step.
     */
    fun <P> tokens(steps: Int, languageId: Int, predict: (Int, Int) -> P, join: (Int, P) -> FloatArray): List<Token> {
        val result = mutableListOf<Token>()
        var last = BLANK
        var beforeLast = BLANK
        var prediction = predict(beforeLast, last)
        var step = 0
        var inStep = 0
        while (step < steps) {
            val best = mostLikely(join(step, prediction), languageId)
            if (best != BLANK) {
                result += Token(best, step)
                beforeLast = last
                last = best
                prediction = predict(beforeLast, last)
                inStep++
            }
            if (best == BLANK || inStep == MOST_TOKENS_PER_STEP) {
                step++
                inStep = 0
            }
        }
        return result.filter { it.id != END_OF_TURN }
    }

    /** Only among the shared tokens, the English ones, which all the languages use, and those of the language. */
    private fun mostLikely(scores: FloatArray, languageId: Int): Int {
        var best = BLANK
        val own = SHARED_TOKENS + languageId * LANGUAGE_TOKENS
        for (range in listOf(0 until SHARED_TOKENS + LANGUAGE_TOKENS, own until own + LANGUAGE_TOKENS)) {
            for (id in range) if (scores[id] > scores[best]) best = id
        }
        return best
    }

    fun words(tokens: List<Token>, vocabulary: List<String>, window: Window): List<TimedWord> {
        val words = mutableListOf<TimedWord>()
        for (token in tokens) {
            val piece = vocabulary[token.id]
            val start = window.startMs + token.step * STEP_MS
            if (words.isEmpty() || piece.startsWith(WORD_START)) {
                words += TimedWord(piece.replace(WORD_START, ' ').trim(), start, start + STEP_MS)
            } else {
                val word = words.removeAt(words.lastIndex)
                words += word.copy(text = word.text + piece, endMs = start + STEP_MS)
            }
        }
        return words.filter { it.text.isNotEmpty() && it.startMs >= window.keepFromMs && it.startMs < window.keepToMs }
    }
}
