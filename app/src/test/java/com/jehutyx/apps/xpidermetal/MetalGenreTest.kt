package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.MetalGenre
import org.junit.Assert.assertEquals
import org.junit.Test

class MetalGenreTest {
    @Test
    fun `metal in all its names`() {
        listOf("Heavy Metal", "Black/Death", "Doom", "Grindcore", "Metalcore", "Rock; Thrash Metal", "NWOBHM", "Death").forEach {
            assertEquals(it, true, MetalGenre.mayBeMetal(listOf(it)))
        }
    }

    @Test
    fun `other music`() {
        listOf("Pop", "Hip-Hop/Rap", "Classical", "Rock", "Salsa", "Black Music").forEach {
            assertEquals(it, false, MetalGenre.mayBeMetal(listOf(it)))
        }
    }

    @Test
    fun `a genre that says nothing leaves the doubt`() {
        listOf("", "Other", "(9)", "No genre", "Sin género", "<unknown>").forEach { assertEquals(it, true, MetalGenre.mayBeMetal(listOf(it))) }
    }

    @Test
    fun `one song of metal is enough`() = assertEquals(true, MetalGenre.mayBeMetal(listOf("Rock", "Doom Metal")))
}
