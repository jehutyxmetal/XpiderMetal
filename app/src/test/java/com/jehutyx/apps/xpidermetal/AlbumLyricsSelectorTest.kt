package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.AlbumLyricsSelector
import com.jehutyx.apps.xpidermetal.data.lyrics.HeadlessWebScraperProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumLyricsSelectorTest {

    private val query = MetalQueryNormalizer.normalize("Left Hand Path", "Entombed", durationMs = 400_000L)

    private fun candidate(
        title: String = "Left Hand Path",
        artist: String = "Entombed",
        durationSec: Int? = 400,
        synced: String? = "[00:01.00]synced",
        plain: String? = null,
        verifiable: Boolean = true
    ) = LyricsCandidate(
        id = "$title:$artist:$durationSec",
        source = LyricsSourceType.LRCLIB,
        title = title,
        artist = artist,
        durationSec = durationSec,
        syncedLyrics = synced,
        plainLyrics = plain,
        isMatchVerifiable = verifiable
    )

    private fun select(vararg candidates: LyricsCandidate, syncedOnly: Boolean = false) =
        AlbumLyricsSelector.select(query, candidates.toList(), syncedOnly)

    @Test
    fun countsOnlyTheLyricsThatAreDifferent() {
        val found = listOf(
            candidate(), candidate(durationSec = 1), candidate(synced = null, plain = "other words"),
            candidate(synced = "[00:01.00]not of this song", title = "Drowned"), candidate(synced = "[00:01.00]who knows", verifiable = false)
        )
        assertEquals(2, AlbumLyricsSelector.countMatches(query, found))
    }

    @Test
    fun rejectsOtherSongsAndArtistsEvenIfSynced() {
        assertNull(select(candidate(title = "Drowned"), candidate(artist = "Napalm Death"), candidate(verifiable = false)))
    }

    @Test
    fun prefersPlainTextOfTheRightSongOverSyncedLyricsOfAnother() {
        val right = candidate(synced = null, plain = "right text")
        assertEquals("right text", select(candidate(title = "Drowned"), right)?.content)
        assertNull(select(right, syncedOnly = true))
    }

    @Test
    fun usesOnlyThePlainTextWhenTimestampsBelongToAnotherVersion() {
        val live = candidate(durationSec = 460, plain = "plain text")
        val chosen = select(live)
        assertEquals("plain text", chosen?.content)
        assertFalse(chosen!!.isSynced)
        assertEquals(400, select(candidate(durationSec = 410), candidate(durationSec = 400))?.candidate?.durationSec)
    }

    @Test
    fun matchesCommonSpellingVariantsButNotSimilarNames() {
        fun same(t1: String, a1: String, t2: String, a2: String) =
            MetalQueryNormalizer.isSameSong(MetalQueryNormalizer.normalize(t1, a1), t2, a2)

        assertTrue(same("Ace of Spades", "Motörhead", "ACE OF SPADES (Remastered)", "Motorhead"))
        assertTrue(same("Hate Me!", "The Haunted", "Hate Me", "Haunted"))
        assertTrue(same("Don't Cry", "Ozzy Osbourne", "Don’t Cry", "Ozzy Osbourne, Randy Rhoads"))
        assertTrue(same("The Boxer", "Simon & Garfunkel", "The Boxer", "Simon and Garfunkel"))
        assertTrue(same("Кукушка", "Кино", "Кукушка", "Кино"))
        assertFalse(same("Scum", "Death", "Scum", "Napalm Death"))
        assertFalse(same("Part I", "Death", "Part II", "Death"))
    }

    @Test
    fun checksTheArtistInDarkLyricsUrls() {
        val url = "http://www.darklyrics.com/lyrics/entombed/lefthandpath.html#1"
        assertTrue(HeadlessWebScraperProvider.isDarkLyricsPageOfArtist(url, "Entombed"))
        assertFalse(HeadlessWebScraperProvider.isDarkLyricsPageOfArtist(url, "Dismember"))
    }

    @Test
    fun prefersCompleteLyricsThatLastTheSameAmongThoseOfTheSong() {
        val whole = (1..6).joinToString("\n") { "[00:0$it.00]line $it" }
        val note = candidate(durationSec = 400, synced = "[00:01.00]instrumental")
        assertEquals(whole, select(note, candidate(durationSec = 404, synced = whole))?.content)
        assertEquals(400, select(candidate(durationSec = 404, synced = whole), candidate(durationSec = 400, synced = whole))?.candidate?.durationSec)
        // One without length goes after one that fits
        assertEquals(401, select(candidate(durationSec = null, synced = whole), candidate(durationSec = 401, synced = whole))?.candidate?.durationSec)
    }

    private fun lenient(vararg candidates: LyricsCandidate) = AlbumLyricsSelector.select(query, candidates.toList(), syncedOnly = false, isLenient = true)

    @Test
    fun usesTheWordsOfLyricsThatAreSyncedToAnotherVersion() {
        val found = select(candidate(durationSec = 250, synced = "[00:01.00]one\n[00:02.00]two"))
        assertEquals("one\ntwo", found?.content)
        assertEquals(false, found?.isSynced)
    }

    @Test
    fun aSingleSongAlsoTakesNamesThatAreAlmostTheSame() {
        val longer = candidate(title = "Left Hand Path Full Dynamic Range", synced = null, plain = "words")
        assertNull(select(longer))
        assertEquals("words", lenient(longer)?.content)
        // The same title and length, by somebody written in another way
        assertEquals("[00:01.00]synced", lenient(candidate(artist = "Entombed AD"))?.content)
        assertEquals("[00:01.00]synced", lenient(candidate(artist = "Nihilist"))?.content)
        assertNull(lenient(candidate(artist = "Nihilist", durationSec = 300)))
        assertNull(lenient(candidate(title = "Drowned"), candidate(title = "Path")))
    }

    @Test
    fun whatCanNotBeCheckedComesLast() {
        val unknown = candidate(synced = null, plain = "a\nb\nc\nd\ne", verifiable = false)
        assertNull(select(unknown))
        assertEquals("a\nb\nc\nd\ne", lenient(unknown)?.content)
        assertEquals("right", lenient(unknown, candidate(synced = null, plain = "right"))?.content)
    }
}
