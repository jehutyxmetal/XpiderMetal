package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetalQueryNormalizerTest {

    @Test
    fun cleansMetalRemasterBonusTrackAndPrefixTags() {
        val q = MetalQueryNormalizer.normalize(
            title = "01 - Master of Puppets (Remastered 2017) [Bonus Track]",
            artist = "Motörhead feat. Guest",
            album = "Overkill (40th Anniversary Deluxe Edition)",
            durationMs = 515_000L
        )
        assertEquals("Master of Puppets", q.cleanTitle)
        assertEquals("Motörhead", q.cleanArtist)
        assertEquals("Motorhead", q.asciiArtist)
        assertEquals("Overkill", q.cleanAlbum)
        assertEquals(515, q.durationSec)
    }

    @Test
    fun foldsNordicAndEuropeanMetalDiacritics() {
        assertEquals("Motley Crue", MetalQueryNormalizer.foldDiacritics("Mötley Crüe"))
        assertEquals("Ulver - Nattens Madrigal", MetalQueryNormalizer.foldDiacritics("Ulver - Nattens Madrigal"))
        assertEquals("Behemoth - O Father O Satan O Sun", MetalQueryNormalizer.foldDiacritics("Behemoth - Ø Father Ø Satan Ø Sun"))
        assertEquals("Aether", MetalQueryNormalizer.foldDiacritics("Æther"))
    }

    @Test
    fun enforcesDurationToleranceAndRanksSyncedHigher() {
        val q = MetalQueryNormalizer.normalize("Transilvanian Hunger", "Darkthrone", durationMs = 369_000L)
        assertTrue(MetalQueryNormalizer.isWithinDurationTolerance(369, 372, 5))
        assertFalse(MetalQueryNormalizer.isWithinDurationTolerance(369, 395, 5))

        val syncedExact = MetalQueryNormalizer.scoreCandidate(q, "Transilvanian Hunger", "Darkthrone", 370, isSynced = true)
        val plainExact = MetalQueryNormalizer.scoreCandidate(q, "Transilvanian Hunger", "Darkthrone", 370, isSynced = false)
        val wrongDuration = MetalQueryNormalizer.scoreCandidate(q, "Transilvanian Hunger", "Darkthrone", 210, isSynced = true)

        assertTrue(syncedExact > plainExact)
        assertTrue(syncedExact > wrongDuration)
    }

    @Test
    fun keepsNamesThatContainFtInsideAWord() {
        for (name in listOf("Left Hand Path", "Daft Punk", "Soft Machine", "Defeat of Sanity")) {
            assertEquals(name, MetalQueryNormalizer.cleanTrackTitle(name))
            assertEquals(name, MetalQueryNormalizer.cleanArtistName(name))
        }
    }

    @Test
    fun stillRemovesFeaturedArtists() {
        for (raw in listOf("Song feat. X", "Song ft. X", "Song ft X", "Song (feat. X)", "Song(ft. X)", "Song [featuring X]")) {
            assertEquals(raw, "Song", MetalQueryNormalizer.cleanTrackTitle(raw))
        }
        assertEquals("Daft Punk", MetalQueryNormalizer.cleanArtistName("Daft Punk feat. Pharrell"))
    }
}
