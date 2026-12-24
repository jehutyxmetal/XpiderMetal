package com.xpidermetal.app.data.youtube

import android.content.Context
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.YoutubeDLResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** yt-dlp, which comes with its own Python. It is slow to start, so nothing of it runs until it is needed. */
@Singleton
class YtDlp @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: AppSettingsRepository
) {
    private val mutex = Mutex()

    val version: String? get() = YoutubeDL.version(context)

    @Throws(IOException::class)
    suspend fun search(query: String): List<YouTubeVideo> {
        prepare()
        val request = YoutubeDLRequest("ytsearch$RESULTS:$query").addOption("--flat-playlist").addOption("--dump-single-json")
        val answer = run(request).out
        return try {
            YouTubeVideo.parseSearch(answer.substring(answer.indexOf('{').coerceAtLeast(0)))
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }
    }

    /** What is known of a single video, such as its title. */
    @Throws(IOException::class)
    suspend fun find(id: String): YouTubeVideo {
        prepare()
        val request = YoutubeDLRequest("https://www.youtube.com/watch?v=$id").addOption("--no-playlist").addOption("--dump-single-json")
        val answer = run(request).out
        return try {
            YouTubeVideo.parseOne(answer.substring(answer.indexOf('{').coerceAtLeast(0)))
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        } ?: throw IOException()
    }

    /**
     * The files that make up what was asked for, in [folder]: of a video, its picture and its sound come apart.
     * They are the kinds that Android can put together without FFmpeg, which would double the size of the app.
     */
    @Throws(IOException::class)
    suspend fun download(video: YouTubeVideo, kind: YouTubeKind, folder: File, onProgress: (Float) -> Unit): List<File> {
        prepare()
        val request = YoutubeDLRequest(video.watchUrl)
            .addOption("--no-playlist")
            .addOption("--no-mtime")
            .addOption("--fixup", "never")
            .addOption("--cache-dir", File(context.cacheDir, "yt-dlp").path)
            .addOption("-f", if (kind == YouTubeKind.AUDIO) AUDIO_FORMAT else "$PICTURE_FORMAT,$AUDIO_FORMAT")
            .addOption("-o", "${folder.path}/%(format_id)s.%(ext)s")
        // The percentage starts again with each file
        val parts = if (kind == YouTubeKind.AUDIO) 1 else 2
        var part = 0
        var last = 0f
        run(request) { percent ->
            val current = (percent / 100f).coerceIn(0f, 1f)
            if (current < last - 0.5f && part < parts - 1) part++
            last = current
            onProgress((part + current) / parts)
        }
        return folder.listFiles().orEmpty().filter { it.isFile && it.extension in setOf("mp4", "m4a") }
    }

    /** YouTube changes often, and only the latest version keeps working. */
    @Throws(IOException::class)
    suspend fun update() = mutex.withLock {
        start()
        blocking { YoutubeDL.updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE) }
        settingsRepository.setYtDlpCheckedMs(System.currentTimeMillis())
    }

    private suspend fun prepare() {
        mutex.withLock { start() }
        val age = System.currentTimeMillis() - settingsRepository.ytDlpCheckedMs.first()
        if (age in 0 until CHECK_EVERY_MS) return
        try {
            update()
        } catch (_: IOException) {
            // With the one that there is; it is tried again the next time
        }
    }

    private suspend fun start() = blocking { YoutubeDL.init(context) }

    private suspend fun run(request: YoutubeDLRequest, onPercent: (Float) -> Unit = {}): YoutubeDLResponse {
        val process = UUID.randomUUID().toString()
        try {
            return blocking { YoutubeDL.execute(request, process) { percent, _, _ -> if (percent >= 0f) onPercent(percent) } }
        } finally {
            YoutubeDL.destroyProcessById(process)
        }
    }

    private suspend fun <T> blocking(block: () -> T): T = try {
        runInterruptible(Dispatchers.IO, block)
    } catch (e: YoutubeDLException) {
        currentCoroutineContext().ensureActive()
        throw IOException(messageOf(e.message.orEmpty()), e)
    } catch (e: YoutubeDL.CanceledException) {
        throw CancellationException("Stopped").initCause(e)
    }

    companion object {
        private const val RESULTS = 25
        private const val CHECK_EVERY_MS = 24 * 60 * 60 * 1000L
        private const val AUDIO_FORMAT = "ba[ext=m4a]/b[ext=mp4]"
        private const val PICTURE_FORMAT = "bv[ext=mp4][vcodec^=avc1]/b[ext=mp4]"
        private val PREFIX = Regex("""^ERROR:\s*(\[[^]]*]\s*)?([\w-]{11}:\s*)?""")

        /** What went wrong, without the warnings around it. */
        internal fun messageOf(output: String): String =
            output.lines().lastOrNull { it.startsWith("ERROR:") }?.let { PREFIX.replace(it, "") }?.substringBefore("; please report")
                ?.trim()?.take(200).orEmpty()
    }
}
