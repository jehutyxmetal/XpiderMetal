package com.xpidermetal.app.core.util

/** The translator works sentence by sentence, and would join the paragraphs of a longer text. */
object TranslationText {
    private val SENTENCE_END = Regex("""(?<=[.!?…]["”»)]?)\s+(?=[\p{Lu}\p{N}"“«¿¡(])""")

    /** Applies [transform] to each sentence of [text] and keeps its line breaks. */
    suspend fun mapSentences(text: String, transform: suspend (String) -> String): String {
        val lines = text.split('\n').map { line ->
            // Only symbols, such as ♪
            if (line.none { it.isLetter() }) return@map line
            val sentences = mutableListOf<String>()
            for (sentence in line.split(SENTENCE_END)) sentences += transform(sentence)
            sentences.joinToString(" ")
        }
        return lines.joinToString("\n")
    }
}
