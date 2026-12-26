package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.LyricsZip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class LyricsZipTest {
    private fun track(title: String) = Track(
        id = 1, contentUri = "", title = title, artist = "Band", album = "Album", albumId = 1, albumArtUri = null, genre = "", durationMs = 60_000,
        trackNumber = 1, year = 2000, folderPath = "", fileName = "", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    @Test
    fun eachSongHasItsFile() {
        fun parsed(text: String) = LrcParser.parse(text, LyricsSourceType.LOCAL_LRC)
        val bytes = ByteArrayOutputStream()
        LyricsZip(bytes).use {
            it.add(track("Ñu/One"), parsed("[00:01.00]First\n[00:02.00]Second"))
            it.add(track("Two"), parsed("Plain\nwords"))
            it.add(track("TWO"), parsed("Other album"))
            assertEquals(3, it.count)
        }
        val files = ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            generateSequence { zip.nextEntry }.map { it.name to String(zip.readBytes()) }.toList()
        }
        assertEquals(listOf("Band - Ñu One.lrc", "Band - Two.txt", "Band - TWO (2).txt"), files.map { it.first })
        assertTrue("[00:01.00]First" in files[0].second)
        assertEquals("Two · Band\n\nPlain\nwords\n", files[1].second)
    }
}
