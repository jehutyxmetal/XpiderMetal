package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.data.lyrics.AudioTagLyricsHandler
import com.jehutyx.apps.xpidermetal.data.lyrics.TagNames
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverSource
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongPicture
import com.jehutyx.apps.xpidermetal.data.tags.SongTagHandler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import kotlin.random.Random

class SongTagHandlerTest {
    private val handler = SongTagHandler()
    private val lyrics = AudioTagLyricsHandler()
    private val formats = mapOf(
        "mp3" to AudioFormat.MP3, "flac" to AudioFormat.FLAC, "m4a" to AudioFormat.M4A,
        "ogg" to AudioFormat.OGG, "opus" to AudioFormat.OPUS
    )

    private fun withEachFormat(block: (File, AudioFormat) -> Unit) = formats.forEach { (extension, format) ->
        val file = File.createTempFile("tags", ".$extension")
        try {
            javaClass.getResourceAsStream("/audio/tagged.$extension")!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            try {
                block(file, format)
            } catch (e: Throwable) {
                throw AssertionError("$format: ${e.message}", e)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun writesFieldsAndKeepsTheRest() = withEachFormat { file, format ->
        val info = lyrics.readTagInfo(file, format).copy(names = TagNames())
        val album = handler.read(file, format)[SongField.ALBUM]
        val fields = mapOf(
            SongField.TITLE to "Svěcený Oheň", SongField.ARTIST to "Motörhead", SongField.ALBUM_ARTIST to "Various",
            SongField.YEAR to "1987", SongField.TRACK to "7", SongField.GENRE to "Black Metal", SongField.DISC to "2",
            SongField.COMPOSER to "Lemmy", SongField.LYRICIST to "Würzel", SongField.LABEL to "Bronze", SongField.BPM to "141",
            SongField.COMMENT to "Live"
        )
        handler.write(file, format, fields, cover = null)
        val written = handler.read(file, format)
        fields.forEach { (field, value) -> assertEquals(value, written[field]?.trimStart('0')) }
        assertEquals(album, written[SongField.ALBUM])
        assertEquals(TagNames("Svěcený Oheň", "Motörhead", album?.ifEmpty { null }, 1987), lyrics.readTagInfo(file, format).names)
        assertEquals(info, lyrics.readTagInfo(file, format).copy(names = TagNames()))

        handler.write(file, format, mapOf(SongField.GENRE to ""), cover = null)
        assertEquals("", handler.read(file, format)[SongField.GENRE])
        assertEquals("Motörhead", handler.read(file, format)[SongField.ARTIST])
    }

    @Test
    fun removesTheLyricsAndNothingElse() = withEachFormat { file, format ->
        val fields = handler.read(file, format)
        lyrics.writeLyrics(file, format, "[00:01.00]One\n[00:02.00]Two", writeId3Sylt = true)
        assertEquals(false, lyrics.isWithoutLyrics(file, format))

        lyrics.removeLyrics(file, format)
        assertEquals(true, lyrics.isWithoutLyrics(file, format))
        assertNull(lyrics.readLyrics(file, format))
        assertEquals(fields, handler.read(file, format))
    }

    @Test
    fun replacesTheCover() = withEachFormat { file, format ->
        val info = lyrics.readTagInfo(file, format).copy(names = TagNames())
        // Of several pages in Ogg, and the second one smaller
        for (size in listOf(300_000, 70_000)) {
            val header = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
            val image = CoverImage(header + Random(size).nextBytes(size), "image/jpeg", 600, 600)
            handler.write(file, format, emptyMap(), image)
            assertArrayEquals(image.bytes, handler.readCover(file, format))
        }
        assertEquals(info, lyrics.readTagInfo(file, format).copy(names = TagNames()))
    }

    private fun image(seed: Int) = CoverImage(
        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + Random(seed).nextBytes(40_000 + seed), "image/jpeg", 600, 600
    )

    @Test
    fun keepsSeveralImagesAndChangesTheFront() = withEachFormat { file, format ->
        val fields = handler.read(file, format)
        val images = (1..3).map(::image)
        fun check(vararg expected: CoverImage) {
            val written = handler.readPictures(file, format)
            assertEquals(expected.size, written.size)
            expected.zip(written).forEach { (image, picture) -> assertArrayEquals(image.bytes, picture.image.bytes) }
            assertArrayEquals(expected.first().bytes, handler.readCover(file, format))
        }
        handler.write(file, format, emptyMap(), images[0])
        for (added in images.drop(1)) {
            handler.writePictures(file, format, SongPicture.with(handler.readPictures(file, format), added))
        }
        check(images[0], images[1], images[2])

        handler.writePictures(file, format, SongPicture.withFront(handler.readPictures(file, format), images[2]))
        check(images[2], images[0], images[1])
        if (format != AudioFormat.M4A) {
            assertEquals(listOf(SongPicture.FRONT, SongPicture.OTHER, SongPicture.ILLUSTRATION), handler.readPictures(file, format).map { it.type })
        }
        assertEquals(fields, handler.read(file, format))

        // Without the cover, the next one takes its place
        handler.writePictures(file, format, SongPicture.without(handler.readPictures(file, format), images[2]))
        check(images[0], images[1])
        images.forEach { handler.writePictures(file, format, SongPicture.without(handler.readPictures(file, format), it)) }
        assertEquals(0, handler.readPictures(file, format).size)
        assertEquals(fields, handler.read(file, format))
    }

    @Test
    fun readsTheCoversOfEachSource() {
        val iTunes = CoverSource.parseITunes(
            """{"results":[{"artistName":"Opeth","collectionName":"Damnation","artworkUrl100":"https://a/x/100x100bb.jpg"},{"collectionName":"No image"}]}"""
        ).single()
        assertEquals("https://a/x/1200x1200bb.jpg", iTunes.imageUrl)
        val deezer = CoverSource.parseDeezer(
            """{"data":[{"title":"Damnation","cover_big":"https://d/500.jpg","cover_xl":"https://d/1000.jpg","artist":{"name":"Opeth"}}]}"""
        ).single()
        assertEquals("https://d/1000.jpg" to "Opeth", deezer.imageUrl to deezer.artist)
        assertEquals(emptyList<Any>(), CoverSource.parseDeezer("""{"error":{"code":4}}"""))

        val release = CoverSource.parseReleases(
            """{"aaData":[["<a href=\"https://www.metal-archives.com/bands/Asgard/12006\">Asgard</a>",
                "<a href=\"https://www.metal-archives.com/albums/Asgard/X/14\">X</a> <!-- 1 -->","Full-length"],
                ["<a href=\"#\">Other</a>","<a href=\"https://evil.example/albums/1\">Y</a>","Demo"]]}"""
        ).single()
        assertEquals("X" to "https://www.metal-archives.com/albums/Asgard/X/14", release.album to release.url)
        assertEquals(
            "https://www.metal-archives.com/images/1/4/14.jpg",
            CoverSource.parseReleaseCover("""<a class="image" id="cover" href="https://www.metal-archives.com/images/1/4/14.jpg"><img></a>""")
        )
        assertNull(CoverSource.parseReleaseCover("<p>No cover</p>"))
    }
}
