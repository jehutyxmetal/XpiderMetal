package com.jehutyx.apps.xpidermetal.data.sftp

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.JSchHostKeyException
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.SftpProgressMonitor
import com.jcraft.jsch.UserInfo
import com.jehutyx.apps.xpidermetal.core.model.SftpAccount
import java.io.Closeable
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

enum class SftpFailure {
    UNREACHABLE,

    /** The first time: the user has to accept the key of the server. */
    UNKNOWN_SERVER,

    /** Not the server that the user accepted. */
    CHANGED_SERVER,
    WRONG_CREDENTIALS,

    /** The private key can't be read, or its password is wrong. */
    INVALID_KEY,
    NO_FOLDER,
    NO_PERMISSION,

    /** The server gave no reason: often there is no space left. */
    WRITE_ERROR
}

/** [serverKey] comes with the failures about the identity of the server, and [path] with those about a file. */
class SftpUploadException(
    val failure: SftpFailure,
    val path: String = "",
    val serverKey: ServerKey? = null,
    cause: Throwable? = null
) : IOException("$failure $path", cause)

/** The public key of a server. [encoded] is what is stored, and [fingerprint] what OpenSSH shows. */
data class ServerKey(val encoded: String, val fingerprint: String) {
    companion object {
        fun of(key: ByteArray): ServerKey {
            val digest = MessageDigest.getInstance("SHA-256").digest(key)
            return ServerKey(
                encoded = Base64.getEncoder().encodeToString(key),
                fingerprint = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
            )
        }
    }
}

data class SftpFile(val name: String, val isFolder: Boolean, val sizeBytes: Long)

/** Blocking: always from a background thread. Everything throws [SftpUploadException] when it fails. */
object SftpClient {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val KEEP_ALIVE_MS = 10_000

    /** At the first address where the accepted server answers. */
    fun connect(account: SftpAccount): SftpConnection {
        val hosts = listOf(account.host, account.awayHost).filter { it.isNotBlank() }.distinct()
        var first: SftpUploadException? = null
        for (host in hosts) {
            try {
                return connect(account, host)
            } catch (e: SftpUploadException) {
                // In another network the address at home can belong to a stranger
                if (e.failure != SftpFailure.UNREACHABLE && e.failure != SftpFailure.CHANGED_SERVER) throw e
                if (first == null || first.failure == SftpFailure.UNREACHABLE) first = e
            }
        }
        throw first ?: SftpUploadException(SftpFailure.UNREACHABLE)
    }

    /** Throws [SftpFailure.INVALID_KEY] unless it can be used with that password. */
    fun checkKey(privateKey: String, passphrase: String) {
        addKey(JSch(), privateKey, passphrase)
    }

    private fun addKey(jsch: JSch, privateKey: String, passphrase: String) {
        try {
            val pair = com.jcraft.jsch.KeyPair.load(jsch, privateKey.toByteArray(), null)
            try {
                if (pair.isEncrypted && !pair.decrypt(passphrase.toByteArray())) throw SftpUploadException(SftpFailure.INVALID_KEY)
            } finally {
                pair.dispose()
            }
            jsch.addIdentity("key", privateKey.toByteArray(), null, passphrase.takeIf { it.isNotEmpty() }?.toByteArray())
        } catch (e: JSchException) {
            throw SftpUploadException(SftpFailure.INVALID_KEY, cause = e)
        }
    }

