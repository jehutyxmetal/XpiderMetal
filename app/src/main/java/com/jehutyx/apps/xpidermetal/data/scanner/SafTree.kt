package com.jehutyx.apps.xpidermetal.data.scanner

import android.content.ContentResolver
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** What is inside an authorized folder, for moving files around in it. Paths are like those of the library. */
abstract class SafTree internal constructor(rootHint: String) {
    class Entry(val id: String, val name: String, val isDirectory: Boolean)

    private val rootPath = SafFolderManager.normalizePath(rootHint)
    abstract val rootId: String

    abstract fun uriOf(id: String): Uri
    abstract fun list(folderId: String): List<Entry>

    /**
     * Any file, asking first for that one alone: a folder can have thousands. The id keeps the case of [name],
     * so it is not to be compared with those of [list].
     */
    abstract fun lookUp(folderId: String, name: String): Uri?
    fun createFile(folderId: String, name: String): Uri? = createFileId(folderId, name)?.let(::uriOf)

    /** Null if it could not be created, or if it was already there. */
    abstract fun createFileId(folderId: String, name: String): String?
    abstract fun openInput(id: String): InputStream
    abstract fun openOutput(id: String): OutputStream

    /** The file itself, which the app may still not be allowed to read. Null if it isn't in the storage of the phone. */
    abstract fun fileOf(id: String): File?

    /** @return its id, or null if it could not be created. */
    protected abstract fun createFolder(parentId: String, name: String): String?

    /** @return its new id, as it depends on the name. */
    abstract fun rename(id: String, name: String): String
    abstract fun move(id: String, fromFolderId: String, toFolderId: String): String
    abstract fun deleteFolder(id: String)

    /** For good, and with all that a folder has inside. */
    abstract fun deleteForever(id: String): Boolean

    /** Null if it doesn't exist. Shared storage ignores case. */
    fun findFolder(path: String): String? = findFolder(rootId, segmentsOf(path))

    fun findFolder(parentId: String, segments: List<String>): String? = segments.fold(parentId as String?) { parent, name ->
        parent?.let { id -> list(id).find { it.isDirectory && it.name.equals(name, ignoreCase = true) }?.id }
    }

    fun findOrCreateFolder(path: String): String = findOrCreateFolder(rootId, segmentsOf(path))

    fun findOrCreateFolder(parentId: String, segments: List<String>): String = segments.fold(parentId) { parent, name ->
        val existing = list(parent).find { it.name.equals(name, ignoreCase = true) }
        when {
            existing == null -> createFolder(parent, name) ?: throw IOException("Could not create $name")
            existing.isDirectory -> existing.id
            else -> throw IOException("$name is a file")
        }
    }

    fun findFile(folderId: String, name: String): Entry? =
        list(folderId).find { !it.isDirectory && it.name.equals(name, ignoreCase = true) }

    /** This folder and those above it that are left with nothing at all inside. Never the authorized one. */
    fun removeEmptyFolders(path: String) {
        val segments = segmentsOf(path)
        for (depth in segments.size downTo 1) {
            val folder = (listOf(rootPath) + segments.take(depth)).filter { it.isNotEmpty() }.joinToString("/")
            val id = findFolder(folder) ?: continue
            if (list(id).isNotEmpty()) return
            try {
                deleteFolder(id)
            } catch (_: FileNotFoundException) {
                return
            }
        }
    }

    private fun segmentsOf(path: String): List<String> {
        val normalized = SafFolderManager.normalizePath(path)
        require(rootPath.isEmpty() || normalized == rootPath || normalized.startsWith("$rootPath/")) { "Outside of the authorized folder" }
        return normalized.removePrefix(rootPath).split('/').filter { it.isNotBlank() }
    }

    companion object {
        operator fun invoke(resolver: ContentResolver, folder: SafFolder): SafTree =
            if (folder.isFullAccess) {
                FileTree(File(requireNotNull(Uri.parse(folder.treeUri).path)), folder.relativePathHint)
            } else {
                DocumentTree(resolver, folder)
            }
    }
}

