package com.jehutyx.apps.xpidermetal.data.audio

import android.content.Context
import android.net.Uri
import android.os.Process
import com.jehutyx.apps.xpidermetal.core.audio.BeatGrid
import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.audio.SoundMeter
import com.jehutyx.apps.xpidermetal.core.audio.TempoDetector
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.TrackAnalysisDao
import com.jehutyx.apps.xpidermetal.data.db.TrackAnalysisEntity
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlin.math.abs

data class AnalysisProgress(val done: Int, val total: Int) {
    val isComplete: Boolean get() = done >= total
}

/** The songs that are being measured by themselves. */
data class LibraryAnalysis(val id: Long, val done: Int, val total: Int)

/** Measures the songs of the phone, only once each. Those of the server are not measured. */
@Singleton
class SongAnalysisRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: TrackAnalysisDao,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository
) {
    /** One for what somebody waits for, and another one, with little priority, for the rest. */
    private val urgent = Dispatchers.IO.limitedParallelism(1)
    private val quick = Dispatchers.IO.limitedParallelism(QUICK_SONGS)

    /** Those of the quick way, until the whole song is measured. */
    private val recent = ConcurrentHashMap<Long, SongFeatures>()
    private val background = Executors.newSingleThreadExecutor { work ->
        thread(start = false, name = "song-analysis") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            work.run()
        }
    }.asCoroutineDispatcher()

    val features: Flow<Map<Long, SongFeatures>> = dao.observeAll().conflate()
        .map { rows -> rows.mapNotNull { row -> row.toFeatures()?.let { row.trackId to it } }.toMap() }
        .flowOn(Dispatchers.Default)

    /** Of the whole library. */
    val progress: Flow<AnalysisProgress> = combine(libraryRepository.allTracks, dao.observeAll().conflate()) { tracks, rows ->
        val known = rows.associate { it.trackId to it.durationMs }
        val local = tracks.filter(::canAnalyze)
        AnalysisProgress(local.count { isKnown(it, known[it.id]) }, local.size)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    fun canAnalyze(track: Track): Boolean = !track.isStreamed && track.contentUri.isNotEmpty()

    /** Null if it can't be measured. */
    suspend fun featuresOf(track: Track): SongFeatures? {
        if (!canAnalyze(track)) return null
        return withContext(urgent) { analyze(track) }
    }

    /**
     * For what can't wait: several at the same time, and of the new ones only the middle, which is what tells how they
     * sound. The beginning and the end, which a mix needs, stay for later.
     */
    suspend fun quickFeaturesOf(
        tracks: List<Track>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Map<Long, SongFeatures> = coroutineScope {
        val songs = tracks.distinctBy { it.id }.filter(::canAnalyze)
        val done = AtomicInteger()
        songs.map { track ->
            async(quick) {
                val features = quickFeaturesOf(track)
                onProgress(done.incrementAndGet(), songs.size)
                features?.let { track.id to it }
            }
        }.awaitAll().filterNotNull().toMap()
    }

    /** Without measuring anything. */
    suspend fun knownFeaturesOf(track: Track): SongFeatures? =
        dao.get(track.id)?.takeIf { isKnown(track, it.durationMs) }?.toFeatures() ?: recent[track.id]

    private suspend fun quickFeaturesOf(track: Track): SongFeatures? {
        dao.get(track.id)?.takeIf { isKnown(track, it.durationMs) }?.let { return it.toFeatures() }
        recent[track.id]?.let { return it }
        return try {
            PcmDecoder(context, Uri.parse(track.contentUri)).use { decoder ->
                val duration = decoder.durationMs.takeIf { it > 0L } ?: track.durationMs
                val length = WINDOW_MS.coerceAtMost(duration)
                val middle = decoder.readMono((duration - length) / 2, length)
                val character = SoundMeter.character(middle)
                SongFeatures(TempoDetector.detect(middle)?.bpm, character.energy, character.brightness, 0L, duration, null, null)
            }.also { recent[track.id] = it }
        } catch (_: IOException) {
            null
        } catch (_: IllegalStateException) {
            // Of a codec that stopped working
            null
        }
    }

    private val _libraryAnalysis = MutableStateFlow<LibraryAnalysis?>(null)

    /** Null if there was nothing to measure, or it is not wanted. */
    val libraryAnalysis: StateFlow<LibraryAnalysis?> = _libraryAnalysis.asStateFlow()

    /** Goes on for as long as the app is alive. What is already measured stays. */
    suspend fun analyzeLibraryWhenWanted() {
        settingsRepository.analyzesLibrary
            .flatMapLatest { if (it) libraryRepository.allTracks else flowOf(null) }
            .collectLatest { tracks ->
                if (tracks == null) {
                    _libraryAnalysis.value = null
                    return@collectLatest
                }
                withContext(background) {
                    val known = dao.observeAll().first().associate { it.trackId to it.durationMs }
                    val pending = tracks.filter { canAnalyze(it) && !isKnown(it, known[it.id]) }
                    // Any change in the library begins this again: it is still the same run
                    val current = _libraryAnalysis.value?.takeIf { it.done < it.total }
                    if (pending.isEmpty() && current == null) return@withContext
                    val id = current?.id ?: TaskIds.next()
                    val before = current?.done ?: 0
                    val total = before + pending.size
                    pending.forEachIndexed { index, track ->
                        _libraryAnalysis.value = LibraryAnalysis(id, before + index, total)
                        analyze(track)
                    }
                    _libraryAnalysis.value = LibraryAnalysis(id, total, total).takeIf { total > 0 }
                }
            }
    }

    private fun isKnown(track: Track, durationMs: Long?) = durationMs != null && abs(durationMs - track.durationMs) < 1_000L

    private suspend fun analyze(track: Track): SongFeatures? {
        dao.get(track.id)?.takeIf { isKnown(track, it.durationMs) }?.let { return it.toFeatures() }
        val measured = try {
            measure(track)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // It is not tried again: it would fail every time
            null
        }
        dao.save(entityOf(track, measured))
        return measured
    }

    private fun measure(track: Track): SongFeatures = PcmDecoder(context, Uri.parse(track.contentUri)).use { decoder ->
        val duration = decoder.durationMs.takeIf { it > 0L } ?: track.durationMs
        val length = WINDOW_MS.coerceAtMost(duration)
        val outroAt = duration - length
        val intro = decoder.readMono(0L, length)
        val middle = decoder.readMono((duration - length) / 2, length)
        val outro = decoder.readMono(outroAt, length)
        val audibleStart = SoundMeter.firstAudibleMs(intro) ?: 0L
        val audibleEnd = SoundMeter.lastAudibleMs(outro)?.let { outroAt + it } ?: duration
        val character = SoundMeter.character(middle)
        SongFeatures(
            bpm = TempoDetector.detect(middle)?.bpm,
            energy = character.energy,
            brightness = character.brightness,
            audibleStartMs = audibleStart,
            audibleEndMs = audibleEnd.coerceIn(audibleStart, duration),
            intro = TempoDetector.detect(intro),
            outro = TempoDetector.detect(outro)?.let { it.copy(beatMs = it.beatMs + outroAt) }
        )
    }

    private fun entityOf(track: Track, features: SongFeatures?) = TrackAnalysisEntity(
        trackId = track.id,
        durationMs = track.durationMs,
        bpm = features?.bpm,
        energy = features?.energy,
        brightness = features?.brightness ?: 0f,
        audibleStartMs = features?.audibleStartMs ?: 0L,
        audibleEndMs = features?.audibleEndMs ?: track.durationMs,
        introBpm = features?.intro?.bpm,
        introBeatMs = features?.intro?.beatMs ?: 0f,
        introConfidence = features?.intro?.confidence ?: 0f,
        outroBpm = features?.outro?.bpm,
        outroBeatMs = features?.outro?.beatMs ?: 0f,
        outroConfidence = features?.outro?.confidence ?: 0f
    )

    private fun TrackAnalysisEntity.toFeatures(): SongFeatures? {
        return SongFeatures(
            bpm = bpm,
            energy = energy ?: return null,
            brightness = brightness,
            audibleStartMs = audibleStartMs,
            audibleEndMs = audibleEndMs,
            intro = introBpm?.let { BeatGrid(it, introBeatMs, introConfidence) },
            outro = outroBpm?.let { BeatGrid(it, outroBeatMs, outroConfidence) }
        )
    }

    private companion object {
        /** Of the beginning, of the middle and of the end. */
        const val WINDOW_MS = 20_000L

        /** Phones have few decoders, and the player needs its own. */
        const val QUICK_SONGS = 4
    }
}
