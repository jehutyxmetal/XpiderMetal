package com.jehutyx.apps.xpidermetal.core.util

/**
 * What the name of a compressed file says.
 * @property base how it is called without what says that it is compressed
 */
data class ArchiveName(val base: String, val isFirst: Boolean, private val number: Int, private val style: Style) {
    enum class Style { WHOLE, PART, NUMBER, OLD }

    companion object {
        private val PART = Regex("""(.+)\.part(\d+)\.rar""", RegexOption.IGNORE_CASE)
        private val NUMBER = Regex("""(.+)\.(?:zip|7z|rar)\.(\d{3})""", RegexOption.IGNORE_CASE)
        private val WHOLE = Regex("""(.+)\.(?:zip|7z|rar)""", RegexOption.IGNORE_CASE)
        private val OLD = Regex("""(.+)\.r(\d{2})""", RegexOption.IGNORE_CASE)

        /** Null if it is not one. */
        fun of(name: String): ArchiveName? {
            PART.matchEntire(name)?.let { return read(it, Style.PART, first = 1) }
            NUMBER.matchEntire(name)?.let { return read(it, Style.NUMBER, first = 1) }
            WHOLE.matchEntire(name)?.let { return ArchiveName(it.groupValues[1], isFirst = true, number = -1, style = Style.WHOLE) }
            return OLD.matchEntire(name)?.let { read(it, Style.OLD, first = -1) }
        }

        private fun read(match: MatchResult, style: Style, first: Int): ArchiveName {
            val number = match.groupValues[2].toInt()
            return ArchiveName(match.groupValues[1], number == first, number, style)
        }

        /** All the parts of [first], beginning with it, among the [names] of its folder. */
        fun volumes(first: String, names: List<String>): List<String> {
            val main = of(first) ?: return listOf(first)
            // The old way has "album.rar", "album.r00", "album.r01"
            val style = if (main.style == Style.WHOLE) (if (first.endsWith(".rar", ignoreCase = true)) Style.OLD else return listOf(first)) else main.style
            val others = names.mapNotNull { name -> of(name)?.let { name to it } }
                .filter { (name, part) -> name != first && part.style == style && !part.isFirst && part.base.equals(main.base, ignoreCase = true) }
                .sortedBy { it.second.number }
            return listOf(first) + others.map { it.first }
        }
    }
}
