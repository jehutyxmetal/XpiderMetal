package com.jehutyx.apps.xpidermetal.data.merge

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.audio.JoinPlan
import com.jehutyx.apps.xpidermetal.core.audio.SongJoiner
import com.jehutyx.apps.xpidermetal.core.audio.StereoResampler
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.audio.PcmDecoder
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.download.MusicFolderWriter
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongTagHandler
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class MergePart(val track: Track, val cut: JoinPlan.Cut = JoinPlan.Cut())

data class MergeOptions(
    /** 0 is one right after the other. */
    val fadeSeconds: Int = 6,
    val evensVolume: Boolean = true
)

sealed interface SongMergeState {
    data class Running(val progress: Float, val title: String) : SongMergeState

    /** [path] is where the new song is. */
    data class Done(val path: String) : SongMergeState
    data class Failed(val message: String) : SongMergeState
}

/** Joins several songs in a new file; those songs stay as they are. [SongMergeService] keeps the app alive meanwhile. */
@Singleton
class SongMergeManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songAnalysis: SongAnalysisRepository,
    private val sounds: SongSoundReader,
    private val folderWriter: MusicFolderWriter,
    private val tagHandler: SongTagHandler,
    private val libraryRepository: LibraryRepository,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val _state = MutableStateFlow<SongMergeState?>(null)

    /** Null while there is nothing to show. */
    val state: StateFlow<SongMergeState?> = _state.asStateFlow()

    /** Of the last one that was started. */
    @Volatile var runId = 0L
        private set
    @Volatile var title = ""
        private set

    @Synchronized
    fun start(parts: List<MergePart>, title: String, options: MergeOptions) {
        if (parts.size < 2 || _state.value is SongMergeState.Running) return
        val previous = job
        runId = TaskIds.next()
        this.title = title
        _state.value = SongMergeState.Running(0f, title)
        ContextCompat.startForegroundService(context, Intent(context, SongMergeService::class.java))
        job = scope.launch {
            // It may still be putting away what was stopped
            previous?.join()
            run(parts, title, options)
        }
    }

    /** Also stops it, without leaving half a song. */
    @Synchronized
    fun close() {
        job?.cancel()
        _state.value = null
    }

    private suspend fun run(parts: List<MergePart>, title: String, options: MergeOptions) {
        val tracks = parts.map { it.track }
        val folder = File(context.cacheDir, "merge")
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XpiderMetal:merge")
            .apply { setReferenceCounted(false) }
        // Whoever stopped it may already have begun another one
        val running = currentCoroutineContext()[Job]
        fun show(state: SongMergeState) = synchronized(this) { if (running?.isActive == true) _state.value = state }
        try {
            folder.deleteRecursively()
            folder.mkdirs()
            wakeLock.acquire(WAKE_LOCK_MS)
            val file = File(folder, "merged.m4a")
            join(tracks.zip(sectionsOf(parts, options)), file, fadeOf(parts, options)) { show(SongMergeState.Running(it, title)) }
            val tagged = withTags(file, tracks, title)
            currentCoroutineContext().ensureActive()
            val name = freeName(title)
            folderWriter.save(tagged, FOLDER, "$name.m4a")
            runCatching { libraryRepository.scanLibrary() }
            show(SongMergeState.Done("$FOLDER/$name.m4a"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnreadableSongException) {
            show(SongMergeState.Failed(strings.get(R.string.merge_error_song, e.track.title)))
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            show(SongMergeState.Failed(strings.get(R.string.download_not_saved)))
        } finally {
            folder.deleteRecursively()
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private class UnreadableSongException(val track: Track, cause: Exception) : Exception(cause)

    /** How it will sound where the song [index] goes into the next one, in a file that only lasts until the next preview. */
    suspend fun previewOf(parts: List<MergePart>, index: Int, options: MergeOptions): File = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "merge_preview")
        folder.deleteRecursively()
        folder.mkdirs()
        val around = options.fadeSeconds * 1000L + PREVIEW_MS
        val sections = sectionsOf(parts, options)
        val ending = sections[index].let { it.copy(startMs = maxOf(it.startMs, it.endMs - around)) }
        val starting = sections[index + 1].let { it.copy(endMs = minOf(it.endMs, it.startMs + around)) }
        File(folder, "preview_${System.nanoTime()}.m4a").also { file ->
            join(listOf(parts[index].track to ending, parts[index + 1].track to starting), file, fadeOf(parts, options)) {}
        }
    }

    /** A song cut in the middle of a sound would click. */
    private fun fadeOf(parts: List<MergePart>, options: MergeOptions): Long =
        if (options.fadeSeconds == 0 && parts.any { !it.cut.isAutomatic }) CLICK_MS else options.fadeSeconds * 1000L

    private suspend fun sectionsOf(parts: List<MergePart>, options: MergeOptions): List<JoinPlan.Section> {
        val songs = parts.map { part ->
            JoinPlan.Song(
                durationMs = part.track.durationMs,
                features = songAnalysis.featuresOf(part.track),
                cut = part.cut,
                loudness = if (options.evensVolume) sounds.loudnessOf(part.track) else null
            )
        }
        return JoinPlan.of(songs, options.fadeSeconds * 1000L, options.evensVolume)
    }

    private suspend fun join(
        sections: List<Pair<Track, JoinPlan.Section>>,
        file: File,
        fadeMs: Long,
        onProgress: (Float) -> Unit
    ) {
        val rate = sections.maxOf { (track) -> open(track).use { it.sampleRate } }.let { if (it > 44_100) 48_000 else 44_100 }
        val total = sections.sumOf { (_, section) -> section.lengthMs }.coerceAtLeast(1L).toFloat()
        var before = 0L
        var shown = 0
        AacFileWriter(file, rate).use { writer ->
            val joiner = SongJoiner((fadeMs * rate / 1000).toInt(), writer::write)
            for ((track, section) in sections) {
                val startUs = section.startMs * 1000
                val endUs = section.endMs * 1000
                joiner.beginSong()
                open(track).use { decoder ->
                    if (startUs > 0) decoder.seekTo(section.startMs)
                    var resampler: StereoResampler? = null
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val piece = try {
                            decoder.read()
                        } catch (e: Exception) {
                            throw UnreadableSongException(track, e)
                        } ?: break
                        if (piece.timeUs >= endUs) break
                        val samples = resampler ?: StereoResampler(decoder.sampleRate, rate, decoder.channels).also { resampler = it }
                        val frames = piece.count / decoder.channels
                        fun framesUntil(timeUs: Long) =
                            ((timeUs - piece.timeUs).coerceAtMost(60_000_000L) * decoder.sampleRate / 1_000_000L)
                                .coerceIn(0L, frames.toLong()).toInt()
                        val from = framesUntil(startUs)
                        val to = framesUntil(endUs)
                        if (from > 0) piece.samples.copyInto(piece.samples, 0, from * decoder.channels, to * decoder.channels)
                        val count = (to - from) * decoder.channels
                        if (section.gain != 1f) for (index in 0 until count) piece.samples[index] *= section.gain
                        joiner.add(samples.convert(piece.samples, count), samples.size)
                        val progress = (before + (piece.timeUs - startUs) / 1000) / total
                        if ((progress * 100).toInt() != shown) {
                            shown = (progress * 100).toInt()
                            onProgress(progress.coerceIn(0f, 1f))
                        }
                    }
                }
                before += section.lengthMs
            }
            joiner.finish()
            writer.finish()
        }
    }

    private fun open(track: Track): PcmDecoder = try {
        PcmDecoder(context, Uri.parse(track.contentUri))
    } catch (e: Exception) {
        throw UnreadableSongException(track, e)
    }

    /** As it is if the tags can't be written: the sound is what matters. */
    private fun withTags(file: File, tracks: List<Track>, title: String): File {
        val copy = File(file.parentFile, "tagged.m4a")
        return try {
            file.copyTo(copy, overwrite = true)
            val artists = tracks.map { it.artist }.distinct()
            val artist = if (artists.size <= MAX_ARTISTS) artists.joinToString(", ") else strings.get(R.string.merge_various_artists)
            val fields = mapOf(
                SongField.TITLE to title,
                SongField.ARTIST to artist,
                SongField.ALBUM to strings.get(R.string.merge_album),
                SongField.GENRE to tracks.map { it.genre }.filter { it != strings.get(R.string.unknown_genre) }
                    .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            )
            val cover = tracks.firstNotNullOfOrNull { it.albumArtUri }?.let { uri ->
                runCatching { context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() } }.getOrNull()
            }?.let(CoverImages::prepare)
            tagHandler.write(copy, AudioFormat.M4A, fields, cover)
            if (tagHandler.read(copy, AudioFormat.M4A)[SongField.TITLE] == title) copy else file
        } catch (_: Exception) {
            file
        }
    }

    private fun freeName(title: String): String {
        val name = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().trim('.').take(100).ifEmpty { "Mix" }
        return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name ($it)" }.first { !folderWriter.exists(FOLDER, it) }
    }

    private companion object {
        const val FOLDER = "Music/XpiderMetal"
        /** Of each song, besides the mix. */
        const val PREVIEW_MS = 6_000L
        const val CLICK_MS = 20L
        const val MAX_ARTISTS = 3
        const val WAKE_LOCK_MS = 60 * 60 * 1000L
    }
}
