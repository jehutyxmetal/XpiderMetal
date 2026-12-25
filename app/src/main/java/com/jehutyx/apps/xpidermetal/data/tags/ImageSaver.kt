package com.jehutyx.apps.xpidermetal.data.tags

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Adds images to the gallery of the phone. */
@Singleton
class ImageSaver @Inject constructor(@ApplicationContext private val context: Context) {

    /** @return the folder where it is */
    @Throws(IOException::class)
    suspend fun save(bytes: ByteArray, name: String): String = withContext(Dispatchers.IO) {
        val isPng = bytes.size > 1 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, UploadPaths.cleanName(name) + if (isPng) ".png" else ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, if (isPng) "image/png" else "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, FOLDER)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        var isSaved = false
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("Could not create the image")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Could not write the image")
            output.use { it.write(bytes) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            isSaved = true
        } finally {
            if (!isSaved) resolver.delete(uri, null, null)
        }
        FOLDER
    }

    private companion object {
        const val FOLDER = "Pictures/XpiderMetal"
    }
}
