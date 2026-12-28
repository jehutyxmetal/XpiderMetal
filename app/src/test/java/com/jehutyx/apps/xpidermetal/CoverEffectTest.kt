package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import com.jehutyx.apps.xpidermetal.data.tags.CoverVersions
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverEffectTest {
    private val width = 90
    private val height = 60
    private val picture = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        (0xFF shl 24) or (x * 255 / width shl 16) or (y * 255 / height shl 8) or ((x + y) * 7 and 0xFF)
    }

    @Test
    fun everyEffectChangesTheWholePictureWithoutTouchingTheOriginal() {
        val before = picture.copyOf()
        for (effect in CoverEffect.entries) {
            val result = effect.apply(picture, width, height)
            assertEquals(effect.name, picture.size, result.size)
            assertFalse(effect.name, result.contentEquals(picture))
            assertTrue("${effect.name} is opaque", result.all { it ushr 24 == 0xFF })
            assertArrayEquals(effect.name, before, picture)
            assertArrayEquals("${effect.name} is always the same", result, effect.apply(picture, width, height))
        }
    }

    @Test
    fun worksWithTheSmallestPictures() {
        for (effect in CoverEffect.entries) {
            assertEquals(1, effect.apply(intArrayOf(-1), 1, 1).size)
            assertEquals(3, effect.apply(intArrayOf(-1, 0, -1), 3, 1).size)
        }
    }

    @Test
    fun theNegativeTwiceIsTheOriginal() {
        val twice = CoverEffect.NEGATIVE.apply(CoverEffect.NEGATIVE.apply(picture, width, height), width, height)
        assertArrayEquals(picture, twice)
    }

    @Test
    fun onlyTheCoverThatChangedGetsAnotherAddress() {
        val address = "content://media/external/audio/albumart/987001"
        assertEquals(address, CoverVersions.addressOf(address, 987001))
        CoverVersions.changed(listOf(987001L, 987001L))
        val first = CoverVersions.addressOf(address, 987001)
        assertEquals("$address?v=1", first)
        CoverVersions.changed(listOf(987001L))
        assertNotEquals(first, CoverVersions.addressOf(address, 987001))
        assertEquals("content://media/external/audio/albumart/987002", CoverVersions.addressOf("content://media/external/audio/albumart/987002", 987002))
        assertEquals("https://server/cover", CoverVersions.addressOf("https://server/cover", 987001))
        assertNull(CoverVersions.addressOf(null, 987001))
    }
}
