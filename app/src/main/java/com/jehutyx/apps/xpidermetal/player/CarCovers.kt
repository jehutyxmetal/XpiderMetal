package com.jehutyx.apps.xpidermetal.player

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.ui.components.appLogoCover
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * The covers of the lists in the car, as a dot matrix. Android Auto draws those lists and loads the pictures by itself,
 * so it gets an address of [CarCoverProvider] for each one.
 */
object CarCovers {
    private const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.covers"
    private const val FOLDER = "dots"

    /** Only what is here can be asked for, never any other address. */
    private val originals = ConcurrentHashMap<String, String>()

    /** By the original address: there are as many as albums, and each one is asked for by all its songs. */
    private val uris = ConcurrentHashMap<String, Uri>()

    fun uriOf(original: String?): Uri = uris.getOrPut(original.orEmpty()) { newUri(original.orEmpty()) }

    private fun newUri(address: String): Uri {
        val key = MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        originals[key] = address
        return Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(FOLDER).appendPath(key).build()
    }

    /** The cover before the dots, or the same [uri] if it isn't one of these. Empty for a song without a cover. */
    fun originalOf(uri: Uri): Uri = if (uri.authority == AUTHORITY) Uri.parse(addressOf(uri).orEmpty()) else uri

    /** Empty for a song without a cover, and null if it is unknown. */
    internal fun addressOf(uri: Uri): String? = uri.lastPathSegment?.let(originals::get)

    /** Where the drawn ones are kept, since the car asks for them again whenever it shows a list. */
    internal fun folder(context: Context) = File(context.cacheDir, "car_covers")

    /** The address of a cover stays the same when the image changes. */
    fun forgetDrawn(context: Context) {
        folder(context).deleteRecursively()
    }

    /** The provider is closed to the other apps. */
    fun allowReading(context: Context, packageName: String) = context.grantUriPermission(
        packageName,
        Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(FOLDER).build(),
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
    )
}

class CarCoverProvider : ContentProvider() {

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context
        val address = CarCovers.addressOf(uri)
        if (mode != "r" || context == null || address == null) throw FileNotFoundException(uri.toString())
        val folder = CarCovers.folder(context)
        val drawn = File(folder, "${uri.lastPathSegment}.png")
        // Not forever, in case another app changes the image
        if (System.currentTimeMillis() - drawn.lastModified() in 0 until KEPT_MS) {
            runCatching { return ParcelFileDescriptor.open(drawn, ParcelFileDescriptor.MODE_READ_ONLY) }
        }
        val cover = runBlocking { load(context, address) }
        folder.mkdirs()
        val file = File.createTempFile("cover", ".tmp", folder)
        try {
            file.outputStream().use {
                DotMatrixArt.draw(cover ?: appLogoCover(context, CELLS * 4), CELLS, isDimmedForText = false)
                    .compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            val opened = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            // The logo is not kept in place of one that could not be loaded this time
            if (cover != null) file.renameTo(drawn)
            return opened
        } finally {
            // It can still be read until it is closed. Nothing is left here if it has its final name
            file.delete()
        }
    }

    private suspend fun load(context: Context, address: String): Bitmap? {
        if (address.isEmpty()) return null
        val request = ImageRequest.Builder(context).data(address).allowHardware(false).size(CELLS * 4).build()
        return context.imageLoader.execute(request).drawable?.toBitmap()
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/png"
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    private companion object {
        /** Few enough to tell the dots apart in a small cover. */
        const val CELLS = 48
        const val KEPT_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
