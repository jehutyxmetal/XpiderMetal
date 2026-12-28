package com.jehutyx.apps.xpidermetal.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** A picture and its text for other apps. */
internal object PictureShare {
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    /** @param name of the file, without its extension */
    fun chooser(context: Context, title: String, subject: String, text: String, name: String, picture: Bitmap): Intent {
        val send = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)
        try {
            val uri = save(context, name, picture)
            send.setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Also gives the preview of the system the right to read it
            send.clipData = ClipData.newRawUri(null, uri)
        } catch (_: IOException) {
            // Without free space the text is still worth sending
            send.setType("text/plain")
        }
        return Intent.createChooser(send, title)
    }

    private fun save(context: Context, name: String, picture: Bitmap): Uri {
        val folder = File(context.cacheDir, "shared")
        folder.mkdirs()
        // Another app may still be reading the last ones
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        val file = File(folder, "$name.png")
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    }
}
