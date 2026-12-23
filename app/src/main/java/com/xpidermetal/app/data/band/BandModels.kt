package com.xpidermetal.app.data.band

/** Result of looking a band up in one source. */
sealed interface BandLookup<out T> {
    data class Found<T>(val value: T) : BandLookup<T>
    data object NotFound : BandLookup<Nothing>

    /** No connection, or the site did not answer. */
    data object Failed : BandLookup<Nothing>
}

data class WikipediaArticle(
    val title: String,
    val description: String?,
    val extract: String,
    val imageUrl: String?,
    val pageUrl: String,
    val language: String = "en",
    /** The same subject in Wikidata, which also knows where its photos are. */
    val wikidataId: String? = null
)

/** What TheAudioDB has, written by its users. */
data class AudioDbArtist(
    val id: String,
    val name: String,
    /** Null if there is none in Spanish nor in English. */
    val biography: String?,
    val language: String,
    val genre: String?,
    val formedYear: String?,
    val website: String?,
    val photos: List<BandPhoto>,
    val pageUrl: String
)

data class BandPhoto(
    val imageUrl: String,
    /** Author and license, or the site where it comes from. */
    val credit: String,
    val pageUrl: String
)

data class BandVideo(val title: String, val thumbnailUrl: String?, val watchUrl: String)

/** A search result of Encyclopaedia Metallum, where many bands share a name. */
data class MetalArchivesRef(
    val id: Long,
    val name: String,
    val genre: String,
    val country: String,
    val pageUrl: String
)

data class BandMember(val name: String, val role: String, val pageUrl: String? = null) {
    /** Where their photo may be. Not everyone has one. */
    val photoUrls: List<String> get() = MetalArchivesBandSource.imageUrls(pageUrl, "_artist")
}

/** The page of a musician. */
data class MemberPage(val photoUrl: String?, val bands: List<MemberBand>)

enum class MemberBandGroup { ACTIVE, PAST, LIVE, GUEST }

/** Something that a member plays in. Smaller projects have no page. */
data class MemberBand(val name: String, val role: String, val group: MemberBandGroup, val pageUrl: String?)

data class BandRelease(val title: String, val type: String, val year: String, val pageUrl: String? = null) {
    /** Where its cover may be. */
    val coverUrls: List<String> get() = MetalArchivesBandSource.imageUrls(pageUrl)
}

/** With the disc or side that it is in, when there are several. */
data class AlbumTrack(val number: String, val title: String, val length: String, val part: String? = null)

/** The page of an album. */
data class AlbumPage(
    val artist: String?,
    val coverUrl: String?,
    val type: String?,
    val releaseDate: String?,
    val label: String?,
    val format: String?,
    val length: String?,
    val tracks: List<AlbumTrack>,
    val lineup: List<BandMember>
)

data class MetalArchivesBand(
    val ref: MetalArchivesRef,
    val location: String?,
    val status: String?,
    val formedIn: String?,
    val themes: String?,
    val label: String?,
    val yearsActive: String?,
    val lineup: List<BandMember>,
    val releases: List<BandRelease>,
    val sameName: List<MetalArchivesRef> = emptyList()
)
