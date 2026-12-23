package com.xpidermetal.app.core.model

enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    GENRES,
    FOLDERS,
    PLAYLISTS,
    FAVORITES,
    HISTORY
}

/** The order the user gave to the library tabs, and the ones they hid. At least one stays visible. */
data class LibraryTabs(
    val order: List<LibraryTab> = LibraryTab.entries,
    val hidden: Set<LibraryTab> = emptySet()
) {
    val visible: List<LibraryTab> get() = order.filter { it !in hidden }

    fun moved(from: Int, to: Int): LibraryTabs {
        if (from !in order.indices || to !in order.indices) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun canHide(tab: LibraryTab): Boolean = visible.any { it != tab }

    fun withVisibility(tab: LibraryTab, isVisible: Boolean): LibraryTabs = when {
        isVisible -> copy(hidden = hidden - tab)
        canHide(tab) -> copy(hidden = hidden + tab)
        else -> this
    }

    /** As in `SONGS,-ALBUMS`, where the dash marks the hidden ones. */
    fun encode(): String = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        /** Tolerates tabs that no longer exist, and puts the ones it doesn't mention at the end. */
        fun decode(text: String): LibraryTabs {
            val entries = text.split(',').mapNotNull { item ->
                val name = item.trim()
                LibraryTab.entries.find { it.name == name.removePrefix("-") }?.let { it to name.startsWith("-") }
            }.distinctBy { it.first }
            val order = entries.map { it.first }
            val hidden = entries.filter { it.second }.map { it.first }.toSet()
            val tabs = LibraryTabs(order + (LibraryTab.entries - order.toSet()), hidden)
            return if (tabs.visible.isEmpty()) tabs.copy(hidden = emptySet()) else tabs
        }
    }
}
