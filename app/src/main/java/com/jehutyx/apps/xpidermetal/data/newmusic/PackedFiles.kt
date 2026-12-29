package com.jehutyx.apps.xpidermetal.data.newmusic

import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** Something inside of an archive. [size] is null if it doesn't say it. */
data class Packed(val path: String, val isFolder: Boolean, val size: Long? = null)

class PasswordException : IOException()

/** It is not one that can be read. */
class DamagedException(cause: Exception) : IOException(cause)

/** What a compressed file has, from the first one to the last one: many can't be read in another order. */
interface PackedFiles : Closeable {
    /** Null at the end. */
    fun next(): Packed?

    /** Of the last one that [next] gave. @return how many bytes, or -1 at its end */
    fun read(buffer: ByteArray): Int
}

/** ZIP, RAR and 7z. */
class LibArchiveFiles private constructor(private val open: (archive: Long) -> Unit) : PackedFiles {
    /** All the parts, in order. */
    constructor(paths: List<String>) : this({ Archive.readOpenFileNames(it, Array(paths.size) { index -> paths[index].toByteArray() }, BLOCK) })

    constructor(descriptor: Int) : this({ Archive.readOpenFd(it, descriptor, BLOCK) })

    private var archive = 0L
    private val bytes = ByteBuffer.allocateDirect(256 * 1024)

    private fun <T> reading(action: () -> T): T = try {
        action()
    } catch (e: ArchiveException) {
        val isLocked = archive != 0L && Archive.readHasEncryptedEntries(archive) == 1 || LOCKED.any { it in e.message.orEmpty().lowercase() }
        throw if (isLocked) PasswordException() else DamagedException(e)
    }

    override fun next(): Packed? = reading {
        if (archive == 0L) {
            archive = Archive.readNew()
            Archive.setCharset(archive, "UTF-8".toByteArray())
            Archive.readSupportFormatZip(archive)
            Archive.readSupportFormatRar(archive)
            Archive.readSupportFormatRar5(archive)
            Archive.readSupportFormat7zip(archive)
            open(archive)
        }
        while (true) {
            val entry = Archive.readNextHeader(archive)
            if (entry == 0L) return@reading null
            val type = ArchiveEntry.filetype(entry)
            // A link could point to anything
            if (type != ArchiveEntry.AE_IFREG && type != ArchiveEntry.AE_IFDIR) continue
            if (ArchiveEntry.isEncrypted(entry)) throw PasswordException()
            val path = ArchiveEntry.pathnameUtf8(entry) ?: ArchiveEntry.pathname(entry)?.let(::nameOf) ?: continue
            return@reading Packed(path, type == ArchiveEntry.AE_IFDIR || path.endsWith('/'), ArchiveEntry.size(entry).takeIf { ArchiveEntry.sizeIsSet(entry) })
        }
        @Suppress("UNREACHABLE_CODE")
        null
    }

    override fun read(buffer: ByteArray): Int = reading {
        bytes.clear().limit(minOf(buffer.size, bytes.capacity()))
        Archive.readData(archive, bytes)
        bytes.flip()
        val count = bytes.remaining()
        bytes.get(buffer, 0, count)
        if (count == 0) -1 else count
    }

    override fun close() {
        if (archive != 0L) Archive.free(archive)
        archive = 0L
    }

    private companion object {
        const val BLOCK = 64L * 1024
        val LOCKED = listOf("encrypt", "passphrase", "password")

        fun nameOf(bytes: ByteArray): String = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, oldCharset)
        }

        /** That of the ZIP files that are not in UTF-8. */
        val oldCharset: Charset = runCatching { Charset.forName("IBM437") }.getOrDefault(Charsets.ISO_8859_1)
    }
}

/** Where each thing of an archive goes. What it says of itself is not to be trusted. */
object PackedPaths {
    private val JUNK = setOf(".ds_store", "thumbs.db", "desktop.ini")

    /** Always inside of the folder where it is unpacked. Null for what is of no use. */
    fun segments(path: String): List<String>? {
        val names = path.split('/', '\\').filter { it.isNotBlank() && it != "." && it != ".." }
        if (names.isEmpty() || names.first() == "__MACOSX" || names.last().lowercase() in JUNK) return null
        return names.dropLast(1).map(UploadPaths::cleanName) + UploadPaths.cleanFileName(names.last())
    }
}
