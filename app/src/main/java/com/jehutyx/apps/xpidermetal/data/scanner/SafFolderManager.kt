package com.jehutyx.apps.xpidermetal.data.scanner

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.SafFolderDao
import com.jehutyx.apps.xpidermetal.data.db.SafFolderEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the app can write: any folder with full access to the files, or else those that the user chooses (SAF).
 * Resolves track folders and sibling .lrc files within user-granted document trees.
 */
@Singleton
class SafFolderManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safFolderDao: SafFolderDao
) {
    private val _hasFullAccess = MutableStateFlow(readFullAccess())

    /** Whether the user lets the app change any file, so that no folder has to be chosen. */
    val hasFullAccess: StateFlow<Boolean> = _hasFullAccess.asStateFlow()

    /** Android doesn't tell when it changes. */
    fun refreshFullAccess() {
        _hasFullAccess.value = readFullAccess()
    }

    private fun readFullAccess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    fun observeSafFolders(): Flow<List<SafFolder>> =
        combine(safFolderDao.observeFolders(), hasFullAccess) { chosen, _ -> chosen.map { it.toDomain() } + fullAccessFolders() }
            .flowOn(Dispatchers.IO)

    /** The chosen ones, and all of them with [hasFullAccess]. */
    suspend fun getSafFoldersOnce(): List<SafFolder> = withContext(Dispatchers.IO) {
        safFolderDao.getFoldersOnce().map { it.toDomain() } + fullAccessFolders()
    }

    /** Those at the beginning of each storage, such as Music, and not the storage itself: songs are never moved out of them. */
    private fun fullAccessFolders(): List<SafFolder> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !readFullAccess()) return emptyList()
        return context.getSystemService(StorageManager::class.java).storageVolumes
            .mapNotNull { it.directory }
            .flatMap { storage -> storage.listFiles().orEmpty().filter { it.isDirectory && !it.isHidden && it.name != "Android" } }
            .map { SafFolder(Uri.fromFile(it).toString(), it.name, it.name, addedAtMs = 0L) }
    }

    suspend fun persistTreeGrant(treeUri: Uri): SafFolder? = withContext(Dispatchers.IO) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }

        val docTree = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext null
        val displayName = docTree.name ?: treeUri.lastPathSegment ?: "Music"
        val relativeHint = extractRelativePathHint(treeUri)

        val entity = SafFolderEntity(
            treeUri = treeUri.toString(),
            displayName = displayName,
            relativePathHint = relativeHint
        )
        safFolderDao.upsertFolder(entity)
        entity.toDomain()
    }

    suspend fun revokeTreeGrant(treeUriString: String) = withContext(Dispatchers.IO) {
        val uri = Uri.parse(treeUriString)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
        safFolderDao.deleteFolder(treeUriString)
    }

    fun hasWriteAccessForFolder(folderPath: String, grantedFolders: List<SafFolder>): Boolean {
        val normalized = normalizePath(folderPath)
        return grantedFolders.any { folder ->
            val hint = normalizePath(folder.relativePathHint)
            hint.isEmpty() || normalized == hint || normalized.startsWith("$hint/")
        }
    }

    /** The folder of a song inside an authorized one. [DocumentFile] is not used for it: it asks for the name of each file. */
    class TrackFolder internal constructor(private val tree: SafTree, private val id: String) {
        fun find(name: String): Uri? = runCatching { tree.lookUp(id, name) }.getOrNull()

        fun create(name: String): Uri? = runCatching { tree.createFile(id, name) }.getOrNull()
    }

    /** Null if it is not authorized, or can't be read. */
    suspend fun resolveTrackDirectory(track: Track): TrackFolder? = withContext(Dispatchers.IO) {
        // The path doesn't tell the storage of the phone from its SD card, which can have the same folder
        val folders = grantsFor(track.folderPath, getSafFoldersOnce()).asSequence().mapNotNull { grant ->
            runCatching {
                val tree = SafTree(context.contentResolver, grant)
                tree.findFolder(track.folderPath)?.let { TrackFolder(tree, it) }
            }.getOrNull()
        }
        folders.firstOrNull { it.find(track.fileName) != null } ?: folders.firstOrNull()
    }

    fun deleteDocument(uri: Uri): Boolean = runCatching {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            File(requireNotNull(uri.path)).delete()
        } else {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        }
    }.getOrDefault(false)

    /** Lists each folder once, so scanning a big library doesn't list it again for every track. */
    suspend fun createLrcIndex(): LrcIndex = LrcIndex(getSafFoldersOnce())

    data class LrcEntry(val uri: Uri, val modifiedMs: Long)

    sealed interface LrcLookup {
        /** The folder is not authorized or could not be listed: nothing is known about the .lrc. */
        data object Unknown : LrcLookup
        data object Missing : LrcLookup
        data class Found(val entry: LrcEntry) : LrcLookup
    }

    inner class LrcIndex internal constructor(private val granted: List<SafFolder>) {
        private inner class Child(val documentId: String, val isDirectory: Boolean, val modifiedMs: Long)

        private val listings = HashMap<Pair<String, String>, Map<String, Child>?>()

        private val fileListings = HashMap<File, Map<String, File>?>()

        fun find(folderPath: String, audioFileName: String): LrcLookup =
            grantsFor(folderPath, granted).asSequence()
                .map { if (it.isFullAccess) findFile(folderPath, audioFileName, it) else findDocument(folderPath, audioFileName, it) }
                .firstOrNull { it != LrcLookup.Unknown } ?: LrcLookup.Unknown

        private fun findFile(folderPath: String, audioFileName: String, grant: SafFolder): LrcLookup {
            val root = File(Uri.parse(grant.treeUri).path ?: return LrcLookup.Unknown)
            val folder = pathInsideGrant(folderPath, grant).fold(root, ::File)
            val files = fileListings.getOrPut(folder) { folder.listFiles()?.associateBy { it.name.lowercase() } }
            // Without the song it is the same folder of another storage
            if (files == null || audioFileName.lowercase() !in files) return LrcLookup.Unknown
            val lrc = files[audioFileName.substringBeforeLast('.').lowercase() + ".lrc"] ?: return LrcLookup.Missing
            return LrcLookup.Found(LrcEntry(Uri.fromFile(lrc), lrc.lastModified()))
        }

        private fun findDocument(folderPath: String, audioFileName: String, grant: SafFolder): LrcLookup {
            val treeUri = Uri.parse(grant.treeUri)
            var documentId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return LrcLookup.Unknown
            for (segment in pathInsideGrant(folderPath, grant)) {
                val child = (list(treeUri, documentId) ?: return LrcLookup.Unknown)[segment.lowercase()]
                    ?.takeIf { it.isDirectory } ?: return LrcLookup.Unknown
                documentId = child.documentId
            }
            val files = list(treeUri, documentId) ?: return LrcLookup.Unknown
            val lrc = files[audioFileName.substringBeforeLast('.').lowercase() + ".lrc"]
                ?: return LrcLookup.Missing
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, lrc.documentId)
            return LrcLookup.Found(LrcEntry(uri, lrc.modifiedMs))
        }

        /** Children by lowercase name (shared storage ignores case), or null if they can't be read. */
        private fun list(treeUri: Uri, documentId: String): Map<String, Child>? =
            listings.getOrPut(treeUri.toString() to documentId) {
                runCatching {
                    context.contentResolver.query(
                        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId),
                        arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE,
                            DocumentsContract.Document.COLUMN_LAST_MODIFIED
                        ),
                        null, null, null
                    )?.use { cursor ->
                        buildMap {
                            while (cursor.moveToNext()) {
                                val name = cursor.getString(1) ?: continue
                                val isDirectory = cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                                put(name.lowercase(), Child(cursor.getString(0), isDirectory, cursor.getLong(3)))
                            }
                        }
                    }
                }.getOrNull()
            }
    }

    /** The best one first: the files themselves, and then the chosen folder that is closest. */
    private fun grantsFor(folderPath: String, granted: List<SafFolder>): List<SafFolder> =
        granted.filter { hasWriteAccessForFolder(folderPath, listOf(it)) }
            .sortedWith(compareByDescending<SafFolder> { it.isFullAccess }.thenByDescending { it.relativePathHint.length })

    private fun pathInsideGrant(folderPath: String, grant: SafFolder): List<String> =
        normalizePath(folderPath)
            .removePrefix(normalizePath(grant.relativePathHint))
            .split('/')
            .filter { it.isNotBlank() }

    /**
     * Finds a sibling `.lrc` file matching the track's base filename within an authorized SAF tree.
     */
    suspend fun findSiblingLrcFile(track: Track): Uri? = withContext(Dispatchers.IO) {
        resolveTrackDirectory(track)?.find(track.fileName.substringBeforeLast('.') + ".lrc")
    }

    suspend fun readLrcText(lrcUri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(lrcUri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }
        }.getOrNull()
    }

    companion object {
        private val SYNCED_LINE_REGEX = Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?]""")

        fun isSyncedLrcContent(content: String): Boolean =
            SYNCED_LINE_REGEX.containsMatchIn(content)

        fun extractRelativePathHint(treeUri: Uri): String {
            val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return ""
            // Typical document IDs: "primary:Music/Metal" or "1A2B-3C4D:Music"
            val afterColon = docId.substringAfter(':', missingDelimiterValue = "")
            return normalizePath(afterColon)
        }

        fun normalizePath(path: String): String =
            path.replace('\\', '/').trim().trim('/')
    }
}
