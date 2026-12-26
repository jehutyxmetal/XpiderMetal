package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import java.io.Closeable
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The lyrics of many songs in one file: `.lrc` for the synced ones and `.txt` for those without times. */
class LyricsZip(output: OutputStream) : Closeable {
    private val zip = ZipOutputStream(output)

    /** In lower case: for Windows and for Android two names that only differ in that are the same. */
    private val used = HashSet<String>()

    val count: Int get() = used.size

    fun add(track: Track, lyrics: ParsedLyrics) {
        val isSynced = lyrics.lines.any { it.timestampMs >= 0L }
        val text = if (isSynced) LrcFile.of(track, lyrics.lines)
        else "${track.title} · ${track.artist}\n\n${LyricsText.toPlain(lyrics.lines).trim()}\n"
        zip.putNextEntry(ZipEntry(freeName(LrcFile.nameFor(track).removeSuffix(".lrc"), if (isSynced) "lrc" else "txt")))
        zip.write(text.toByteArray())
        zip.closeEntry()
    }

    /** The same song can be in several albums. */
    private fun freeName(name: String, extension: String): String =
        generateSequence(1) { it + 1 }.map { if (it == 1) "$name.$extension" else "$name ($it).$extension" }.first { used.add(it.lowercase()) }

    override fun close() = zip.close()
}
