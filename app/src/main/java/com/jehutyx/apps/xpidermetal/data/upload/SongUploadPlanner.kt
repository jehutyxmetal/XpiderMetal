package com.jehutyx.apps.xpidermetal.data.upload

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.jehutyx.apps.xpidermetal.core.model.SftpLibrary
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.EncodingRepair
import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import com.jehutyx.apps.xpidermetal.data.sftp.SftpConnection
import com.jehutyx.apps.xpidermetal.data.sftp.SftpFailure
import com.jehutyx.apps.xpidermetal.data.sftp.SftpFile
import com.jehutyx.apps.xpidermetal.data.sftp.SftpUploadException
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** What was found in the server that looks like the song. */
enum class SongConflict {
    /** Uploading replaces the file. */
    SAME_NAME,

    /** Uploading leaves both. */
    SIMILAR,

    /** In another folder: uploading leaves both. */
    IN_JELLYFIN
}

data class SongUpload(
    val track: Track,
    /** Both inside the library, without a slash at the start. */
    val folder: String,
    val fileName: String,
    val conflict: SongConflict? = null,
    /** The file in the way, for the first two conflicts. */
    val existingName: String = "",
    /** The same file is already there. */
    val isAlreadyThere: Boolean = false
) {
    val path: String get() = "$folder/$fileName"
}

/** Decides where each song goes. Only reads: nothing changes in the server. */
class SongUploadPlanner @Inject constructor(@ApplicationContext private val context: Context) {

    fun plan(connection: SftpConnection, library: SftpLibrary, tracks: List<Track>): List<SongUpload> {
        val folders = HashMap<String, List<SftpFile>>()
        fun list(path: String) = folders.getOrPut(path) { connection.list(path).orEmpty() }

        /** The name of the folder to use inside [parent]. */
        fun folderFor(parent: String, name: String): String {
            val existing = list(parent).filter { it.isFolder }.map { it.name }
            return UploadPaths.findFolder(existing, name) ?: UploadPaths.cleanName(name)
        }

        folders[library.path] = connection.list(library.path) ?: throw SftpUploadException(SftpFailure.NO_FOLDER, library.path)
        val used = HashSet<String>()
        return tracks.map { track ->
            val artist = folderFor(library.path, EncodingRepair.repair(albumArtistOf(track)))
            val album = folderFor("${library.path}/$artist", EncodingRepair.repair(track.album))
            val folder = "$artist/$album"
            val fileName = unique(folder, UploadPaths.cleanFileName(track.fileName), used)
            val files = list("${library.path}/$folder").filterNot { it.isFolder }
            val same = files.find { it.name == fileName } ?: files.find { it.name.equals(fileName, ignoreCase = true) }
            val similar = if (same == null) UploadPaths.findSimilar(files.map { it.name }, fileName) else null
            SongUpload(
                track = track,
                folder = folder,
                // As it is there, to replace it instead of leaving two that only differ in capital letters
                fileName = same?.name ?: fileName,
                conflict = when {
                    same != null -> SongConflict.SAME_NAME
                    similar != null -> SongConflict.SIMILAR
                    track.isInJellyfin -> SongConflict.IN_JELLYFIN
                    else -> null
                },
                existingName = same?.name ?: similar.orEmpty(),
                isAlreadyThere = same != null && same.sizeBytes == track.sizeBytes
            )
        }
    }

    /** Two songs of the phone, from different folders, can have the same name. */
    private fun unique(folder: String, fileName: String, used: MutableSet<String>): String {
        var candidate = fileName
        var number = 2
        while (!used.add("$folder/$candidate".lowercase())) {
            candidate = "${fileName.substringBeforeLast('.')} (${number++}).${fileName.substringAfterLast('.')}"
        }
        return candidate
    }

    /** Otherwise the songs with a guest would go to a folder of their own. */
    private fun albumArtistOf(track: Track): String {
        val stored = runCatching {
            context.contentResolver.query(
                Uri.parse(track.contentUri), arrayOf(MediaStore.Audio.AudioColumns.ALBUM_ARTIST), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return stored?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING } ?: track.artist
    }
}
