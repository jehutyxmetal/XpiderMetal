package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.glyph.DieRoll
import com.jehutyx.apps.xpidermetal.glyph.GlyphPictures
import com.jehutyx.apps.xpidermetal.glyph.GlyphPictures.SIZE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphPicturesTest {
    private fun IntArray.at(x: Int, y: Int) = this[y * SIZE + x]

    private val half = IntArray(100 * 100) { if (it % 100 < 50) 0xFF404040.toInt() else 0xFF808080.toInt() }

    @Test
    fun theMatrixHasTheLightsOfThePhone3() {
        val rows = (0 until SIZE).map { y -> (0 until SIZE).count { x -> GlyphPictures.hasLight(x, y) } }
        assertEquals(listOf(7, 11, 15, 17, 19, 21, 21, 23, 23, 25, 25, 25, 25), rows.take(13))
        assertEquals(rows, rows.reversed())
        assertEquals(489, rows.sum())
    }

    @Test
    fun everyPictureFitsInTheMatrix() {
        val cover = GlyphPictures.cover(half, 100, 100)
        val pictures = (1..6).map { GlyphPictures.die(it, 33f) } + (0L..8_000L step 90).map { DieRoll.at(it, 3) } +
            listOf(0, 1, 2, 5, 500).flatMap { songs -> (0L..30_000L step 700).map { GlyphPictures.vis(songs, it) } } +
            listOf(cover, GlyphPictures.paused(cover), GlyphPictures.cross(), GlyphPictures.ring(cover, 0.5f))
        for (picture in pictures) {
            assertEquals(SIZE * SIZE, picture.size)
            picture.forEachIndexed { index, light ->
                assertTrue(light in 0..255)
                if (!GlyphPictures.hasLight(index % SIZE, index / SIZE)) assertEquals(0, light)
            }
        }
    }

    @Test
    fun theDieEndsStraightOnTheFaceThatCameUp() {
        for (face in 1..6) {
            assertArrayEquals(GlyphPictures.die(face, 720f), DieRoll.at(DieRoll.LENGTH_MS, face))
            assertArrayEquals(GlyphPictures.die(face, 0f), DieRoll.resting(0, face))
        }
        assertEquals(255, GlyphPictures.die(1, 0f).at(12, 12))
        assertEquals(0, GlyphPictures.die(2, 0f).at(12, 12))
    }

    @Test
    fun aDullCoverUsesAllTheLight() {
        val cover = GlyphPictures.cover(half, 100, 100)
        assertEquals(0, cover.at(5, 12))
        assertEquals(255, cover.at(20, 12))
    }

    @Test
    fun aCoverCanBeOfOneColorOrTinyOrWide() {
        assertEquals(0, GlyphPictures.cover(IntArray(900) { 0xFF000000.toInt() }, 30, 30).max())
        assertEquals(255, GlyphPictures.cover(IntArray(900) { -1 }, 30, 30).at(12, 12))
        assertEquals(255, GlyphPictures.cover(intArrayOf(-1), 1, 1).at(12, 12))
        // The middle part of it
        val wide = IntArray(300 * 100) { if (it % 300 in 100 until 200) -1 else 0xFF000000.toInt() }
        assertEquals(255, GlyphPictures.cover(wide, 300, 100).at(0, 12))
    }

    @Test
    fun eachVeryImportantSongIsOneLight() {
        fun lights(songs: Int) = GlyphPictures.vis(songs, 0).sum()
        assertTrue(lights(0) < lights(1) && lights(1) < lights(2) && lights(4) < lights(9))
        // No more fit
        assertEquals(lights(40), lights(400))
    }
}
