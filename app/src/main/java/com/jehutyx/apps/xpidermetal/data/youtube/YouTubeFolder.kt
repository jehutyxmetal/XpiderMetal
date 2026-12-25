package com.jehutyx.apps.xpidermetal.data.youtube

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Where the user wants what is downloaded from YouTube. */
@Singleton
class YouTubeFolder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: AppSettingsRepository
) {
    /** Null until one is chosen, and also when it was deleted or the app may no longer write in it. */
    val name: Flow<String?> = settingsRepository.youTubeFolder.map { folder -> folder?.let(::open)?.name }.flowOn(Dispatchers.IO)

    suspend fun choose(tree: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        settingsRepository.setYouTubeFolder(tree.toString())
    }

    private fun open(folder: String): DocumentFile? =
        runCatching { DocumentFile.fromTreeUri(context, Uri.parse(folder))?.takeIf { it.isDirectory && it.canWrite() } }.getOrNull()

    private suspend fun current(): DocumentFile =
        settingsRepository.youTubeFolder.first()?.let(::open) ?: throw IOException("No folder")

    suspend fun has(fileName: String): Boolean = withContext(Dispatchers.IO) { current().findFile(fileName) != null }

    /** Half a file is not left behind. */
    suspend fun save(source: File, fileName: String, kind: YouTubeKind) = withContext(Dispatchers.IO) {
        val target = current().createFile(kind.mimeType, fileName) ?: throw IOException("Could not create the file")
        var isSaved = false
        try {
            val output = context.contentResolver.openOutputStream(target.uri) ?: throw IOException("Could not write the file")
            output.use { sink -> source.inputStream().use { it.copyTo(sink) } }
            isSaved = true
        } finally {
            if (!isSaved) target.delete()
        }
    }

    companion object {
        /** One that is not of the best quality says so, so that both can be there. */
        fun fileName(video: YouTubeVideo, kind: YouTubeKind, quality: YouTubeQuality = YouTubeQuality()): String {
            val (artist, title) = video.song()
            val best = YouTubeQuality()
            val mark = when {
                kind == YouTubeKind.VIDEO && quality.video != best.video -> " (${quality.video.height}p)"
                kind == YouTubeKind.AUDIO && quality.audio != best.audio -> " (${quality.audio.kbps}k)"
                else -> ""
            }
            return UploadPaths.cleanFileName("$artist - $title$mark.${kind.extension}")
        }
    }
}
