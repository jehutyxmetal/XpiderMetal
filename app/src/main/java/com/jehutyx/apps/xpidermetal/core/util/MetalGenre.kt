package com.jehutyx.apps.xpidermetal.core.util

/** Tells apart the bands that an encyclopedia of metal can have. */
object MetalGenre {
    private val STYLES = listOf("metal", "thrash", "doom", "sludge", "stoner", "djent", "deathcore", "nwobhm", "dsbm")

    /** Many leave the word metal out: "Black/Death". */
    private val SHORT = setOf("black", "death", "heavy", "speed", "power")
    private val VAGUE = setOf(
        "other", "others", "unknown", "<unknown>", "misc", "miscellaneous", "various", "music", "genre", "otros", "otro", "desconocido",
        // What the app itself writes for the songs without one
        "no genre", "sin género"
    )
    private val SEPARATOR = Regex("""[/,;|&]|\s+-\s+""")

    /** False only when all the [genres] that say something are another music. */
    fun mayBeMetal(genres: Collection<String>): Boolean {
        val names = genres.flatMap { SEPARATOR.split(it.lowercase()) }.map { it.trim() }
            // Old tags only have a number between parentheses
            .filter { name -> name.any { it.isLetter() } && name !in VAGUE }
        return names.isEmpty() || names.any { name -> name in SHORT || "grind" in name || STYLES.any { it in name } }
    }
}
