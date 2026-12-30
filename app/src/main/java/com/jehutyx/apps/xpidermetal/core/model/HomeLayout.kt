package com.jehutyx.apps.xpidermetal.core.model

/** The buttons that are always in Home: only their order can change. */
enum class HomeAction { SURPRISE, SEARCH, EQUALIZER, SLEEP }

/** @param isAdvanced whether the simple mode leaves it out */
enum class HomeSection(val isAdvanced: Boolean = false) {
    /** The last song, and the last station or episode. */
    CONTINUE,
    VIS,
    MODES(isAdvanced = true),
    /** The last albums and songs that were added. */
    RECENT,
    /** Songs, albums and artists. */
    FAVORITES,
    /** What was never played, and what is always skipped. */
    REDISCOVER,
    TOTALS
}

/** The order that the user gave to Home, and what they hid of it. */
data class HomeLayout(
    val actions: List<HomeAction> = HomeAction.entries,
    val sections: List<HomeSection> = HomeSection.entries,
    val hidden: Set<HomeSection> = emptySet()
) {
    fun shown(mode: AppMode): List<HomeSection> = sections.filter { it !in hidden && (mode.isAdvanced || !it.isAdvanced) }

    fun withVisibility(section: HomeSection, isVisible: Boolean): HomeLayout =
        copy(hidden = if (isVisible) hidden - section else hidden + section)

    /**
     * Changes the order of the sections that [mode] shows. The others keep their place.
     */
    fun reordered(newOrder: List<HomeSection>, mode: AppMode): HomeLayout {
        val moved = newOrder.iterator()
        return copy(sections = sections.map { if (mode.isAdvanced || !it.isAdvanced) moved.next() else it })
    }

    /** As in `SEARCH,SURPRISE|VIS,-TOTALS`, where the dash marks what is hidden. */
    fun encode(): String = actions.joinToString(",") { it.name } + "|" +
        sections.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        /** Tolerates what no longer exists. What it doesn't mention is new, and goes where it comes by default. */
        fun decode(text: String): HomeLayout {
            val actions = text.substringBefore('|').split(',').mapNotNull { name -> HomeAction.entries.find { it.name == name.trim() } }
            val items = joined(text.substringAfter('|', "").split(',').map { it.trim() })
            val sections = items.mapNotNull { item -> HomeSection.entries.find { it.name == item.removePrefix("-") } }
            return HomeLayout(
                actions = complete(actions.distinct(), HomeAction.entries),
                sections = complete(sections.distinct(), HomeSection.entries),
                hidden = HomeSection.entries.filterTo(HashSet()) { "-${it.name}" in items }
            )
        }

        /** The sections until 1.0.103, in the order that they had, with the one that has each of them now. */
        private val OLD = linkedMapOf(
            "TOTALS" to HomeSection.TOTALS,
            "LAST_PLAYED" to HomeSection.CONTINUE,
            "VIS" to HomeSection.VIS,
            "MODES" to HomeSection.MODES,
            "BROADCAST" to HomeSection.CONTINUE,
            "RECENT_ALBUMS" to HomeSection.RECENT,
            "RECENTLY_ADDED" to HomeSection.RECENT,
            "NEVER_PLAYED" to HomeSection.REDISCOVER,
            "SKIPPED" to HomeSection.REDISCOVER,
            "FAVORITE_SONGS" to HomeSection.FAVORITES,
            "FAVORITE_ALBUMS" to HomeSection.FAVORITES,
            "FAVORITE_ARTISTS" to HomeSection.FAVORITES,
            // It is in the menu
            "TOOLS" to null
        )

        /**
         * [items] with the sections of now. One that has several of the old ones goes where the first of them was, and
         * is hidden only if all of them were.
         */
        private fun joined(items: List<String>): List<String> {
            val names = items.map { it.removePrefix("-") }
            if (names.none { name -> name in OLD && HomeSection.entries.none { it.name == name } }) return items
            val parts = items.groupBy { OLD[it.removePrefix("-")] }
            val places = names.mapNotNull { name -> OLD.keys.indexOf(name).takeIf { it >= 0 } }
            // Nobody had moved them: then they take the order of now
            val order = if (places == places.sorted()) HomeSection.entries.filter { it in parts } else names.mapNotNull(OLD::get).distinct()
            return order.map { section -> if (parts.getValue(section).all { it.startsWith("-") }) "-${section.name}" else section.name }
        }

        private fun <T> complete(known: List<T>, all: List<T>): List<T> {
            val order = known.toMutableList()
            all.forEachIndexed { index, item -> if (item !in order) order.add(index.coerceAtMost(order.size), item) }
            return order
        }
    }
}
