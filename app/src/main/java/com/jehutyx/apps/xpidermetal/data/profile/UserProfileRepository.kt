package com.jehutyx.apps.xpidermetal.data.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jehutyx.apps.xpidermetal.data.prefs.settingsDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Who uses the app. Nobody has to tell it. */
data class UserProfile(val name: String = "", val photo: File? = null, val birthday: LocalDate? = null)

/** Keeps the name and a small copy of the photo: the one that was chosen can be deleted, or be of another app. */
@Singleton
class UserProfileRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val profile: Flow<UserProfile> = context.settingsDataStore.data
        .map { prefs -> Triple(prefs[NAME].orEmpty(), prefs[PHOTO], prefs[BIRTHDAY]) }
        .distinctUntilChanged()
        .map { (name, photo, birthday) ->
            UserProfile(
                name = name,
                photo = photo?.let { File(folder, it) }?.takeIf(File::exists),
                birthday = birthday?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            )
        }
        .flowOn(Dispatchers.IO)

    private val folder get() = File(context.filesDir, "profile")

    suspend fun setName(name: String) {
        context.settingsDataStore.edit { if (name.isBlank()) it -= NAME else it[NAME] = name.trim().take(MAX_NAME) }
    }

    /** Returns false if it is not a picture that can be read. */
    suspend fun setPhoto(uri: Uri): Boolean = keep { ImageDecoder.createSource(context.contentResolver, uri) }

    suspend fun removePhoto() = replaceWith(null)

    /** The photo as text, for the backups. */
    suspend fun photoToSave(): String? = withContext(Dispatchers.IO) {
        profile.first().photo?.let { runCatching { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }.getOrNull() }
    }

    suspend fun restorePhoto(saved: String): Boolean =
        keep { ImageDecoder.createSource(ByteBuffer.wrap(Base64.decode(saved, Base64.NO_WRAP))) }

    private suspend fun keep(open: () -> ImageDecoder.Source): Boolean = withContext(Dispatchers.IO) {
        val bitmap = runCatching { decode(open()) }.getOrNull() ?: return@withContext false
        // Another name each time, or the one before would still be shown
        val file = File(folder, "${UUID.randomUUID()}.jpg")
        val isWritten = runCatching {
            folder.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        }.getOrDefault(false)
        bitmap.recycle()
        if (isWritten) replaceWith(file) else file.delete()
        isWritten
    }

    /** The square in the middle. It also puts the photos of the camera upright. */
    private fun decode(source: ImageDecoder.Source): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val shortest = minOf(info.size.width, info.size.height)
        val side = minOf(shortest, SIDE)
        val width = (info.size.width.toFloat() * side / shortest).roundToInt().coerceAtLeast(side)
        val height = (info.size.height.toFloat() * side / shortest).roundToInt().coerceAtLeast(side)
        decoder.setTargetSize(width, height)
        val left = (width - side) / 2
        val top = (height - side) / 2
        decoder.crop = Rect(left, top, left + side, top + side)
    }

    private suspend fun replaceWith(file: File?) {
        context.settingsDataStore.edit { if (file == null) it -= PHOTO else it[PHOTO] = file.name }
        withContext(Dispatchers.IO) { folder.listFiles()?.filter { it != file }?.forEach(File::delete) }
    }

    companion object {
        const val MAX_NAME = 40

        /** The name of a file of this phone: the backups carry the photo itself. */
        const val PHOTO_KEY = "user_photo"
        private val NAME = stringPreferencesKey("user_name")
        private val PHOTO = stringPreferencesKey(PHOTO_KEY)

        /** AppSettingsRepository writes it. */
        private val BIRTHDAY = stringPreferencesKey("birthday")
        private const val SIDE = 512
        private const val QUALITY = 88
    }
}
