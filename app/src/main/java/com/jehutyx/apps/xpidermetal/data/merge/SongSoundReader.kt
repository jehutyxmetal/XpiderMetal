package com.jehutyx.apps.xpidermetal.data.merge

import android.content.Context
import android.net.Uri
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.audio.PcmDecoder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.sqrt

/** What is needed of the songs to join them, besides what every song has measured. */
@Singleton
class SongSoundReader @Inject constructor(@ApplicationContext private val context: Context) {
    private val loudness = ConcurrentHashMap<Long, Float>()

    /** RMS of three moments of the song. Null if it can't be read. */
    suspend fun loudnessOf(track: Track): Float? = loudness[track.id] ?: read(track) { decoder ->
        val duration = decoder.durationMs.takeIf { it > 0L } ?: track.durationMs
        val length = WINDOW_MS.coerceAtMost(duration)
        var squares = 0.0
        var count = 0
        for (place in listOf(0.2, 0.5, 0.8)) {
            currentCoroutineContext().ensureActive()
            val sound = decoder.readMono(((duration - length) * place).toLong(), length)
            sound.samples.forEach { squares += it * it }
            count += sound.samples.size
        }
        if (count == 0) null else sqrt(squares / count).toFloat().also { loudness[track.id] = it }
    }

    /** The highest point of each part of the song, from 0 to 1, to draw it. It reads the whole song. */
    suspend fun outlineOf(track: Track, parts: Int): FloatArray? = read(track) { decoder ->
        val outline = FloatArray(parts)
        val durationUs = track.durationMs.coerceAtLeast(1L) * 1000
        while (true) {
            currentCoroutineContext().ensureActive()
            val piece = decoder.read() ?: break
            val part = (piece.timeUs * parts / durationUs).toInt().coerceIn(0, parts - 1)
            for (index in 0 until piece.count) outline[part] = maxOf(outline[part], abs(piece.samples[index]))
        }
        val highest = outline.max()
        if (highest > 0f) for (index in outline.indices) outline[index] /= highest
        outline
    }

    private suspend fun <T> read(track: Track, block: suspend (PcmDecoder) -> T): T? = withContext(Dispatchers.IO) {
        try {
            PcmDecoder(context, Uri.parse(track.contentUri)).use { block(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val WINDOW_MS = 6_000L
    }
}
