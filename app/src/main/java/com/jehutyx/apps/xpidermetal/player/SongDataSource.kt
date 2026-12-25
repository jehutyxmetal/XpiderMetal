package com.jehutyx.apps.xpidermetal.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.data.audio.PlayingSongs
import java.io.File
import java.io.RandomAccessFile

/**
 * Reads through [direct] until the song is rewritten, and then through the copy that [songs] gives, from the same byte.
 * The player uses the same one for as long as it plays a song, also after seeking.
 */
@OptIn(UnstableApi::class)
class SongDataSource(private val direct: DataSource, private val songs: PlayingSongs) : DataSource, PlayingSongs.Reader {
    private var kept: File? = null
    private var keptReader: RandomAccessFile? = null
    private var uri: Uri? = null
    private var position = 0L
    private var left = C.LENGTH_UNSET.toLong()
    private var isDirectOpen = false

    override fun addTransferListener(transferListener: TransferListener) = direct.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        // Before the lock, which the one that rewrites also takes
        val isLocal = dataSpec.uri.scheme.let { it != "http" && it != "https" } && !JellyfinMedia.isRemote(dataSpec.uri.toString())
        val copy = if (isLocal) songs.onOpen(this, dataSpec.uri.toString()) else null
        return synchronized(this) {
            uri = dataSpec.uri
            position = dataSpec.position
            left = dataSpec.length
            if (kept == null) kept = copy
            // Android can empty the cache
            val file = kept?.takeIf { it.exists() }
            if (file == null) {
                isDirectOpen = true
                direct.open(dataSpec)
            } else {
                if (position > file.length()) {
                    throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
                }
                openKept(file)
                if (left == C.LENGTH_UNSET.toLong()) file.length() - position else left
            }
        }
    }

    private fun openKept(file: File) {
        keptReader = RandomAccessFile(file, "r").apply { seek(position) }
    }

    @Synchronized
    override fun keepReading(original: File) {
        if (kept != null) return
        kept = original
        if (isDirectOpen) {
            openKept(original)
            isDirectOpen = false
            runCatching { direct.close() }
        }
    }

    @Synchronized
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left == 0L) return C.RESULT_END_OF_INPUT
        val wanted = if (left == C.LENGTH_UNSET.toLong()) length else minOf(length.toLong(), left).toInt()
        val count = keptReader?.read(buffer, offset, wanted) ?: direct.read(buffer, offset, wanted)
        if (count > 0) {
            position += count
            if (left != C.LENGTH_UNSET.toLong()) left -= count
        }
        return count
    }

    override fun getUri(): Uri? = if (keptReader != null) uri else direct.uri

    override fun getResponseHeaders(): Map<String, List<String>> = direct.responseHeaders

    @Synchronized
    override fun close() {
        val reader = keptReader
        keptReader = null
        reader?.close()
        if (isDirectOpen) {
            isDirectOpen = false
            direct.close()
        }
    }

    class Factory(private val direct: DataSource.Factory, private val songs: PlayingSongs) : DataSource.Factory {
        override fun createDataSource(): DataSource = SongDataSource(direct.createDataSource(), songs)
    }
}