    private fun connect(account: SftpAccount, host: String): SftpConnection {
        val jsch = JSch()
        val accepted = AcceptedKey(account.hostKey)
        jsch.hostKeyRepository = accepted
        if (account.privateKey.isNotEmpty()) addKey(jsch, account.privateKey, account.passphrase)
        val session = jsch.getSession(account.userName, host, account.port)
        try {
            // The key of the server is checked before the password is sent
            session.setConfig("StrictHostKeyChecking", "yes")
            session.setConfig("PreferredAuthentications", if (account.privateKey.isNotEmpty()) "publickey" else "password,keyboard-interactive")
            if (account.privateKey.isEmpty()) session.setPassword(account.password.toByteArray())
            session.setServerAliveInterval(KEEP_ALIVE_MS)
            session.setServerAliveCountMax(3)
            session.setDaemonThread(true)
            session.connect(CONNECT_TIMEOUT_MS)
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(CONNECT_TIMEOUT_MS)
            return SftpConnection(session, channel)
        } catch (e: JSchException) {
            session.disconnect()
            throw when {
                e is JSchHostKeyException -> SftpUploadException(
                    if (account.hostKey.isEmpty()) SftpFailure.UNKNOWN_SERVER else SftpFailure.CHANGED_SERVER,
                    serverKey = accepted.offered?.let(ServerKey::of),
                    cause = e
                )
                e.message.orEmpty().startsWith("Auth") || e.message.orEmpty().contains("authentication") ->
                    SftpUploadException(SftpFailure.WRONG_CREDENTIALS, cause = e)
                else -> SftpUploadException(SftpFailure.UNREACHABLE, cause = e)
            }
        }
    }

    /** Knows a single key, whatever the address: it is the same server at home and away. */
    private class AcceptedKey(encoded: String) : HostKeyRepository {
        private val accepted = encoded.takeIf { it.isNotEmpty() }?.let(Base64.getDecoder()::decode)

        var offered: ByteArray? = null
            private set

        override fun check(host: String?, key: ByteArray): Int {
            offered = key
            return when {
                accepted == null -> HostKeyRepository.NOT_INCLUDED
                accepted.contentEquals(key) -> HostKeyRepository.OK
                else -> HostKeyRepository.CHANGED
            }
        }

        /** So that the server is asked for that key, and not for another of those it has. */
        override fun getHostKey(host: String?, type: String?): Array<HostKey> =
            accepted?.let { arrayOf(HostKey(host, it)) }?.filter { type == null || it.type == type }?.toTypedArray()
                ?: emptyArray()

        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
        override fun remove(host: String?, type: String?) = Unit
        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
        override fun getKnownHostsRepositoryID() = "accepted"
    }
}

class SftpConnection internal constructor(private val session: Session, private val channel: ChannelSftp) : Closeable {

    /** Null if there is no such folder. */
    fun list(folder: String): List<SftpFile>? = run(folder) {
        // Also fails for a file, which would be listed as itself
        if (statOrNull(folder)?.isDir != true) return@run null
        val files = mutableListOf<SftpFile>()
        channel.ls(escape(folder)) { entry ->
            if (entry.filename != "." && entry.filename != "..") {
                // Links to folders are used as folders
                val attrs = if (entry.attrs.isLink) statOrNull("$folder/${entry.filename}") else entry.attrs
                if (attrs != null) files += SftpFile(entry.filename, attrs.isDir, attrs.size)
            }
            ChannelSftp.LsEntrySelector.CONTINUE
        }
        files
    }

    /** Creates and deletes an empty hidden file: there is no other way to be sure. */
    fun checkWritable(folder: String) {
        if (list(folder) == null) throw SftpUploadException(SftpFailure.NO_FOLDER, folder)
        val path = "$folder/${temporaryName()}"
        run(folder) {
            channel.put(ByteArray(0).inputStream(), escape(path))
            channel.rm(escape(path))
        }
    }

    /** Creates what is missing of [relative], but never [base]: an unmounted disk would be filled by mistake. */
    fun makeFolders(base: String, relative: String) {
        if (list(base) == null) throw SftpUploadException(SftpFailure.NO_FOLDER, base)
        var path = base
        for (name in relative.split('/')) {
            path += "/$name"
            // The only call that takes the path as it is
            run(path) { if (statOrNull(path) == null) channel.mkdir(path) }
        }
        removeLeftovers(path)
    }

    /** What an upload could not delete because the connection broke. Not the recent ones: another phone may be at it. */
    private fun removeLeftovers(folder: String) {
        val limitSec = System.currentTimeMillis() / 1000 - LEFTOVER_AGE_SEC
        try {
            val names = mutableListOf<String>()
            channel.ls(escape(folder)) { entry ->
                if (TEMPORARY_NAME.matches(entry.filename) && entry.attrs.mTime < limitSec) names += entry.filename
                ChannelSftp.LsEntrySelector.CONTINUE
            }
            names.forEach { channel.rm(escape("$folder/$it")) }
        } catch (_: SftpException) {
            // They don't get in the way of the upload
        }
    }

