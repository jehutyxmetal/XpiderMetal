package com.jehutyx.apps.xpidermetal.data.broadcast

/** What a station says that it is playing, which each one writes in its own way. */
object IcyTitle {
    private val FIELD = Regex("""(\w+)="([^"]*)"""")
    private val EMPTY = setOf("", "-", "–", "unknown", "n/a", "null", "undefined", "unknown - unknown", "no title", "airtime!")

    /** "Artist - Title", or null if it says nothing about a song. */
    fun clean(raw: String?, station: String): String? {
        val text = raw?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
        val song = if ("=\"" in text) ofFields(text) else text
        val trimmed = song.trim(' ', '-', '–', '|').trim()
        return trimmed.takeIf { it.lowercase() !in EMPTY && !it.equals(station.trim(), ignoreCase = true) && !isWebAddress(it) }
    }

    /** Such as `Metallica - text="One" song_spot="M"` or `title="One",artist="Metallica"`. */
    private fun ofFields(text: String): String {
        val fields = FIELD.findAll(text).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        // Those that are not songs are advertisements
        if (fields["song_spot"] in setOf("T", "F")) return ""
        val title = fields["text"] ?: fields["title"] ?: return ""
        val artist = fields["artist"] ?: text.substringBefore("=\"").substringBeforeLast(' ', "").trim(' ', '-', ',')
        return listOf(artist, title).filter { it.isNotEmpty() }.joinToString(" - ")
    }

    /** What to look for in the library: the words of the artist and of the title. */
    fun searchText(song: String): String =
        song.replace(Regex("""[(\[][^)\]]*[)\]]"""), " ").replace(Regex("""\s[-–—|]\s"""), " ").replace(Regex("""\s+"""), " ").trim()
}
