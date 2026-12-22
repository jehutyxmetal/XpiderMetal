package com.xpidermetal.app.data.lyrics

import com.xpidermetal.app.core.model.LyricsCandidate
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class AlbumTrackDownloadStatus(
    val track: Track,
    val state: AlbumTrackOutcome,
    val detail: String = ""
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
    private val settingsRepository: AppSettingsRepository
) {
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

    suspend fun saveLyrics(
        track: Track,
        content: String,
        target: LyricsSaveTarget
    ): LyricsSaveResult {
        val settings = settingsRepository.lyricsSettings.first()
        return storage.saveLyrics(
            track = track,
            lyricsContent = content,
            target = target,
            writeId3Sylt = settings.writeId3SyltFrame
        )
    }

    /**
     * Per-album download following user conflict policy:
     * - Always skips tracks that already have synced lyrics.
     * - Optionally upgrades tracks that only have plain text when [upgradePlainOnly] is true.
     */
    suspend fun downloadForAlbum(
        tracks: List<Track>,
        target: LyricsSaveTarget,
        upgradePlainOnly: Boolean,
        onUpdate: (List<AlbumTrackDownloadStatus>) -> Unit
    ) {
        val statuses = tracks.map { AlbumTrackDownloadStatus(it, AlbumTrackOutcome.PENDING) }.toMutableList()
        onUpdate(statuses.toList())

        for (i in tracks.indices) {
            val track = tracks[i]

            if (track.lyricsStatus.isSynced) {
                statuses[i] = AlbumTrackDownloadStatus(track, AlbumTrackOutcome.SKIPPED_ALREADY_SYNCED, "Ya sincronizada")
                onUpdate(statuses.toList())
                continue
            }

            if (track.lyricsStatus.isPlainOnly && !upgradePlainOnly) {
                statuses[i] = AlbumTrackDownloadStatus(track, AlbumTrackOutcome.SKIPPED_PLAIN_KEPT, "Texto plano conservado")
                onUpdate(statuses.toList())
                continue
            }

            statuses[i] = AlbumTrackDownloadStatus(track, AlbumTrackOutcome.SEARCHING, "Buscando…")
            onUpdate(statuses.toList())

            val candidates = searchCandidates(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs
            )

            val trackDurSec = (track.durationMs / 1000L).toInt()
            // Prefer synced within ±5s duration tolerance; fallback to best synced; fallback to plain if track had none
            val chosen = candidates.firstOrNull {
                it.isSynced && MetalQueryNormalizer.isWithinDurationTolerance(trackDurSec, it.durationSec, 5)
            } ?: candidates.firstOrNull { it.isSynced }
                ?: if (!track.lyricsStatus.isPlainOnly) candidates.firstOrNull() else null

            if (chosen == null) {
                statuses[i] = AlbumTrackDownloadStatus(
                    track,
                    AlbumTrackOutcome.NOT_FOUND,
                    if (track.lyricsStatus.isPlainOnly) "Sin versión sincronizada" else "No encontrada"
                )
                onUpdate(statuses.toList())
                continue
            }

            when (val res = saveLyrics(track, chosen.bestContent, target)) {
                is LyricsSaveResult.Success -> {
                    statuses[i] = AlbumTrackDownloadStatus(
                        track,
                        if (chosen.isSynced) AlbumTrackOutcome.SAVED_SYNCED else AlbumTrackOutcome.SAVED_PLAIN,
                        "${chosen.sourceLabel} (${if (chosen.isSynced) "Sync" else "Texto"})"
                    )
                }
                is LyricsSaveResult.NeedsSafPermission -> {
                    statuses[i] = AlbumTrackDownloadStatus(track, AlbumTrackOutcome.NEEDS_SAF, "Falta permiso SAF")
                    onUpdate(statuses.toList())
                    // Stop remaining tracks in same unauthorized folder so user can authorize once
                    return
                }
                is LyricsSaveResult.Error -> {
                    statuses[i] = AlbumTrackDownloadStatus(track, AlbumTrackOutcome.ERROR, res.message)
                }
            }
            onUpdate(statuses.toList())
        }
    }
}
