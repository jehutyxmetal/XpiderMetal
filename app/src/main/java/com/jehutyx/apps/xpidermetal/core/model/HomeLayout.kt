package com.jehutyx.apps.xpidermetal.core.model

/** The buttons that are always in Home: only their order can change. */
enum class HomeAction { SURPRISE, SEARCH, EQUALIZER, SLEEP }

/** @param isAdvanced whether the simple mode leaves it out */
enum class HomeSection(val isAdvanced: Boolean = false) {
    TOTALS,
    LAST_PLAYED,
    VIS,
    MODES(isAdvanced = true),
    RECENT_ALBUMS,
    RECENTLY_ADDED,
    NEVER_PLAYED,
    SKIPPED,
    FAVORITE_SONGS,
    FAVORITE_ALBUMS,
    FAVORITE_ARTISTS,
    TOOLS(isAdvanced = true)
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
            val items = text.substringAfter('|', "").split(',').map { it.trim() }
            val sections = items.mapNotNull { item -> HomeSection.entries.find { it.name == item.removePrefix("-") } }
            return HomeLayout(
                actions = complete(actions.distinct(), HomeAction.entries),
                sections = complete(sections.distinct(), HomeSection.entries),
                hidden = HomeSection.entries.filterTo(HashSet()) { "-${it.name}" in items }
            )
        }

        private fun <T> complete(known: List<T>, all: List<T>): List<T> {
            val order = known.toMutableList()
            all.forEachIndexed { index, item -> if (item !in order) order.add(index.coerceAtMost(order.size), item) }
            return order
        }
    }
}
