package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.band.AudioDbBandSource
import com.jehutyx.apps.xpidermetal.data.band.BandLookup
import com.jehutyx.apps.xpidermetal.data.band.BandOption
import com.jehutyx.apps.xpidermetal.data.band.BandcampBandSource
import com.jehutyx.apps.xpidermetal.data.band.BandcampLinks
import com.jehutyx.apps.xpidermetal.data.band.BandcampPrice
import com.jehutyx.apps.xpidermetal.data.band.BandcampRelease
import com.jehutyx.apps.xpidermetal.data.band.MusicBrainzSource
import com.jehutyx.apps.xpidermetal.data.band.matchOf
import com.jehutyx.apps.xpidermetal.data.band.BandMediaSource
import com.jehutyx.apps.xpidermetal.data.band.AlbumTrack
import com.jehutyx.apps.xpidermetal.data.band.BandMember
import com.jehutyx.apps.xpidermetal.data.band.MemberBand
import com.jehutyx.apps.xpidermetal.data.band.MemberBandGroup
import com.jehutyx.apps.xpidermetal.data.band.BandRelease
import com.jehutyx.apps.xpidermetal.data.band.MetalArchivesBandSource
import com.jehutyx.apps.xpidermetal.data.band.WikipediaArticle
import com.jehutyx.apps.xpidermetal.data.band.WikipediaBandSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class BandInfoSourcesTest {

    private fun page(index: Int, title: String, description: String, extract: String) =
        """{"index":$index,"title":"$title","description":"$description","extract":"$extract","fullurl":"https://x/$index"}"""

    private fun pick(artist: String, album: String, vararg pages: String) =
        WikipediaBandSource.matches("""{"query":{"pages":[${pages.joinToString(",")}]}}""", artist, album)!!

    private fun titleOf(result: List<WikipediaArticle>) = result.first().title

    @Test
    fun wikipediaSkipsGenresFilmsAndAlbums() {
        val result = pick(
            "Ghost", "",
            page(1, "Ghost", "película de 1990", "Ghost es una película con banda sonora de Maurice Jarre"),
            page(2, "Ghost (álbum)", "álbum de una banda", "Ghost es un álbum"),
            page(3, "Ghost Rider", "banda", "Otra banda"),
            page(4, "Ghost (banda)", "banda sueca de rock", "Ghost es una banda sueca")
        )
        assertEquals("Ghost (banda)", titleOf(result))
    }

    @Test
    fun wikipediaPrefersTheBandThatMadeTheAlbum() {
        val protoPunk = page(1, "Death (proto-punk band)", "American band", "Death recorded For the Whole World to See")
        val metal = page(2, "Death (metal band)", "American band", "Death was a death metal band")
        assertEquals("Death (metal band)", titleOf(pick("Death", "Human", protoPunk, metal)))
        assertEquals(
            "Death (proto-punk band)",
            titleOf(pick("Death", "...For the Whole World to See", page(1, "Death (proto-punk band)", "American band",
                "Death recorded ...For the Whole World to See"), metal))
        )
    }

    @Test
    fun wikipediaWithoutResultsIsNotFound() {
        assertEquals(emptyList<Any>(), WikipediaBandSource.matches("""{"batchcomplete":true}""", "X", ""))
        assertEquals(emptyList<Any>(), pick("Opeth", "", page(1, "Heritage", "álbum de Opeth", "Heritage")))
    }

    @Test
    fun metalArchivesSearchReadsTheLink() {
        val body = """{"aaData":[
            ["<a href=\"https://www.metal-archives.com/bands/Opeth/38\">Opeth</a> (a.k.a. Opet) <!-- 11.7 -->","Rock","Sweden"],
            ["<a href=\"https://other.example/bands/Opeth/1\">Opeth</a>","",""]
        ]}"""
        val refs = MetalArchivesBandSource.parseSearch(body)
        assertEquals(1, refs.size)
        assertEquals(38L, refs[0].id)
        assertEquals("Opeth", refs[0].name)
        assertEquals("Sweden", refs[0].country)
    }

    @Test
    fun metalArchivesFindsTheBandByItsAlbum() {
        fun row(band: String, id: Int, album: String) =
            """["<a href=\"https://www.metal-archives.com/bands/B/$id\">$band</a>","<a href=\"#\">$album</a>","Full-length"]"""
        val body = """{"aaData":[${row("Death Chemist", 1, "Human")},${row("Death", 2, "Human Waste")},${row("Death", 3, "Human")}]}"""
        assertEquals(3L, MetalArchivesBandSource.parseBandOfAlbum(body, "Death", "Human (Remastered)"))
        assertNull(MetalArchivesBandSource.parseBandOfAlbum(body, "Death", "Symbolic"))
    }

    @Test
    fun metalArchivesPageAndDiscography() {
        val ref = MetalArchivesBandSource.parseSearch(
            """{"aaData":[["<a href=\"https://www.metal-archives.com/bands/B/7\">B</a>","Doom","Chile"]]}"""
        ).single()
        val html = """
            <div id="band_stats"><dl><dt>Location:</dt><dd>Santiago</dd><dt>Status:</dt><dd>Active</dd></dl>
            <dl><dt>Themes:</dt><dd>N/A</dd><dt>Last label:</dt><dd><a href="#">Label</a></dd></dl></div>
            <div id="band_tab_members_current"><table>
            <tr class="lineupRow"><td><a href="#">Ana</a></td><td>Bass&nbsp;(2001-present)</td></tr>
            <tr class="lineupBandsRow"><td colspan="2">See also: <a href="#">Other</a></td></tr></table></div>
            <div id="band_tab_members_past"><table><tr class="lineupRow"><td><a href="#">Ex</a></td><td>Drums</td></tr></table></div>
        """
        val releases = MetalArchivesBandSource.parseReleases(
            """<table class="display discog"><tbody><tr><td><a href="#">First</a></td><td>Full-length</td><td>2003</td><td></td></tr>
               <tr><td colspan="4">Nothing entered yet.</td></tr></tbody></table>"""
        )
        val band = MetalArchivesBandSource.parseBand(html, ref, releases)
        assertEquals("Santiago", band.location)
        assertEquals("Label", band.label)
        assertNull(band.themes)
        assertEquals(listOf(BandMember("Ana", "Bass (2001-present)")), band.lineup)
        assertEquals(listOf(BandRelease("First", "Full-length", "2003")), band.releases)
    }

    @Test
    fun metalArchivesBandsOfAMember() {
        fun item(name: String, role: String) =
            """<div class="member_in_band"><h3 class="member_in_band_name">$name</h3><p class="member_in_band_role"><strong>$role</strong>
               (2001-present)</p><table><tr><td><a href="#">Album</a></td></tr></table></div>"""
        fun link(name: String, id: Int) = """<a href="https://www.metal-archives.com/bands/$name/$id#band_tab_members">$name</a>"""
        val html = """<div id="artist_tab_active">${item(link("Main", 1), "Bass")}${item("Solo project", "All")}</div>
            <div id="artist_tab_past">${item(link("Old", 2), "Drums")}</div>
            <div id="artist_tab_misc">${item(link("Produced", 3), "Producer")}</div>"""
        assertEquals(
            listOf(
                MemberBand("Solo project", "All (2001-present)", MemberBandGroup.ACTIVE, null),
                MemberBand("Old", "Drums (2001-present)", MemberBandGroup.PAST, "https://www.metal-archives.com/bands/Old/2")
            ),
            MetalArchivesBandSource.parseMember(html, except = 1).bands
        )
    }

    @Test
    fun metalArchivesAlbum() {
        val album = MetalArchivesBandSource.parseAlbum(
            """<h2 class="band_name"><a href="#">Band</a></h2><a id="cover" href="https://www.metal-archives.com/images/5/3/8/538.jpg?1"></a>
            <div id="album_info"><dl><dt>Type:</dt><dd>Full-length</dd><dt>Release date:</dt><dd>1983</dd></dl></div>
            <table class="table_lyrics"><tr class="sideRow"><td colspan="4">Side A</td></tr>
            <tr class="even"><td><a name="1"> </a>1.</td><td>First</td><td>04:17</td><td>&nbsp;</td></tr>
            <tr id="song1" class="displayNone"><td>&nbsp;</td><td colspan="3">(loading lyrics...)</td></tr>
            <tr><td colspan="2">&nbsp;</td><td><strong>50:50</strong></td><td>&nbsp;</td></tr></table>
            <div id="album_members_lineup"><table><tr class="lineupRow">
            <td><a href="https://www.metal-archives.com/artists/Ana/175">Ana</a></td><td>Bass</td></tr></table></div>"""
        )
        assertEquals("Band", album.artist)
        assertEquals("https://www.metal-archives.com/images/5/3/8/538.jpg?1", album.coverUrl)
        assertEquals("Full-length" to "1983", album.type to album.releaseDate)
        assertEquals("50:50", album.length)
        assertEquals(listOf(AlbumTrack("1", "First", "04:17", "Side A")), album.tracks)
        assertEquals("https://www.metal-archives.com/images/1/7/5/175_artist.jpg", album.lineup.single().photoUrls.first())
    }

    @Test
    fun metalArchivesImagesUseTheFirstFourDigits() {
        fun first(id: String) = MetalArchivesBandSource.imageUrls("https://www.metal-archives.com/albums/B/A/$id").first()
        assertEquals("https://www.metal-archives.com/images/9/9.jpg", first("9"))
        assertEquals("https://www.metal-archives.com/images/3/5/4/0/3540438023.jpg", first("3540438023"))
        assertEquals(emptyList<String>(), MetalArchivesBandSource.imageUrls(null))
    }

    @Test
    fun metalArchivesSimilarBands() {
        val html = """<table id="artist_list"><tbody>
            <tr id="recRow_1"><td><a href="#">Enslaved</a></td><td>Norway</td><td>Viking</td><td>9</td></tr>
            <tr id="recRow_2"><td><a href="#">In Mourning</a></td><td>Sweden</td><td>Doom</td><td>3</td></tr>
            <tr><td colspan="5" id="show_more">(<a href="#">show top 20 only</a>)</td></tr></tbody></table>"""
        assertEquals(listOf("Enslaved", "In Mourning"), MetalArchivesBandSource.parseSimilar(html))
    }

    @Test
    fun audioDbPrefersTheLanguageOfTheAppAndRepairsTheText() {
        val body = """{"artists":[{"idArtist":"1","strArtist":"Opeth","strBiography":"Mikael Ã…kerfeldt","strBiographyES":"Banda",
            "intFormedYear":"1990","strWebsite":"www.opeth.com","strArtistThumb":"https://x/1.jpg","strArtistFanart":null}]}"""
        fun find(artist: String, language: String) = AudioDbBandSource.parseArtists(body, artist, language)
        val english = find("opeth", "en").single()
        assertEquals("Mikael Åkerfeldt", english.biography)
        assertEquals("https://www.opeth.com", english.website)
        assertEquals(listOf("https://x/1.jpg"), english.photos.map { it.imageUrl })
        assertEquals("es" to "Banda", find("Opeth", "es").single().let { it.language to it.biography })
        assertEquals(emptyList<Any>(), find("Death", "en"))
        assertEquals(emptyList<Any>(), AudioDbBandSource.parseArtists("""{"artists":null}""", "X", "en"))
    }

    @Test
    fun videosAreOfThisBandAndCanBeWatched() {
        val linked = AudioDbBandSource.parseVideos(
            """{"mvids":[{"strTrack":"Conjuration","strMusicVid":"http://www.youtube.com/watch?v=AY5LRReFYus"},{"strTrack":"X","strMusicVid":""}]}"""
        )
        assertEquals(listOf("https://www.youtube.com/watch?v=AY5LRReFYus"), linked.map { it.watchUrl })
        assertEquals(emptyList<Any>(), AudioDbBandSource.parseVideos("""{"mvids":null}"""))
        val listed = BandMediaSource.parseVideos(
            """{"results":[{"artistName":"Opeth","trackName":"Harvest","artworkUrl100":"https://a/100x100bb.jpg"},
                {"artistName":"Opeth","trackName":"HARVEST"},{"artistName":"Soen","trackName":"Lotus"}]}""", "Opeth"
        )
        assertEquals(listOf("Harvest"), listed.map { it.title })
        assertEquals("https://a/480x480bb.jpg", listed[0].thumbnailUrl)
        assertEquals("https://www.youtube.com/results?search_query=Opeth%20Harvest", listed[0].watchUrl)
    }

    @Test
    fun photosHaveTheirAuthorAndLicense() {
        assertEquals("Opeth", BandMediaSource.parseCategory(
            """{"claims":{"P373":[{"mainsnak":{"datavalue":{"value":"Opeth","type":"string"}}}]}}"""))
        // Without the property it is an empty list instead of an object
        assertNull(BandMediaSource.parseCategory("""{"claims":[]}"""))
        val photo = BandMediaSource.parsePhotos(
            """{"query":{"pages":[{"index":1,"imageinfo":[{"thumburl":"https://t","descriptionurl":"https://d",
                "extmetadata":{"Artist":{"value":"<a href=\"#\">Ana</a>"},"LicenseShortName":{"value":"CC BY 2.0"}}}]}]}}"""
        ).single()
        assertEquals("Ana · CC BY 2.0 · Wikimedia Commons", photo.credit)
        assertEquals(emptyList<Any>(), BandMediaSource.parsePhotos("""{"batchcomplete":true}"""))
    }

    @Test
    fun deezerArtistHasTheSameName() {
        assertEquals("2", BandMediaSource.parseDeezerId("""{"data":[{"id":1,"name":"Death Angel"},{"id":2,"name":"Death"}]}""", "Death"))
        assertNull(BandMediaSource.parseDeezerId("""{"data":[]}""", "Death"))
        assertEquals(emptyList<String>(), BandMediaSource.parseNames("""{"error":{"code":4}}"""))
    }

    @Test
    fun namesAndAlbumsAreComparedLoosely() {
        assertTrue(MetalQueryNormalizer.isSameArtistName("Motörhead", "motorhead"))
        assertTrue(MetalQueryNormalizer.isSameArtistName("The Haunted", "Haunted"))
        assertFalse(MetalQueryNormalizer.isSameArtistName("Death", "Death Angel"))
        assertTrue(MetalQueryNormalizer.isSameAlbum("Human (Remastered)", "Human"))
        assertFalse(MetalQueryNormalizer.isSameAlbum("", ""))
    }

    @Test
    fun readsTheBandsAndThePageOfBandcamp() {
        val found = BandcampBandSource.parseSearch(
            """{"auto":{"results":[
            {"type":"b","name":"Band","item_url_root":"https://band.bandcamp.com","location":"Oslo","is_label":false,"tag_names":["Metal","Doom"],"img":"https://x/1.jpg"},
            {"type":"b","name":"Records","item_url_root":"https://r.bandcamp.com","is_label":true},
            {"type":"b","name":"Odd","item_url_root":"javascript:x","is_label":false,"tag_names":null}]}}"""
        )
        val ref = found.single()
        assertEquals(listOf("Metal", "Doom"), ref.tags)
        val band = BandcampBandSource.parsePage(
            """<div data-band='{"header_desktop":{"image":{"https_url":"https://x/logo.png"}}}'></div>
            <p id="bio-text">One.<br>Two <span class="peekaboo-text">three</span><span class="peekaboo-link">...more</span></p>
            <ol><li class="music-grid-item"><a href="/album/a"><img src="/img/0.gif" data-original="https://x/a.jpg">
            <p class="title"> First <span class="artist-override">Other</span></p></a></li></ol>""",
            ref
        )
        assertEquals("https://x/logo.png", band.logoUrl)
        assertEquals("One.\nTwo three", band.biography)
        assertEquals(BandcampRelease("First", "https://x/a.jpg", "https://band.bandcamp.com/album/a"), band.releases.single())
        assertEquals(null, BandcampBandSource.parsePage("<html></html>", ref).logoUrl)
        assertTrue(BandcampBandSource.sharesGenre(ref.tags, "Black Metal"))
        assertFalse(BandcampBandSource.sharesGenre(listOf("hip-hop"), "Black Metal"))
    }

    @Test
    fun readsAnAlbumOfBandcamp() {
        fun page(data: String) = BandcampBandSource.parseAlbum("""<script type="application/ld+json">$data</script>""")
        val album = page(
            """{"@id":"https://b/album/a","name":"First","byArtist":{"name":"Band"},"image":"https://x/a.jpg","datePublished":"16 Oct 2015 00:00:00 GMT",
            "creditText":"Ana: bass","albumRelease":[{"@id":"https://b/album/a#p1","offers":{"price":25,"priceCurrency":"USD"},"musicReleaseFormat":"VinylFormat"},
            {"@id":"https://b/album/a","offers":{"price":7.5,"priceCurrency":"EUR"},"musicReleaseFormat":"DigitalFormat"}],
            "track":{"itemListElement":[{"position":1,"item":{"name":"One","duration":"P00H04M07S"}},
            {"position":2,"item":{"name":"Two","duration":"P01H02M03S"}},{"position":3,"item":{"name":"Soon","duration":"P00H00M00S"}}]}}"""
        )
        assertEquals("Band", album.artist)
        assertEquals(LocalDate.of(2015, 10, 16), album.releaseDate)
        assertEquals(BandcampPrice(BigDecimal("7.5"), "EUR"), album.price)
        assertEquals("Ana: bass", album.credits)
        assertEquals(listOf("4:07", "1:02:03", ""), album.tracks.map { it.length })
        val bare = page("""{"name":"Song"}""")
        assertNull(bare.price)
        assertEquals(emptyList<Any>(), bare.tracks)
    }

    @Test
    fun musicBrainzTellsApartTheBandsByTheirAlbum() {
        fun group(title: String, artist: String, id: String) = """{"title":"$title","artist-credit":[{"artist":{"id":"$id","name":"$artist"}}]}"""
        val body = """{"release-groups":[${group("Human", "Death Angel", "1")},${group("Human Waste", "Death", "2")},${group("Human", "Death", "3")}]}"""
        assertEquals("3", MusicBrainzSource.parseArtistId(body, "Death", "Human (Remastered)"))
        assertNull(MusicBrainzSource.parseArtistId(body, "Death", "Symbolic"))
    }

    @Test
    fun musicBrainzLinksToBandcamp() {
        fun link(type: String, url: String, ended: Boolean = false) = """{"type":"$type","ended":$ended,"url":{"resource":"$url"}}"""
        fun find(vararg links: String) = MusicBrainzSource.parseBandcampPage("""{"relations":[${links.joinToString(",")}]}""")
        assertEquals(
            "https://band.bandcamp.com",
            find(link("lyrics", "https://x.com/"), link("bandcamp", "https://old.bandcamp.com/", ended = true), link("bandcamp", "https://band.bandcamp.com/"))
        )
        assertNull(find(link("bandcamp", "https://label.bandcamp.com/album/a")))
        assertNull(find(link("bandcamp", "https://bandcamp.com.example/")))
    }

    @Test
    fun theLinkOfABandIsKeptForAWhile() {
        val day = 24 * 60 * 60 * 1000L
        assertEquals("https://b", BandcampLinks.decode("0 https://b", 30 * day))
        assertNull(BandcampLinks.decode("0 https://b", 91 * day))
        assertEquals("", BandcampLinks.decode("0 ", day))
        assertNull(BandcampLinks.decode("0 ", 30 * day))
        assertNull(BandcampLinks.decode(null, 0))
    }

    @Test
    fun theChoiceOfTheUserComesFirst() {
        fun match(chosen: String?) = matchOf(listOf("a", "b"), chosen, { it }) { BandOption(it, it, "") }
        assertEquals(BandLookup.Found("a"), match(null).lookup)
        assertEquals(BandLookup.Found("b"), match("b").lookup)
        assertEquals(BandLookup.Found("a"), match("gone").lookup)
        val none = match(BandOption.NONE)
        assertEquals(BandLookup.NotFound, none.lookup)
        assertEquals(2, none.options.size)
    }

    @Test
    fun knowsWhatTheAppOfBandcampOpens() {
        val list = """<ol><li class="music-grid-item" data-item-id="album-11"><p class="title">First</p></li>
            <li class="music-grid-item" data-item-id="track-22"><p class="title"> Second <span>Other</span></p></li></ol>"""
        assertEquals("x-bandcamp://show_tralbum?tralbum_type=t&tralbum_id=22", BandcampBandSource.parseAppLink(list, "Second"))
        assertEquals("x-bandcamp://show_tralbum?tralbum_type=a&tralbum_id=11", BandcampBandSource.parseAppLink(list, ""))
        val single = """<head><meta name="bc-page-properties" content="{&quot;item_type&quot;:&quot;a&quot;,&quot;item_id&quot;:33}"></head>"""
        assertEquals("x-bandcamp://show_tralbum?tralbum_type=a&tralbum_id=33", BandcampBandSource.parseAppLink(single, "Any"))
        assertEquals(null, BandcampBandSource.parseAppLink("<html></html>", ""))
    }
}
