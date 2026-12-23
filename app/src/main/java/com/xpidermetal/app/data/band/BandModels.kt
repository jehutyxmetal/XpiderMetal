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
    val pageUrl: String
)

/** A search result of Encyclopaedia Metallum, where many bands share a name. */
data class MetalArchivesRef(
    val id: Long,
    val name: String,
    val genre: String,
    val country: String,
    val pageUrl: String
)

data class BandMember(val name: String, val role: String)

data class BandRelease(val title: String, val type: String, val year: String)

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
