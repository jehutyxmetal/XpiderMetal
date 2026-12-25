package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.data.lyrics.AudioTagLyricsHandler
import com.jehutyx.apps.xpidermetal.data.lyrics.HeadlessWebScraperProvider
import com.jehutyx.apps.xpidermetal.data.lyrics.OpusTagCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LrcParserAndTaggingTest {

    @Test
    fun parsesStandardAndEnhancedLrcAndShiftsOffset() {
        val sample = """
            [ar:Death]
            [ti:Crystal Mountain]
            [00:10.50]<00:10.50>Inside <00:11.00>Crystal <00:11.80>Mountain
            [00:15.00]Evil takes its form
        """.trimIndent()

        val parsed = LrcParser.parse(sample, LyricsSourceType.LOCAL_LRC)
        assertTrue(parsed.isSynced)
        assertTrue(parsed.isEnhanced)
        assertEquals(2, parsed.lines.size)
        assertEquals(10_500L, parsed.lines[0].timestampMs)
        assertEquals("Inside Crystal Mountain", parsed.lines[0].text)
        assertEquals(3, parsed.lines[0].words.size)
        assertEquals(0, LrcParser.findActiveLineIndex(parsed.lines, 12_000L))
        assertEquals(1, LrcParser.findActiveLineIndex(parsed.lines, 15_500L))

        val shifted = LrcParser.shiftOffset(parsed.lines, 1000L)
        assertEquals(11_500L, shifted[0].timestampMs)
        assertEquals(12_800L, shifted[0].words[2].timestampMs)
    }

    @Test
    fun roundTripsId3SyltBinaryPayload() {
        val lrc = "[00:05.25]Freezing moon\n[00:12.80]Follow the freezing moon"
        val payload = AudioTagLyricsHandler.buildSyltBinaryPayload(lrc)
        assertNotNull(payload)
        val decoded = AudioTagLyricsHandler.parseSyltBinaryToLrc(payload!!, textEncoding = 1)
        assertNotNull(decoded)
        assertTrue(decoded!!.contains("[00:05.25]Freezing moon"))
        assertTrue(decoded.contains("[00:12.80]Follow the freezing moon"))
    }

    @Test
    fun extractsGeniusAndDarkLyricsHtmlCleanly() {
        val geniusHtml = """
            <html><body>
              <div data-lyrics-container="true">Raining blood<br/>From a lacerated sky</div>
            </body></html>
        """.trimIndent()
        val geniusOut = HeadlessWebScraperProvider.extractGeniusLyrics(geniusHtml)
        assertEquals("Raining blood\nFrom a lacerated sky", geniusOut)

        val darkHtml = """
            <html><body>
              <div class="lyrics">
                <h3><a name="1">1. Angel of Death</a></h3>
                Auschwitz, the meaning of pain<br/>The way that I want you to die<br/>
                <h3><a name="2">2. Piece by Piece</a></h3>
                Another track
              </div>
            </body></html>
        """.trimIndent()
        val darkOut = HeadlessWebScraperProvider.extractDarkLyricsTrack(darkHtml, "Angel of Death", "1")
        assertNotNull(darkOut)
        assertTrue(darkOut!!.contains("Auschwitz, the meaning of pain"))
        assertTrue(!darkOut.contains("Another track"))
    }

    @Test
    fun roundTripsOpusTagsLyricsInValidOggOpusContainer() {
        val tmp = File.createTempFile("xpider_test_", ".opus")
        try {
            // Construct minimal valid 2-page Ogg Opus stream (OpusHead + OpusTags)
            val opusHead = "OpusHead".toByteArray(Charsets.US_ASCII) + ByteArray(11)
            val opusTags = buildMinimalOpusTags("libopus", listOf("ARTIST=Darkthrone", "TITLE=Kathaarian Life Code"))
            val oggBytes = buildSingleOggPage(opusHead, headerType = 0x02, seq = 0) +
                buildSingleOggPage(opusTags, headerType = 0x00, seq = 1)
            tmp.writeBytes(oggBytes)

            val expectedLyrics = "[00:30.00]We are a blaze in the northern sky"
            OpusTagCodec.writeLyrics(tmp, expectedLyrics)
            val readBack = OpusTagCodec.readLyrics(tmp)
            assertEquals(expectedLyrics, readBack)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun keepsTagsLargerThan32OggPagesWhenWritingOpusLyrics() {
        val tmp = File.createTempFile("xpider_test_", ".opus")
        try {
            val head = buildSingleOggPage("OpusHead".toByteArray(Charsets.US_ASCII) + ByteArray(11), headerType = 0x02, seq = 0)
            val audio = buildSingleOggPage(ByteArray(100) { 7 }, headerType = 0x04, seq = 2)
            val cover = "METADATA_BLOCK_PICTURE=" + "A".repeat(3_000_000)
            // Same header, but the cover is added through the codec so it spans many pages
            tmp.writeBytes(head + buildSingleOggPage(buildMinimalOpusTags("libopus", listOf("ARTIST=X")), 0x00, 1) + audio)
            OpusTagCodec.writeLyrics(tmp, cover)
            OpusTagCodec.writeLyrics(tmp, "short")

            assertEquals("short", OpusTagCodec.readLyrics(tmp))
            assertTrue(tmp.length() < 1_000)
            assertTrue(tmp.readBytes().takeLast(100).all { it == 7.toByte() })
        } finally {
            tmp.delete()
        }
    }

    private fun buildMinimalOpusTags(vendor: String, comments: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("OpusTags".toByteArray(Charsets.US_ASCII))
        val v = vendor.toByteArray(Charsets.UTF_8)
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v.size).array())
        out.write(v)
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(comments.size).array())
        for (c in comments) {
            val cb = c.toByteArray(Charsets.UTF_8)
            out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(cb.size).array())
            out.write(cb)
        }
        return out.toByteArray()
    }

    private fun buildSingleOggPage(payload: ByteArray, headerType: Int, seq: Int): ByteArray {
        val page = ByteArray(27 + 1 + payload.size)
        page[0] = 'O'.code.toByte(); page[1] = 'g'.code.toByte(); page[2] = 'g'.code.toByte(); page[3] = 'S'.code.toByte()
        page[4] = 0
        page[5] = headerType.toByte()
        val hdr = ByteBuffer.wrap(page, 6, 16).order(ByteOrder.LITTLE_ENDIAN)
        hdr.putLong(0L)
        hdr.putInt(12345)
        hdr.putInt(seq)
        page[26] = 1
        page[27] = payload.size.toByte()
        System.arraycopy(payload, 0, page, 28, payload.size)
        val crc = OpusTagCodec.computeOggCrc(page)
        ByteBuffer.wrap(page, 22, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
        return page
    }
}
