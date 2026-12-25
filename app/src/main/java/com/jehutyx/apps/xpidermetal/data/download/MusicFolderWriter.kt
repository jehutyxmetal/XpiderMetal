package com.jehutyx.apps.xpidermetal.data.download

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Adds songs to the music of the phone. Android lets an app do that without authorizing a folder. */
@Singleton
class MusicFolderWriter @Inject constructor(@ApplicationContext private val context: Context) {
    private val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Whether there is a song with that [name], in any format. */
    fun exists(folder: String, name: String): Boolean = context.contentResolver.query(
        collection,
        arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
        "${MediaStore.Audio.Media.RELATIVE_PATH} = ? COLLATE NOCASE",
        arrayOf("$folder/"),
        null
    )?.use { cursor ->
        generateSequence { if (cursor.moveToNext()) cursor.getString(0).orEmpty() else null }
            .any { it.substringBeforeLast('.').equals(name, ignoreCase = true) }
    } ?: false

    /** Nobody sees the file until it is whole. */
    fun save(source: File, folder: String, fileName: String) {
        val resolver = context.contentResolver
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.'))
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
            put(MediaStore.Audio.Media.MIME_TYPE, type?.takeIf { it.startsWith("audio/") } ?: "audio/*")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Could not create the file")
        var isSaved = false
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Could not write the file")
            output.use { target -> source.inputStream().use { it.copyTo(target) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            isSaved = true
        } finally {
            if (!isSaved) resolver.delete(uri, null, null)
        }
    }
}