    /**
     * Writes it under another name and renames it at the end, so that Jellyfin never finds half a song
     * and a failure leaves what was there. False if [path] exists and [mustReplace] is not set.
     * [onProgress] receives the bytes sent so far and stops everything by returning false.
     */
    fun upload(input: InputStream, path: String, mustReplace: Boolean, onProgress: (Long) -> Boolean): Boolean {
        val temporary = path.substringBeforeLast('/') + "/" + temporaryName()
        val source = CountingStream(input)
        var isDone = false
        try {
            run(path) {
                channel.put(source, escape(temporary), Progress(onProgress), ChannelSftp.OVERWRITE)
                if (source.isStopped || channel.stat(escape(temporary)).size != source.count) {
                    throw SftpUploadException(SftpFailure.WRITE_ERROR, path)
                }
                if (statOrNull(path) == null) {
                    channel.rename(escape(temporary), escape(path))
                } else if (mustReplace) {
                    replace(temporary, path)
                } else {
                    return@run
                }
                isDone = true
            }
        } finally {
            if (!isDone) runCatching { channel.rm(escape(temporary)) }
        }
        return isDone
    }

    private fun replace(temporary: String, path: String) {
        try {
            // OpenSSH replaces it in one step
            channel.rename(escape(temporary), escape(path))
        } catch (e: SftpException) {
            if (e.id != ChannelSftp.SSH_FX_FAILURE) throw e
            val previous = path.substringBeforeLast('/') + "/" + temporaryName()
            channel.rename(escape(path), escape(previous))
            try {
                channel.rename(escape(temporary), escape(path))
            } catch (e: SftpException) {
                channel.rename(escape(previous), escape(path))
                throw e
            }
            channel.rm(escape(previous))
        }
    }

    override fun close() {
        channel.disconnect()
        session.disconnect()
    }

    private fun statOrNull(path: String) = try {
        channel.stat(escape(path))
    } catch (e: SftpException) {
        if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) null else throw e
    }

    private inline fun <T> run(path: String, block: () -> T): T = try {
        block()
    } catch (e: SftpException) {
        val failure = when {
            !session.isConnected || !channel.isConnected -> SftpFailure.UNREACHABLE
            e.id == ChannelSftp.SSH_FX_PERMISSION_DENIED -> SftpFailure.NO_PERMISSION
            e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE -> SftpFailure.NO_FOLDER
            // What JSch gives when the connection breaks
            e.cause is IOException -> SftpFailure.UNREACHABLE
            else -> SftpFailure.WRITE_ERROR
        }
        throw SftpUploadException(failure, path, cause = e)
    }

    private class Progress(private val onProgress: (Long) -> Boolean) : SftpProgressMonitor {
        private var sent = 0L
        override fun init(op: Int, src: String?, dest: String?, max: Long) = Unit
        override fun end() = Unit
        override fun count(count: Long): Boolean {
            sent += count
            return onProgress(sent)
        }
    }

    private class CountingStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
            private set
        val isStopped: Boolean get() = !isAtEnd
        private var isAtEnd = false

        override fun read(): Int = super.read().also { if (it >= 0) count++ else isAtEnd = true }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it >= 0) count += it else isAtEnd = true }
    }

    private companion object {
        const val LEFTOVER_AGE_SEC = 24 * 60 * 60
        val TEMPORARY_NAME = Regex("""\.xpidermetal-[0-9a-f-]{36}\.part""")

        /** Hidden and without a music extension, so Jellyfin ignores it. */
        fun temporaryName() = ".xpidermetal-${UUID.randomUUID()}.part"

        /** JSch takes these as patterns. */
        fun escape(path: String) = path.replace(Regex("""[\\*?]""")) { "\\" + it.value }
    }
}
