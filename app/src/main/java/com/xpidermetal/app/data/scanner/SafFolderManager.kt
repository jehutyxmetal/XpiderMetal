package com.xpidermetal.app.data.scanner

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.xpidermetal.app.core.model.SafFolder
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.db.SafFolderDao
import com.xpidermetal.app.data.db.SafFolderEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Play Store compliant Storage Access Framework (SAF) directory permissions.
 * Resolves track folders and sibling .lrc files within user-granted document trees.
 */
@Singleton
class SafFolderManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safFolderDao: SafFolderDao
) {
    fun observeSafFolders(): Flow<List<SafFolder>> =
        safFolderDao.observeFolders().map { list -> list.map { it.toDomain() } }

    suspend fun getSafFoldersOnce(): List<SafFolder> =
        safFolderDao.getFoldersOnce().map { it.toDomain() }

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

    /**
     * Locates the parent DocumentFile directory for a track inside an authorized SAF tree.
     * Used by Phase 1 scanner (for .lrc discovery) and Phase 2 writer (for .lrc & atomic tag writes).
     */
    suspend fun resolveTrackDirectory(track: Track): DocumentFile? = withContext(Dispatchers.IO) {
        val granted = getSafFoldersOnce()
        val normalizedTrackFolder = normalizePath(track.folderPath)

        val matchingGrant = granted
            .filter { folder ->
                val hint = normalizePath(folder.relativePathHint)
                hint.isEmpty() || normalizedTrackFolder == hint || normalizedTrackFolder.startsWith("$hint/")
            }
            .maxByOrNull { it.relativePathHint.length }
            ?: return@withContext null

        val rootDir = DocumentFile.fromTreeUri(context, Uri.parse(matchingGrant.treeUri))
            ?: return@withContext null

        val grantHint = normalizePath(matchingGrant.relativePathHint)
        val subPath = if (grantHint.isEmpty()) {
            normalizedTrackFolder
        } else {
            normalizedTrackFolder.removePrefix(grantHint).trimStart('/')
        }

        if (subPath.isEmpty()) return@withContext rootDir

        var current: DocumentFile = rootDir
        for (segment in subPath.split('/').filter { it.isNotBlank() }) {
            current = current.findFile(segment) ?: return@withContext null
        }
        current
    }

    /**
     * Finds a sibling `.lrc` file matching the track's base filename within an authorized SAF tree.
     */
    suspend fun findSiblingLrcFile(track: Track): DocumentFile? = withContext(Dispatchers.IO) {
        val dir = resolveTrackDirectory(track) ?: return@withContext null
        val lrcName = track.fileName.substringBeforeLast('.') + ".lrc"
        dir.findFile(lrcName)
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
