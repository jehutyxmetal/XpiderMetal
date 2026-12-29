package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.scanner.EmbeddedTagIndexer
import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class AlbumTrackDownloadStatus(
    val track: Track,
    val state: AlbumTrackOutcome,
    val detail: String = "",
    /** How many different lyrics of this song there were to choose from. */
    val matches: Int = 0
)

enum class AlbumTrackOutcome {
    PENDING,
    SEARCHING,
    SAVED_SYNCED,
    SAVED_PLAIN,
    SKIPPED_ALREADY_SYNCED,
    SKIPPED_PLAIN_KEPT,
    NOT_FOUND,
    NEEDS_SAF,
    ERROR
}

@Singleton
class LyricsRepository @Inject constructor(
    private val lrcLibProvider: LrcLibProvider,
    private val netEaseProvider: NetEaseProvider,
    private val kugouProvider: KugouProvider,
    private val musixmatchProvider: MusixmatchProvider,
    private val geniusApiProvider: GeniusApiProvider,
    private val headlessWebScraperProvider: HeadlessWebScraperProvider,
    private val storage: SafLyricsStorage,
    private val settingsRepository: AppSettingsRepository,
    private val tagIndexer: EmbeddedTagIndexer,
    private val strings: AppStrings
) {
    private val _saved = MutableSharedFlow<Long>(extraBufferCapacity = 64)

    /** The id of each song whose lyrics have just been saved, wherever that was asked for. */
    val saved: SharedFlow<Long> = _saved.asSharedFlow()

    private val _changed = MutableSharedFlow<Long>(extraBufferCapacity = 64)

    /** Like [saved], and also when they are deleted. */
    val changed: SharedFlow<Long> = _changed.asSharedFlow()

    /**
     * Runs the full multi-source lyrics cascade concurrently across:
     * 1. LRCLIB (primary synced)
     * 2. NetEase & Kugou (free secondary synced)
     * 3. User-configured APIs (Musixmatch, Genius API)
     * 4. Headless Web Scraper (Metal-Archives, Genius web, DarkLyrics, AZLyrics, Custom sites)
     */
    suspend fun searchCandidates(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L
    ): List<LyricsCandidate> = coroutineScope {
        val settings = settingsRepository.lyricsSettings.first()
        val query = MetalQueryNormalizer.normalize(
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs
        )

        val providers: List<LyricsProvider> = listOf(
            lrcLibProvider,
            netEaseProvider,
            kugouProvider,
            musixmatchProvider,
            geniusApiProvider,
            headlessWebScraperProvider
        )

        val batches = providers.map { provider ->
            async {
                runCatching { provider.search(query, settings) }.getOrDefault(emptyList())
            }
        }.awaitAll()

        batches.flatten()
            .distinctBy { "${it.source}:${it.id}" }
            .sortedWith(
                compareByDescending<LyricsCandidate> { it.isSynced }
                    .thenByDescending { it.matchScore }
            )
    }

    suspend fun loadLyricsForTrack(track: Track): ParsedLyrics? =
        storage.loadLyricsForTrack(track)

    suspend fun deleteLyrics(track: Track): LyricsSaveResult =
        storage.deleteLyrics(track).also { if (it is LyricsSaveResult.Success) _changed.tryEmit(track.id) }

    suspend fun saveLyrics(
        track: Track,
        content: String
    ): LyricsSaveResult {
        val settings = settingsRepository.lyricsSettings.first()
        return storage.saveLyrics(
            track = track,
            lyricsContent = content,
            target = settings.saveTarget,
            writeId3Sylt = settings.writeId3SyltFrame
        ).also {
            if (it is LyricsSaveResult.Success) {
                _saved.tryEmit(track.id)
                _changed.tryEmit(track.id)
            }
        }
    }

    /**
     * Looks for the lyrics of a song and saves them, following the user's policy:
     * - Never replaces lyrics that are already synced.
     * - Optionally upgrades a song that only has plain text when [upgradePlainOnly] is true.
     *
     * @param isLenient see [AlbumLyricsSelector.select]
     */
    suspend fun downloadFor(
        song: Track,
        upgradePlainOnly: Boolean,
        isLenient: Boolean = false,
        onSearching: (AlbumTrackDownloadStatus) -> Unit
    ): AlbumTrackDownloadStatus {
        // The file may already carry lyrics that the library has not read yet
        val track = tagIndexer.getIndexedTrack(song.id) ?: song
        fun status(outcome: AlbumTrackOutcome, detail: Int) = AlbumTrackDownloadStatus(track, outcome, strings.get(detail))

        if (track.lyricsStatus.isSynced) return status(AlbumTrackOutcome.SKIPPED_ALREADY_SYNCED, R.string.album_already_synced)
        val hasPlain = track.lyricsStatus.isPlainOnly
        if (hasPlain && !upgradePlainOnly) return status(AlbumTrackOutcome.SKIPPED_PLAIN_KEPT, R.string.album_plain_kept)
        onSearching(status(AlbumTrackOutcome.SEARCHING, R.string.album_searching))

        suspend fun search() = searchCandidates(track.title, track.artist, track.album, track.durationMs)
        // The sites sometimes don't answer in time, which looks the same as having nothing
        val candidates = search().ifEmpty {
            delay(RETRY_MS)
            search()
        }
        // Nobody reviews these before they are saved, so only accept the same song and artist
        val query = MetalQueryNormalizer.normalize(track.title, track.artist, track.album, track.durationMs)
        val chosen = AlbumLyricsSelector.select(
            query = query,
            candidates = candidates,
            syncedOnly = hasPlain,
            isLenient = isLenient
        ) ?: return status(AlbumTrackOutcome.NOT_FOUND, if (hasPlain) R.string.album_no_synced_version else R.string.album_not_found)

        return when (val result = saveLyrics(track, chosen.content)) {
            is LyricsSaveResult.Success -> AlbumTrackDownloadStatus(
                track,
                if (chosen.isSynced) AlbumTrackOutcome.SAVED_SYNCED else AlbumTrackOutcome.SAVED_PLAIN,
                "${chosen.candidate.sourceLabel} (${strings.get(if (chosen.isSynced) R.string.filter_synced else R.string.filter_plain)})",
                matches = AlbumLyricsSelector.countMatches(query, candidates)
            )
            is LyricsSaveResult.NeedsSafPermission -> status(AlbumTrackOutcome.NEEDS_SAF, R.string.album_needs_saf)
            is LyricsSaveResult.Error -> AlbumTrackDownloadStatus(track, AlbumTrackOutcome.ERROR, result.message)
        }
    }

    private companion object {
        const val RETRY_MS = 1_500L
    }
}
