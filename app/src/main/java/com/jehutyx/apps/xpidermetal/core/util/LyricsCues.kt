package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.LrcLine

/** What is heard while a line of the lyrics is on. */
enum class LyricsCue { VOICE, MUSIC, GUITAR_SOLO }

/** Tells what is sung from the marks that lyrics use for instrumental parts, such as `♪` or `[Solo: King]`. */
object LyricsCues {
    /** What the editor writes where nobody sings. */
    const val MUSIC_TEXT = "♪"

    /** What the editor writes for a solo. */
    const val GUITAR_SOLO_TEXT = "[Guitar solo]"

    private const val LONG_GAP_MS = 12_000L

    private val BRACKETED = Regex("""^[\[(*\{].*[\])*\}]$""")
    private val GUITAR = Regex("""\b(guitars?|guitarras?)\b""", RegexOption.IGNORE_CASE)
    private val SOLO = Regex("""\bsolos?\b""", RegexOption.IGNORE_CASE)
    private val OTHER_SOLO = Regex(
        """\b(drums?|bass|bater[ií]a|bajo|keyboards?|teclados?|piano|organ|sax|saxophone|violin|viol[ií]n)\b""",
        RegexOption.IGNORE_CASE
    )

    /** `Solo`, `Solos: Hanneman, King`, `Lead 2`. Not `(Solo tú)`, which is sung. */
    private val SOLO_MARK = Regex("""^(solos?|leads?)(\s*[\-–—:].*|\s+\d+)?$""", RegexOption.IGNORE_CASE)
    private val GUITAR_SOLO = Regex(
        """^((lead\s+)?guitar\s+solos?|solos?\s+(de\s+)?guitarra)(\s*[\-–—:].*|\s+\d+)?$""",
        RegexOption.IGNORE_CASE
    )
    private val INSTRUMENTAL = Regex(
        """^(instrumental(es)?|(guitar\s+)?riff|intro|outro|interlude|interludio|music|m[uú]sica|break)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    /** `[Verse 1]`, which names what follows. */
    fun isHeading(text: String): Boolean =
        text.trim().let { it.startsWith('[') && it.endsWith(']') } && of(text) == LyricsCue.VOICE

    fun of(text: String): LyricsCue {
        val clean = text.trim()
        if (clean.none { it.isLetterOrDigit() }) return LyricsCue.MUSIC
        if (GUITAR_SOLO.matches(clean)) return LyricsCue.GUITAR_SOLO
        if (!BRACKETED.matches(clean)) return LyricsCue.VOICE

        val inside = label(clean)
        val isSolo = SOLO_MARK.matches(inside) ||
            SOLO.containsMatchIn(inside) && (clean.startsWith('[') || GUITAR.containsMatchIn(inside) || OTHER_SOLO.containsMatchIn(inside))
        return when {
            isSolo && OTHER_SOLO.containsMatchIn(inside) && !GUITAR.containsMatchIn(inside) -> LyricsCue.MUSIC
            isSolo -> LyricsCue.GUITAR_SOLO
            INSTRUMENTAL.matches(inside) -> LyricsCue.MUSIC
            else -> LyricsCue.VOICE
        }
    }

    /** The mark without its brackets, empty if it is only a symbol. */
    fun label(text: String): String = text.trim { !it.isLetterOrDigit() }

    /**
     * What sounds at [positionMs], while the line at [index] is the current one. Many lyrics don't mark
     * their instrumental parts: then a line is over some time after it, if the next one is far away.
     */
    fun at(lines: List<LrcLine>, index: Int, positionMs: Long): LyricsCue {
        val line = lines.getOrNull(index) ?: return LyricsCue.MUSIC
        val cue = of(line.text)
        if (cue != LyricsCue.VOICE) return cue
        val next = lines.getOrNull(index + 1)?.timestampMs ?: Long.MAX_VALUE
        if (next - line.timestampMs < LONG_GAP_MS) return cue
        val sungUntil = line.words.lastOrNull()?.let { it.timestampMs + 2_000L }
            ?: (line.timestampMs + (line.text.trim().split(' ').size * 700L).coerceIn(4_000L, 9_000L))
        return if (positionMs > sungUntil) LyricsCue.MUSIC else cue
    }
}
