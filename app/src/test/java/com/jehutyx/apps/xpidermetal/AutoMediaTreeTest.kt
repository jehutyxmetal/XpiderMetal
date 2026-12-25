package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.player.AutoMediaTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoMediaTreeTest {
    @Test
    fun aListedSongKnowsItsList() {
        val id = AutoMediaTree.listedTrackId(-12, "artist:Foo@Bar:Baz")
        assertEquals(-12L, AutoMediaTree.extractTrackId(id))
        assertEquals("artist:Foo@Bar:Baz", AutoMediaTree.extractListId(id))
    }

    @Test
    fun aSongOfTheQueueHasNoList() {
        assertEquals(7L, AutoMediaTree.extractTrackId("track:7"))
        assertNull(AutoMediaTree.extractListId("track:7"))
        assertNull(AutoMediaTree.extractListId("artist:Foo@Bar"))
    }
}
