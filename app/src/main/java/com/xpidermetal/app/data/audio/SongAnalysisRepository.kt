package com.xpidermetal.app.data.audio

import android.content.Context
import android.net.Uri
import android.os.Process
import com.xpidermetal.app.core.audio.BeatGrid
import com.xpidermetal.app.core.audio.SongFeatures
import com.xpidermetal.app.core.audio.SoundMeter
import com.xpidermetal.app.core.audio.TempoDetector
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.db.TrackAnalysisDao
import com.xpidermetal.app.data.db.TrackAnalysisEntity
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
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
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlin.math.abs

data class AnalysisProgress(val done: Int, val total: Int) {
    val isComplete: Boolean get() = done >= total
}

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

    /** Goes on for as long as the app is alive. What is already measured stays. */
    suspend fun analyzeLibraryWhenWanted() {
        settingsRepository.analyzesLibrary
            .flatMapLatest { if (it) libraryRepository.allTracks else flowOf(emptyList()) }
            .collectLatest { tracks ->
                withContext(background) {
                    val known = dao.observeAll().first().associate { it.trackId to it.durationMs }
                    tracks.filter { canAnalyze(it) && !isKnown(it, known[it.id]) }.forEach { analyze(it) }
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
    }
}
