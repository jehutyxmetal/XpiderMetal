package com.jehutyx.apps.xpidermetal.data.lyrics

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Opens a document by its URI string. The output stream must truncate the existing content. */
interface DocumentOpener {
    fun openInput(uri: String): InputStream?
    fun openOutput(uri: String): OutputStream?
}

enum class AudioWriteFailure {
    /** A previous failed write still has to be restored; the document was not touched. */
    RESTORE_PENDING,
    /** The document was not touched. */
    BACKUP_FAILED,
    ORIGINAL_RESTORED,
    /** The document may be damaged; its backup is restored by [SafeFileReplacer.recoverPending]. */
    BACKUP_KEPT
}

class AudioWriteException(val failure: AudioWriteFailure, cause: Throwable? = null) :
    IOException(failure.name, cause)

/**
 * Overwrites a document in place without ever leaving the user with a damaged file.
 *
 * SAF has no atomic replace, so the original is first copied to [backupDir]. The backup is only
 * dropped once the document has been read back and matches the new content. If the write fails, the
 * original is restored right away; if the process dies, [recoverPending] restores it on next launch.
 *
 * [backupDir] must be persistent storage, not the cache. Not thread-safe: callers serialize access.
 */
class SafeFileReplacer(
    private val backupDir: File,
    private val opener: DocumentOpener
) {
    /**
     * Call [recoverPending] before deriving [newContent] from the document.
     * @throws AudioWriteException if the document could not be replaced.
     */
    fun replace(uri: String, newContent: File) {
        val key = keyOf(uri)
        val backup = File(backupDir, "$key.bak")
        val journal = File(backupDir, "$key.journal")
        // A backup left for this document is the only good copy of it: never overwrite it
        if (journal.exists()) {
            throw AudioWriteException(AudioWriteFailure.RESTORE_PENDING)
        }

        val newHash = newContent.inputStream().use(::sha256)
        try {
            backupDir.mkdirs()
            copyDocumentTo(uri, backup)
            val originalHash = backup.inputStream().use(::sha256)
            if (hashOf(uri) != originalHash) throw IOException("Backup does not match the original")
            writeJournal(journal, listOf(uri, originalHash, newHash))
        } catch (e: Exception) {
            // The original has not been touched yet
            journal.delete()
            backup.delete()
            throw AudioWriteException(AudioWriteFailure.BACKUP_FAILED, e)
        }

        try {
            writeDocument(uri, newContent)
            if (hashOf(uri) != newHash) throw IOException("Written file does not match the new content")
        } catch (e: Exception) {
            val restored = restore(uri, backup)
            if (restored) discard(journal, backup)
            throw AudioWriteException(
                if (restored) AudioWriteFailure.ORIGINAL_RESTORED else AudioWriteFailure.BACKUP_KEPT,
                e
            )
        }
        discard(journal, backup)
    }

    /** Whether the document still has to be restored, because [recoverPending] could not. */
    fun isPending(uri: String): Boolean = File(backupDir, "${keyOf(uri)}.journal").exists()

    /** Finishes any replacement interrupted by a crash. Keeps the backup if the document is unreachable. */
    fun recoverPending() {
        val files = backupDir.listFiles().orEmpty()
        for (journal in files.filter { it.extension == "journal" }) {
            val backup = File(backupDir, "${journal.nameWithoutExtension}.bak")
            val (uri, originalHash, newHash) = runCatching { journal.readLines() }.getOrNull()
                ?.takeIf { it.size == 3 } ?: continue
            val currentHash = runCatching { hashOf(uri) }.getOrNull()
            if (currentHash == newHash || currentHash == originalHash) {
                discard(journal, backup)
                continue
            }
            val backupIsGood = runCatching { backup.inputStream().use(::sha256) }.getOrNull() == originalHash
            if (backupIsGood && restore(uri, backup)) discard(journal, backup)
        }
        // Without a journal the document was never touched, so these are leftovers
        files.filter { it.extension != "journal" && !File(backupDir, "${it.nameWithoutExtension}.journal").exists() }
            .forEach { it.delete() }
    }

    private fun restore(uri: String, backup: File): Boolean = runCatching {
        writeDocument(uri, backup)
        hashOf(uri) == backup.inputStream().use(::sha256)
    }.getOrDefault(false)

    private fun discard(journal: File, backup: File) {
        // Journal first: a backup without a journal is harmless, the opposite is not
        if (journal.delete()) backup.delete()
    }

    private fun writeJournal(journal: File, lines: List<String>) {
        val tmp = File(backupDir, "${journal.nameWithoutExtension}.tmp")
        tmp.outputStream().use {
            it.write(lines.joinToString("\n").toByteArray())
            it.fd.sync()
        }
        if (!tmp.renameTo(journal)) throw IOException("Could not write the journal")
    }

    private fun copyDocumentTo(uri: String, target: File) {
        val input = opener.openInput(uri) ?: throw IOException("Could not open the original")
        input.use { source ->
            target.outputStream().use {
                source.copyTo(it)
                it.fd.sync()
            }
        }
        if (target.length() == 0L) throw IOException("The original is empty")
    }

    private fun writeDocument(uri: String, content: File) {
        val output = opener.openOutput(uri) ?: throw IOException("Could not open the document for writing")
        output.use { out ->
            content.inputStream().use { it.copyTo(out) }
            out.flush()
        }
    }

    private fun keyOf(uri: String): String = sha256(uri.byteInputStream()).take(32)

    private fun hashOf(uri: String): String =
        (opener.openInput(uri) ?: throw IOException("Could not read the document back")).use(::sha256)

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
