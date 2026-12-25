package com.jehutyx.apps.xpidermetal.core.model

enum class LibraryTab {
    SONGS,
    VIS,
    FAVORITES,
    ALBUMS,
    ARTISTS,
    GENRES,
    FOLDERS,
    PLAYLISTS,
    HISTORY;

    /** Whether it can also be shown as covers. */
    val hasGrid: Boolean get() = this == ALBUMS || this == ARTISTS || this == FOLDERS
}

/** What the favorites are divided into. */
enum class FavoriteKind { SONGS, ALBUMS, ARTISTS }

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
        private const val OLD_DEFAULT = "SONGS,ALBUMS,ARTISTS,GENRES,FOLDERS,PLAYLISTS,FAVORITES,HISTORY"

        /** The old default order was saved even if the user didn't choose it, and it hid the favorites far away. */
        fun decodeOld(text: String): LibraryTabs = if (text == OLD_DEFAULT) LibraryTabs() else decode(text)

        /** Tolerates tabs that no longer exist, and puts the ones it doesn't mention at the end. VIS came later, and goes next to the favorites. */
        fun decode(text: String): LibraryTabs {
            val entries = text.split(',').mapNotNull { item ->
                val name = item.trim()
                LibraryTab.entries.find { it.name == name.removePrefix("-") }?.let { it to name.startsWith("-") }
            }.distinctBy { it.first }
            val known = entries.map { it.first }
            val order = if (LibraryTab.VIS in known || LibraryTab.FAVORITES !in known) known else {
                known.toMutableList().apply { add(indexOf(LibraryTab.FAVORITES), LibraryTab.VIS) }
            }
            val hidden = entries.filter { it.second }.map { it.first }.toSet()
            val tabs = LibraryTabs(order + (LibraryTab.entries - order.toSet()), hidden)
            return if (tabs.visible.isEmpty()) tabs.copy(hidden = emptySet()) else tabs
        }
    }
}
