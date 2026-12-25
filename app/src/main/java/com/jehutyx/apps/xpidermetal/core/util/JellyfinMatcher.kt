package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch
import kotlin.math.abs

/** [same] are the positions in the library of the songs that are certainly the same one. */
data class JellyfinMatchResult(val match: JellyfinMatch, val same: List<Int> = emptyList())

data class SongIdentity(
    val title: String,
    val artists: List<String>,
    val album: String,
    val trackNumber: Int,
    val durationMs: Long
)

/**
 * Finds the songs of this phone in a Jellyfin library. They share no identifier, so it compares the
 * tags. What isn't clear is only [JellyfinMatch.POSSIBLE]: a wrong "it is there" would hide a song
 * that still has to be uploaded.
 */
class JellyfinMatcher(library: List<SongIdentity>) {

    private class Song(identity: SongIdentity, val index: Int = -1) {
        private val title = EncodingRepair.repair(identity.title)
        private val album = EncodingRepair.repair(identity.album)

        val titleKey = MetalQueryNormalizer.titleKey(title)
        val titleVersion = versionOf(title)
        val albumKey = MetalQueryNormalizer.albumKey(album)
        val albumVersion = versionOf(album)
        val artistKeys = identity.artists.flatMapTo(HashSet()) {
            MetalQueryNormalizer.artistKeys(EncodingRepair.repair(it))
        }
        val trackNumber = identity.trackNumber
        val durationMs = identity.durationMs
    }

    private val songs = library.mapIndexed { index, identity -> Song(identity, index) }
    private val byTitle = songs.groupBy { it.titleKey }
    private val byAlbumTrack = songs.filter { it.trackNumber > 0 }.groupBy { it.albumKey to it.trackNumber }

    fun match(identity: SongIdentity): JellyfinMatchResult {
        if (songs.isEmpty()) return JellyfinMatchResult(JellyfinMatch.NONE)
        val song = Song(identity)
        val found = byTitle[song.titleKey].orEmpty().groupBy({ compare(song, it) }, { it.index })
        found[JellyfinMatch.SAME]?.let { return JellyfinMatchResult(JellyfinMatch.SAME, it) }
        if (JellyfinMatch.POSSIBLE in found) return JellyfinMatchResult(JellyfinMatch.POSSIBLE)

        // The same place of the same album with another title: one of them may be misspelled
        val samePlace = byAlbumTrack[song.albumKey to song.trackNumber].orEmpty().any {
            sameAlbum(song, it) && sameArtist(song, it) && isWithin(song, it, SAME_RECORDING_MS)
        }
        return JellyfinMatchResult(if (samePlace) JellyfinMatch.POSSIBLE else JellyfinMatch.NONE)
    }

    private fun compare(a: Song, b: Song): JellyfinMatch {
        if (!sameArtist(a, b)) return JellyfinMatch.NONE
        val sameVersion = a.titleVersion == b.titleVersion
        val sameTrackNumber = a.trackNumber > 0 && a.trackNumber == b.trackNumber
        val durationUnknown = a.durationMs <= 0 || b.durationMs <= 0
        return when {
            sameAlbum(a, b) -> when {
                (sameVersion || sameTrackNumber) && (durationUnknown || isWithin(a, b, SAME_ALBUM_MS)) ->
                    JellyfinMatch.SAME
                sameVersion -> JellyfinMatch.POSSIBLE
                else -> JellyfinMatch.NONE
            }
            // On a compilation, a single or another edition
            sameVersion && isWithin(a, b, SAME_RECORDING_MS) -> JellyfinMatch.POSSIBLE
            else -> JellyfinMatch.NONE
        }
    }

    private fun sameArtist(a: Song, b: Song) = a.artistKeys.any { it in b.artistKeys }

    private fun sameAlbum(a: Song, b: Song) =
        a.albumKey.isNotEmpty() && a.albumKey == b.albumKey && a.albumVersion == b.albumVersion

    private fun isWithin(a: Song, b: Song, toleranceMs: Long) =
        a.durationMs > 0 && b.durationMs > 0 && abs(a.durationMs - b.durationMs) <= toleranceMs

    private companion object {
        /** Masters of the same album differ in the silence between songs. */
        const val SAME_ALBUM_MS = 8_000L
        const val SAME_RECORDING_MS = 3_000L

        /** The parts of a name where a version is told: "Song (Live)", "Song - Demo 1990". */
        val SUFFIX = Regex("""[(\[]([^)\]]*)[)\]]|\s[-–—]\s(.*)$""")
        val VERSION = Regex(
            """\b(live|demo|instrumental|acoustic|remix|mix|rehearsal|session|edit|orchestral|karaoke|re-?record(?:ed|ing))\b""",
            RegexOption.IGNORE_CASE
        )

        /** Remasters and bonus tracks are left out on purpose: they are still the same song. */
        fun versionOf(name: String): Set<String> = SUFFIX.findAll(name)
            .flatMap { VERSION.findAll(it.value) }
            .mapTo(HashSet()) { it.value.lowercase().replace("-", "").removeSuffix("ing").removeSuffix("ed") }
    }
}
