package com.jehutyx.apps.xpidermetal.data.band

import android.content.Context
import com.jehutyx.apps.xpidermetal.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Which page of Bandcamp each band has. It is kept, so that a band is not looked up with each of its songs. */
@Singleton
class BandcampLinks @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: BandcampBandSource
) {
    private val saved by lazy { context.getSharedPreferences("bandcamp_links", Context.MODE_PRIVATE) }

    /**
     * Null if the band has none, or if it could not be found out.
     * @param chosen the page that the user said, or [BandOption.NONE]
     */
    suspend fun pageOf(track: Track, chosen: String?): String? = withContext(Dispatchers.IO) {
        if (chosen != null) return@withContext chosen.takeIf { it != BandOption.NONE }
        decode(saved.getString(keyOf(track.artist), null), System.currentTimeMillis())?.let { return@withContext it.ifEmpty { null } }
        // Nobody waits for it, and many songs may be skipped in a row
        delay(SETTLE_MS)
        val lookup = source.find(track.artist, track.album, track.genre, chosen = null).lookup
        remember(track.artist, lookup)
        (lookup as? BandLookup.Found)?.value?.ref?.pageUrl
    }

    /** What the app of Bandcamp opens for a page. Null if it can't be known, or takes too long for somebody who waits. */
    suspend fun appLinkOf(page: String, isAlbum: Boolean, album: String): String? =
        withTimeoutOrNull(WAIT_MS) { source.appLinkOf(page, isAlbum, album) }

    /** Nothing is kept when there was no answer. */
    fun remember(artist: String, lookup: BandLookup<BandcampBand>) {
        val page = when (lookup) {
            is BandLookup.Found -> lookup.value.ref.pageUrl
            BandLookup.NotFound -> ""
            BandLookup.Failed -> return
        }
        saved.edit().putString(keyOf(artist), "${System.currentTimeMillis()} $page").apply()
    }

    private fun keyOf(artist: String) = artist.trim().lowercase()

    internal companion object {
        private const val SETTLE_MS = 1_500L
        private const val WAIT_MS = 6_000L
        private val FOUND_MS = TimeUnit.DAYS.toMillis(90)
        private val MISSING_MS = TimeUnit.DAYS.toMillis(14)

        /** The page, blank if the band has none, or null if it has to be looked up again. */
        fun decode(value: String?, nowMs: Long): String? {
            val savedMs = value?.substringBefore(' ')?.toLongOrNull() ?: return null
            val page = value.substringAfter(' ', "")
            return page.takeIf { nowMs - savedMs in 0 until if (it.isEmpty()) MISSING_MS else FOUND_MS }
        }
    }
}
