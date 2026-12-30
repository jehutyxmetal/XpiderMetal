package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.HomeAction
import com.jehutyx.apps.xpidermetal.core.model.HomeLayout
import com.jehutyx.apps.xpidermetal.core.model.HomeSection
import com.jehutyx.apps.xpidermetal.core.model.SurpriseEra
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.model.ageOn
import com.jehutyx.apps.xpidermetal.core.model.bornIn
import com.jehutyx.apps.xpidermetal.core.model.isBirthday
import com.jehutyx.apps.xpidermetal.core.util.BirthdaySongs
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.PlayTrait
import com.jehutyx.apps.xpidermetal.core.util.VisPlay
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import com.jehutyx.apps.xpidermetal.core.util.VisTrait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HomeAndVisTest {
    private fun track(id: Long, genre: String, artist: String = "A$id", year: Int = 2000, title: String = "T$id") = Track(
        id = id, contentUri = "content://$id", title = title, artist = artist, album = "Al", albumId = 1,
        albumArtUri = null, genre = genre, durationMs = 1000, trackNumber = 1, year = year, folderPath = "Music",
        fileName = "", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    @Test
    fun homeRemembersOrderAndWhatIsHidden() {
        val layout = HomeLayout(actions = HomeAction.entries.reversed()).withVisibility(HomeSection.TOTALS, false)
            .reordered(HomeSection.entries.reversed(), AppMode.ADVANCED)
        assertEquals(layout, HomeLayout.decode(layout.encode()))
        assertFalse(HomeSection.TOTALS in layout.shown(AppMode.ADVANCED))
        assertEquals(HomeLayout(), HomeLayout.decode(""))
    }

    @Test
    fun aNewSectionGoesToItsPlaceAndAnOldOneIsForgotten() {
        val layout = HomeLayout.decode("SEARCH,GONE|TOTALS,CONTINUE,-PODCASTS,FAVORITES")
        assertEquals(HomeAction.entries.size, layout.actions.size)
        assertEquals(HomeSection.entries.size, layout.sections.size)
        assertEquals(HomeSection.VIS, layout.sections[1])
        assertEquals(emptySet<HomeSection>(), layout.hidden)
    }

    @Test
    fun theOldSectionsKeepWhatTheUserDidWithThem() {
        val all = "TOTALS,LAST_PLAYED,VIS,MODES,BROADCAST,RECENT_ALBUMS,RECENTLY_ADDED,NEVER_PLAYED,SKIPPED,FAVORITE_SONGS,FAVORITE_ALBUMS,FAVORITE_ARTISTS,TOOLS"
        // Only hidden, never moved: the order of now
        val hidden = all.replace("NEVER_PLAYED,SKIPPED", "-NEVER_PLAYED,-SKIPPED").replace("FAVORITE_ALBUMS", "-FAVORITE_ALBUMS")
        assertEquals(HomeLayout(hidden = setOf(HomeSection.REDISCOVER)), HomeLayout.decode("|$hidden"))

        val moved = HomeLayout.decode("SLEEP|FAVORITE_ARTISTS,VIS,-TOOLS,-TOTALS,SKIPPED,LAST_PLAYED,MODES,BROADCAST,RECENTLY_ADDED,NEVER_PLAYED,FAVORITE_SONGS")
        assertEquals(
            listOf(HomeSection.FAVORITES, HomeSection.VIS, HomeSection.TOTALS, HomeSection.REDISCOVER, HomeSection.CONTINUE, HomeSection.MODES, HomeSection.RECENT),
            moved.sections
        )
        assertEquals(setOf(HomeSection.TOTALS), moved.hidden)
        assertEquals(moved, HomeLayout.decode(moved.encode()))
    }

    @Test
    fun theSimpleModeKeepsThePlaceOfWhatItDoesntShow() {
        val shown = HomeLayout().shown(AppMode.SIMPLE)
        assertFalse(HomeSection.MODES in shown)
        val layout = HomeLayout().reordered(shown.reversed(), AppMode.SIMPLE)
        assertEquals(shown.reversed(), layout.shown(AppMode.SIMPLE))
        assertEquals(HomeSection.MODES.ordinal, layout.sections.indexOf(HomeSection.MODES))
    }

    @Test
    fun birthdays() {
        val leap = LocalDate.of(1988, 2, 29)
        assertTrue(isBirthday(leap, LocalDate.of(2024, 2, 29)))
        assertTrue(isBirthday(leap, LocalDate.of(2025, 2, 28)))
        assertFalse(isBirthday(leap, LocalDate.of(2024, 2, 28)))
        assertFalse(isBirthday(leap, leap))
        assertEquals(37, ageOn(leap, LocalDate.of(2026, 2, 28)))
        assertTrue(1988 in SurpriseEra.bornIn(1988)!!.years!!)
        assertNull(SurpriseEra.bornIn(0))
    }

    @Test
    fun theBirthdayStartsWithTheSongsAboutIt() {
        val tracks = (1L..60L).map { track(it, "Rock") } + track(99, "Rock", title = "Las Mañanitas")
        val today = LocalDate.of(2026, 5, 4)
        val songs = BirthdaySongs.pick(tracks, setOf(7L), emptyMap(), LocalDate.of(1988, 5, 4), today)
        assertEquals(BirthdaySongs.SIZE, songs.size)
        assertEquals(99L, songs.first().id)
        assertTrue(songs.any { it.id == 7L })
        assertEquals(songs, BirthdaySongs.pick(tracks, setOf(7L), emptyMap(), LocalDate.of(1988, 5, 4), today))
        assertTrue(BirthdaySongs.pick(emptyList(), emptySet(), emptyMap(), today, today).isEmpty())
    }

    @Test
    fun theProfileFollowsTheSongs() {
        val doom = listOf(track(1, "Doom Metal", "Candle", 1986), track(2, "doom metal", "Candle", 1987), track(3, "Doom Metal", "Vitus", 1984))
        val sad = VisProfile.of(doom, emptyMap(), birthYear = 1970, thisYear = 2026)!!
        assertEquals(Mood.MELANCHOLY, sad.mood)
        assertEquals("Doom Metal", sad.topGenre)
        assertEquals("Candle", sad.topArtist)
        assertEquals(1980, sad.decade)
        assertEquals(true, sad.isOfYouth)
        assertEquals(0f, sad.traits[VisTrait.CURIOSITY]!!, 0.01f)
        assertTrue(sad.traits.values.all { it in 0f..1f })

        val mixed = listOf(track(1, "Thrash Metal"), track(2, "Ambient"), track(3, "Latin Pop"), track(4, "Power Metal"))
        val open = VisProfile.of(mixed, emptyMap(), birthYear = null, thisYear = 2026)!!
        assertEquals(1f, open.traits[VisTrait.CURIOSITY]!!, 0.01f)
        assertNull(open.isOfYouth)
        assertNull(open.topArtist)
    }

    @Test
    fun tooFewOrUnknownSongsHaveNoProfile() {
        assertNull(VisProfile.of(listOf(track(1, "Rock"), track(2, "Rock")), emptyMap(), null, 2026))
        assertNull(VisProfile.of((1L..5L).map { track(it, "") }, emptyMap(), null, 2026))
        assertNotNull(VisProfile.of((1L..3L).map { track(it, "Rock", year = 0) }, emptyMap(), null, 2026))
    }

    @Test
    fun theGamesAddToTheProfile() {
        assertNull(VisPlay.of(emptyList(), emptyList(), autoSolves = 0))

        val hard = GameRecordEntity(1, "HARD", score = 900, accuracy = 0.9f, bestCombo = 50, playedAtMs = 1)
        val onlySongs = VisPlay.of(listOf(hard, hard.copy(trackId = 2, accuracy = 0.7f)), emptyList(), autoSolves = 0)!!
        assertEquals(setOf(PlayTrait.PRECISION, PlayTrait.FOCUS, PlayTrait.DARING), onlySongs.traits.keys)
        assertEquals(0.8f, onlySongs.traits[PlayTrait.PRECISION]!!, 0.01f)
        assertEquals(0.5f, onlySongs.traits[PlayTrait.FOCUS]!!, 0.01f)
        assertEquals(PlayTrait.DARING, onlySongs.strongest)

        val easy = PuzzleRecordEntity(1, 3, "B", "A", timeMs = 60_000, moves = 70, playedAtMs = 1)
        val puzzles = VisPlay.of(emptyList(), listOf(easy), autoSolves = 3)!!
        assertEquals(0f, puzzles.traits[PlayTrait.DARING]!!, 0.01f)
        assertEquals(0.5f, puzzles.traits[PlayTrait.STRATEGY]!!, 0.01f)
        assertEquals(0.25f, puzzles.traits[PlayTrait.AUTONOMY]!!, 0.01f)

        // Only the app has solved them
        val helped = VisPlay.of(emptyList(), emptyList(), autoSolves = 2)!!
        assertEquals(mapOf(PlayTrait.AUTONOMY to 0f), helped.traits)
        assertNull(helped.strongest)
    }
}
