package com.jehutyx.apps.xpidermetal.data.audio

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lets a song be rewritten while it plays.
 *
 * The player reads a file little by little, and writing tags or lyrics empties it first. A player that reads at that
 * moment takes it for the end of the song and goes on to the next one. So whoever is reading the song gets a copy of
 * how it was, and stays with it.
 */
@Singleton
class PlayingSongs internal constructor(private val dir: File) {

    @Inject constructor(@ApplicationContext context: Context) : this(File(context.cacheDir, "playing_songs"))

    interface Reader {
        /** Reads from [original] from now on, unless it already has another copy. */
        fun keepReading(original: File)
    }

    /** Weak, because the player never tells when it will not read a song again. */
    private val readers = WeakHashMap<Reader, String>()
    private val rewriting = HashMap<String, File>()

    init {
        dir.deleteRecursively()
    }

    /** Returns the copy to read from if [uri] is being rewritten at this moment. */
    @Synchronized
    fun onOpen(reader: Reader, uri: String): File? {
        readers[reader] = uri
        return rewriting[uri]
    }

    /** Runs [rewrite], which changes the song at [uri]. [original] has the same content as the song has now. */
    suspend fun <T> whileRewriting(uri: String, original: File, rewrite: suspend () -> T): T {
        // Nothing has played yet
        if (synchronized(this) { readers.isEmpty() }) return rewrite()
        dir.mkdirs()
        val copy = File.createTempFile("song", null, dir)
        try {
            original.copyTo(copy, overwrite = true)
            val current = synchronized(this) {
                rewriting[uri] = copy
                readers.filterValues { it == uri }.keys.toList()
            }
            current.forEach { it.keepReading(copy) }
            return rewrite()
        } finally {
            synchronized(this) {
                rewriting.remove(uri)
                if (readers.none { it.value == uri }) copy.delete()
            }
            // Of songs that ended long ago
            dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MAX_COPIES).forEach { it.delete() }
        }
    }

    private companion object {
        /** The song that plays, the next one, and those of a mix. */
        const val MAX_COPIES = 4
    }
}