/** A folder that the user chose, through Android's own file manager. */
private class DocumentTree(private val resolver: ContentResolver, folder: SafFolder) : SafTree(folder.relativePathHint) {
    private val treeUri = Uri.parse(folder.treeUri)
    override val rootId: String = DocumentsContract.getTreeDocumentId(treeUri)

    override fun uriOf(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)

    override fun lookUp(folderId: String, name: String): Uri? {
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

    override fun createFileId(folderId: String, name: String): String? =
        DocumentsContract.createDocument(resolver, uriOf(folderId), "application/octet-stream", name)?.let(DocumentsContract::getDocumentId)

    override fun openInput(id: String): InputStream = resolver.openInputStream(uriOf(id)) ?: throw IOException("Could not read the file")

    override fun openOutput(id: String): OutputStream =
        resolver.openOutputStream(uriOf(id), "wt") ?: throw IOException("Could not write the file")

    override fun fileOf(id: String): File? {
        if (treeUri.authority != EXTERNAL_STORAGE) return null
        val volume = id.substringBefore(':')
        val storage = if (volume == "primary") Environment.getExternalStorageDirectory() else File("/storage", volume)
        return File(storage, id.substringAfter(':', ""))
    }

    override fun deleteForever(id: String): Boolean = DocumentsContract.deleteDocument(resolver, uriOf(id))

    override fun createFolder(parentId: String, name: String): String? =
        DocumentsContract.createDocument(resolver, uriOf(parentId), Document.MIME_TYPE_DIR, name)?.let(DocumentsContract::getDocumentId)

    override fun list(folderId: String): List<Entry> {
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

    override fun rename(id: String, name: String): String {
        val renamed = DocumentsContract.renameDocument(resolver, uriOf(id), name)
        return if (renamed == null) id else DocumentsContract.getDocumentId(renamed)
    }

    override fun move(id: String, fromFolderId: String, toFolderId: String): String =
        DocumentsContract.moveDocument(resolver, uriOf(id), uriOf(fromFolderId), uriOf(toFolderId))
            ?.let(DocumentsContract::getDocumentId) ?: throw IOException("Could not move the file")

    override fun deleteFolder(id: String) {
        DocumentsContract.deleteDocument(resolver, uriOf(id))
    }

    private companion object {
        const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
    }
}

/** The files themselves, when the app can reach all of them. An id is the path. */
internal class FileTree(root: File, rootHint: String) : SafTree(rootHint) {
    override val rootId: String = root.path

    override fun uriOf(id: String): Uri = Uri.fromFile(File(id))

    override fun list(folderId: String): List<Entry> =
        File(folderId).listFiles()?.map { Entry(it.path, it.name, it.isDirectory) } ?: throw IOException("Could not read the folder")

    override fun lookUp(folderId: String, name: String): Uri? = File(folderId, name).takeIf { it.isFile }?.let { uriOf(it.path) }

    override fun createFileId(folderId: String, name: String): String? = File(folderId, name).takeIf { it.createNewFile() }?.path

    override fun openInput(id: String): InputStream = File(id).inputStream()

    override fun openOutput(id: String): OutputStream = File(id).outputStream()

    override fun fileOf(id: String): File = File(id)

    override fun deleteForever(id: String): Boolean = File(id).deleteRecursively()

    override fun createFolder(parentId: String, name: String): String? = File(parentId, name).takeIf { it.mkdir() }?.path

    override fun rename(id: String, name: String): String = File(id).let { it.goTo(File(it.parentFile, name)) }

    override fun move(id: String, fromFolderId: String, toFolderId: String): String = File(id).let { it.goTo(File(toFolderId, it.name)) }

    /** Without the check the other file would be lost. */
    private fun File.goTo(target: File): String {
        if (target.exists() || !renameTo(target)) throw IOException("Could not move $name")
        return target.path
    }

    override fun deleteFolder(id: String) {
        // Only if it is empty
        File(id).delete()
    }
}
