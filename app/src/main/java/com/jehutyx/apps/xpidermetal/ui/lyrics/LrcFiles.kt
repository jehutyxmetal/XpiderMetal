package com.jehutyx.apps.xpidermetal.ui.lyrics

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.LrcFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Takes the lyrics out of the app and into it, as the .lrc files that other players use. */
internal object LrcFiles {
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    suspend fun share(context: Context, track: Track, lyrics: ParsedLyrics) {
        val uri = try {
            withContext(Dispatchers.IO) { write(context, track, lyrics) }
        } catch (_: IOException) {
            Toast.makeText(context, R.string.lyrics_file_not_written, Toast.LENGTH_LONG).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND)
            // As plain text some apps would name it .lrc.txt
            .setType("application/octet-stream")
            .putExtra(Intent.EXTRA_SUBJECT, "${track.title} · ${track.artist}")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.lyrics_share_lrc)))
    }

    private fun write(context: Context, track: Track, lyrics: ParsedLyrics): Uri {
        val folder = File(context.cacheDir, "shared/lyrics")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder")
        // Another app may still be reading the last ones
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        val file = File(folder, LrcFile.nameFor(track))
        file.writeText(LrcFile.of(track, lyrics.lines))
        return FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    }

    /** Null if it has no lyrics, or can't be read. */
    suspend fun read(context: Context, uri: Uri): List<LrcLine>? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(LrcFile.MAX_BYTES + 1)
                var size = 0
                while (size < buffer.size) {
                    val read = input.read(buffer, size, buffer.size - size)
                    if (read < 0) break
                    size += read
                }
                buffer.copyOf(size)
            }
            bytes?.let(LrcFile::read)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }
}

/** Lets the user choose a file with lyrics, and tells them if it has none. */
@Composable
internal fun rememberLrcPicker(onRead: (List<LrcLine>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val lines = LrcFiles.read(context, uri)
            if (lines == null) Toast.makeText(context, R.string.lyrics_file_invalid, Toast.LENGTH_LONG).show() else onRead(lines)
        }
    }
    return {
        try {
            // Android doesn't know the type of .lrc files, so any other would hide them
            picker.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.lyrics_file_no_picker, Toast.LENGTH_LONG).show()
        }
    }
}
