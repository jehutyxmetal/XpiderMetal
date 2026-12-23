package com.xpidermetal.app.data.scanner

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.xpidermetal.app.core.model.SafFolder
import java.io.FileNotFoundException
import java.io.IOException

/** What is inside an authorized folder, for moving files around in it. Paths are like those of the library. */
class SafTree(private val resolver: ContentResolver, folder: SafFolder) {
    class Entry(val id: String, val name: String, val isDirectory: Boolean)

    private val treeUri = Uri.parse(folder.treeUri)
    private val rootPath = SafFolderManager.normalizePath(folder.relativePathHint)
    private val rootId: String = DocumentsContract.getTreeDocumentId(treeUri)

    fun uriOf(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)

    /** Null if it doesn't exist. Shared storage ignores case. */
    fun findFolder(path: String): String? = segmentsOf(path).fold(rootId as String?) { parent, name ->
        parent?.let { id -> list(id).find { it.isDirectory && it.name.equals(name, ignoreCase = true) }?.id }
    }

    fun findOrCreateFolder(path: String): String = segmentsOf(path).fold(rootId) { parent, name ->
        val existing = list(parent).find { it.name.equals(name, ignoreCase = true) }
        when {
            existing == null -> DocumentsContract.createDocument(resolver, uriOf(parent), Document.MIME_TYPE_DIR, name)
                ?.let(DocumentsContract::getDocumentId) ?: throw IOException("Could not create $name")
            existing.isDirectory -> existing.id
            else -> throw IOException("$name is a file")
        }
    }

    fun findFile(folderId: String, name: String): Entry? =
        list(folderId).find { !it.isDirectory && it.name.equals(name, ignoreCase = true) }

    /**
     * Any file, asking first for that one alone: a folder can have thousands. The id keeps the case of [name],
     * so it is not to be compared with those of [list].
     */
    fun lookUp(folderId: String, name: String): Uri? {
        if (treeUri.authority == EXTERNAL_STORAGE) {
            // There an id is the volume and the path
            val id = if (folderId.endsWith(':')) folderId + name else "$folderId/$name"
            if (exists(id)) return uriOf(id)
            // The folder answers and the file doesn't: it is not there
            if (exists(folderId)) return null
        }
        return findFile(folderId, name)?.let { uriOf(it.id) }
    }

    private fun exists(id: String): Boolean = runCatching {
        resolver.query(uriOf(id), arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() }
    }.getOrNull() == true

    fun createFile(folderId: String, name: String): Uri? =
        DocumentsContract.createDocument(resolver, uriOf(folderId), "application/octet-stream", name)

    fun list(folderId: String): List<Entry> {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        return resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId), columns, null, null, null)
            ?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(Entry(cursor.getString(0), cursor.getString(1).orEmpty(), cursor.getString(2) == Document.MIME_TYPE_DIR))
                    }
                }
            } ?: throw IOException("Could not read the folder")
    }

    /** @return its new id, as it depends on the name. */
    fun rename(id: String, name: String): String {
        val renamed = DocumentsContract.renameDocument(resolver, uriOf(id), name)
        return if (renamed == null) id else DocumentsContract.getDocumentId(renamed)
    }

    fun move(id: String, fromFolderId: String, toFolderId: String): String =
        DocumentsContract.moveDocument(resolver, uriOf(id), uriOf(fromFolderId), uriOf(toFolderId))
            ?.let(DocumentsContract::getDocumentId) ?: throw IOException("Could not move the file")

    /** This folder and those above it that are left with nothing at all inside. Never the authorized one. */
    fun removeEmptyFolders(path: String) {
        val segments = segmentsOf(path)
        for (depth in segments.size downTo 1) {
            val folder = (listOf(rootPath) + segments.take(depth)).filter { it.isNotEmpty() }.joinToString("/")
            val id = findFolder(folder) ?: continue
            if (list(id).isNotEmpty()) return
            try {
                DocumentsContract.deleteDocument(resolver, uriOf(id))
            } catch (_: FileNotFoundException) {
                return
            }
        }
    }

    private companion object {
        const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
    }

    private fun segmentsOf(path: String): List<String> {
        val normalized = SafFolderManager.normalizePath(path)
        require(rootPath.isEmpty() || normalized == rootPath || normalized.startsWith("$rootPath/")) { "Outside of the authorized folder" }
        return normalized.removePrefix(rootPath).split('/').filter { it.isNotBlank() }
    }
}
