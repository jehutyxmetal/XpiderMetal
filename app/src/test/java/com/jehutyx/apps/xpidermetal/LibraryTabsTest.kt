package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LibraryTab
import com.jehutyx.apps.xpidermetal.core.model.LibraryTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LibraryTabsTest {
    @Test
    fun remembersOrderAndHiddenTabs() {
        val tabs = LibraryTabs().moved(LibraryTab.FOLDERS.ordinal, 0).withVisibility(LibraryTab.GENRES, false)
        assertEquals(LibraryTab.FOLDERS, tabs.visible.first())
        assertFalse(LibraryTab.GENRES in tabs.visible)
        assertEquals(tabs, LibraryTabs.decode(tabs.encode()))
    }

    @Test
    fun theLastVisibleTabCantBeHidden() {
        val tabs = LibraryTab.entries.fold(LibraryTabs()) { acc, tab -> acc.withVisibility(tab, false) }
        assertEquals(listOf(LibraryTab.HISTORY), tabs.visible)
    }

    @Test
    fun toleratesUnknownMissingAndRepeatedTabs() {
        val tabs = LibraryTabs.decode("PODCASTS,-ALBUMS,SONGS,SONGS")
        assertEquals(LibraryTab.entries.size, tabs.order.size)
        assertEquals(listOf(LibraryTab.ALBUMS, LibraryTab.SONGS, LibraryTab.VIS, LibraryTab.FAVORITES), tabs.order.take(4))
        assertEquals(setOf(LibraryTab.ALBUMS), tabs.hidden)
        assertEquals(LibraryTabs(), LibraryTabs.decode(""))
    }

    @Test
    fun onlyAnOldOrderThatTheUserChoseIsKept() {
        val old = "SONGS,ALBUMS,ARTISTS,GENRES,FOLDERS,PLAYLISTS,FAVORITES,HISTORY"
        assertEquals(LibraryTabs(), LibraryTabs.decodeOld(old))
        // Only with VIS, which came later
        assertEquals(old.replace("FAVORITES", "VIS,FAVORITES"), LibraryTabs.decode(old).encode())
        assertEquals(LibraryTab.HISTORY, LibraryTabs.decodeOld("HISTORY,SONGS").order.first())
    }
}
