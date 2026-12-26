package com.jehutyx.apps.xpidermetal.core.util

import java.util.Locale

/** How the letters of a tag are written. */
enum class TagCase {
    /** Every Word. */
    WORDS,

    /** Only the first one. */
    SENTENCE,
    UPPER,
    LOWER;

    fun apply(text: String): String = when (this) {
        WORDS -> capitalized(text) { true }
        SENTENCE -> {
            var isFirst = true
            capitalized(text) { isFirst.also { isFirst = false } }
        }
        UPPER -> text.uppercase(Locale.ROOT)
        LOWER -> text.lowercase(Locale.ROOT)
    }

    private companion object {
        private val WORD = Regex("""[\p{L}\p{M}\p{N}'’]+""")

        /** Not "VI" nor "XI": they are less often a number than a word or a name. */
        private val NUMERALS = setOf("ii", "iii", "iv", "vii", "viii", "ix", "xii", "xiii")

        /** With the first letter of each word that [isWanted] as a capital. */
        fun capitalized(text: String, isWanted: () -> Boolean): String {
            // In a text that is all capitals they say nothing. In another one, "AC/DC" and "McCoy" are like that on purpose
            val isShouted = text.none { it.isLowerCase() }
            return WORD.replace(text) { found ->
                val word = found.value
                val isStart = isWanted()
                val isOnPurpose = !isShouted && word.drop(1).any { it.isUpperCase() }
                when {
                    isOnPurpose -> word
                    word.lowercase(Locale.ROOT) in NUMERALS -> word.uppercase(Locale.ROOT)
                    isStart -> word.lowercase(Locale.ROOT).replaceFirstLetter()
                    else -> word.lowercase(Locale.ROOT)
                }
            }
        }

        /** After an apostrophe too, as in "'Til", but not after a number, as in "2nd". */
        private fun String.replaceFirstLetter(): String {
            val first = indexOfFirst { it.isLetterOrDigit() }
            return if (first < 0) this else replaceRange(first, first + 1, this[first].titlecase(Locale.ROOT))
        }
    }
}
