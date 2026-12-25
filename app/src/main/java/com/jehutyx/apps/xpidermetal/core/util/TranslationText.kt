package com.jehutyx.apps.xpidermetal.core.util

/** The translator works sentence by sentence, and would join the paragraphs of a longer text. */
object TranslationText {
    private val SENTENCE_END = Regex("""(?<=[.!?…]["”»)]?)\s+(?=[\p{Lu}\p{N}"“«¿¡(])""")

    /**
     * The translator takes a title in capitals for a name or an acronym, and leaves it as it is.
     * It also translates apart what is in brackets, which in a title is often the beginning of the sentence.
     */
    fun titleToTranslate(title: String): String {
        val clean = MetalQueryNormalizer.cleanTrackTitle(title).filterNot { it in "()[]" }
        val isShouted = clean.any { it.isLetter() } && clean.none { it.isLowerCase() } && clean.any { it.isWhitespace() }
        return if (isShouted) clean.lowercase().replaceFirstChar { it.titlecase() } else clean
    }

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
