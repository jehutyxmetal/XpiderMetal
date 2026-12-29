package com.jehutyx.apps.xpidermetal.data.game

import android.content.Context
import android.net.Uri
import com.jehutyx.apps.xpidermetal.core.game.FoundHits
import com.jehutyx.apps.xpidermetal.core.game.HitFinder
import com.jehutyx.apps.xpidermetal.core.game.SongHits
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.audio.PcmDecoder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Finds the hits of the songs of the phone, and keeps those of the last ones. */
@Singleton
class SongHitsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val folder = File(context.cacheDir, "game_hits")

    /** One song at a time. */
    private val worker = Dispatchers.IO.limitedParallelism(1)

    fun canPlay(track: Track): Boolean = !track.isStreamed && track.contentUri.isNotEmpty()

    /**
     * Null if the song can't be read.
     *
     * @param onProgress from 0 to 1, in another thread
     */
    suspend fun hitsOf(track: Track, onProgress: (Float) -> Unit = {}): SongHits? {
        if (!canPlay(track)) return null
        return withContext(worker) {
            val file = File(folder, track.id.toString())
            saved(file, track)?.let { return@withContext it }
            val hits = try {
                SongHits(track.durationMs, find(track, onProgress))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext null
            }
            save(file, hits)
            hits
        }
    }

    private fun saved(file: File, track: Track): SongHits? = try {
        file.takeIf { it.exists() }?.inputStream()?.use(SongHits::read)
            // The id can be of another song by now
            ?.takeIf { abs(it.durationMs - track.durationMs) < 1_000L }
            ?.also { file.setLastModified(System.currentTimeMillis()) }
    } catch (_: IOException) {
        null
    }

    /** Without it the song is only measured again. */
    private fun save(file: File, hits: SongHits) {
        try {
            folder.mkdirs()
            val unfinished = File(folder, "${file.name}.tmp")
            unfinished.outputStream().use(hits::write)
            unfinished.renameTo(file)
            folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MAX_SONGS).forEach { it.delete() }
        } catch (_: IOException) {
            // No room
        }
    }

    private suspend fun find(track: Track, onProgress: (Float) -> Unit): FoundHits =
        PcmDecoder(context, Uri.parse(track.contentUri)).use { decoder ->
            val durationMs = decoder.durationMs.takeIf { it > 0L } ?: track.durationMs
            var finder: HitFinder? = null
            var mono = FloatArray(0)
            var side = FloatArray(0)
            var joined = 1
            var sum = 0f
            var difference = 0f
            var summed = 0
            while (true) {
                coroutineContext.ensureActive()
                val piece = decoder.read() ?: break
                val channels = decoder.channels
                val current = finder ?: run {
                    // High resolution files are brought near 48 kHz, so that every window lasts about the same
                    joined = (decoder.sampleRate / 48_000f).roundToInt().coerceAtLeast(1)
                    HitFinder(decoder.sampleRate.toFloat() / joined, piece.timeUs / 1000f).also { finder = it }
                }
                val samples = piece.count / channels
                if (mono.size < samples) {
                    mono = FloatArray(samples)
                    side = FloatArray(samples)
                }
                var size = 0
                for (sample in 0 until samples) {
                    for (channel in 0 until channels) sum += piece.samples[sample * channels + channel]
                    if (channels >= 2) difference += piece.samples[sample * channels] - piece.samples[sample * channels + 1]
                    if (++summed == joined) {
                        side[size] = difference / (joined * 2)
                        mono[size++] = sum / (joined * channels)
                        sum = 0f
                        difference = 0f
                        summed = 0
                    }
                }
                current.add(mono, size, side.takeIf { channels >= 2 })
                if (durationMs > 0L) onProgress((piece.timeUs / 1000f / durationMs).coerceIn(0f, 1f))
            }
            finder?.finishAll() ?: throw IOException("No sound")
        }

    private companion object {
        const val MAX_SONGS = 100
    }
}
