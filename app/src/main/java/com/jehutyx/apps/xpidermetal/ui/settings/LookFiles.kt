package com.jehutyx.apps.xpidermetal.ui.settings

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LookFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** The builds as files: written where the user says, given to other apps, and read again. */
internal object LookFiles {
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    /** False if it couldn't be written. */
    suspend fun save(context: Context, uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
        attempt {
            val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't be opened")
            output.use { it.write(text.toByteArray()) }
        } != null
    }

    /** Null if it couldn't be written, such as without free space. */
    suspend fun chooser(context: Context, name: String, text: String): Intent? = withContext(Dispatchers.IO) {
        attempt {
            val folder = File(context.cacheDir, "shared/builds")
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder")
            // Another app may still be reading the last ones
            folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
            val file = File(folder, LookFile.fileName(name))
            file.writeText(text)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("application/json")
                .putExtra(Intent.EXTRA_SUBJECT, "XpiderMetal · $name")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            Intent.createChooser(send, context.getString(R.string.build_share))
        }
    }

    /** Null if it isn't a build, or can't be read. */
    suspend fun read(context: Context, uri: Uri): LookFile? = withContext(Dispatchers.IO) {
        attempt {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(LookFile.MAX_BYTES + 1)
                var size = 0
                while (size < buffer.size) {
                    val read = input.read(buffer, size, buffer.size - size)
                    if (read < 0) break
                    size += read
                }
                if (size > LookFile.MAX_BYTES) null else LookFile.read(String(buffer, 0, size))
            }
        }
    }

    /** The app that has the file can fail in any way. */
    private inline fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
