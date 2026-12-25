package com.jehutyx.apps.xpidermetal.data.lyrics

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin Ogg Opus `OpusTags` Vorbis-Comment reader and writer.
 * Handles reading/writing the `LYRICS` field in `.opus` files with valid Ogg page framing
 * and standard Ogg CRC-32 (`0x04C11DB7`), filling the gap in JAudioTagger for Opus.
 */
object OpusTagCodec {

    private val OGG_MAGIC = byteArrayOf('O'.code.toByte(), 'g'.code.toByte(), 'g'.code.toByte(), 'S'.code.toByte())
    private val OPUS_TAGS_MAGIC = "OpusTags".toByteArray(Charsets.US_ASCII)

    private val CRC_TABLE: IntArray = IntArray(256).apply {
        for (i in 0 until 256) {
            var r = i shl 24
            for (j in 0 until 8) {
                r = if ((r and 0x80000000.toInt()) != 0) {
                    (r shl 1) xor 0x04C11DB7
                } else {
                    r shl 1
                }
            }
            this[i] = r
        }
    }

    private const val HEADER_READ_BYTES = 256 * 1024

    private data class OggPage(
        val offset: Int,
        val endOffset: Int,
        val headerType: Int,
        val granulePosition: Long,
        val serialNumber: Int,
        val sequenceNumber: Int,
        val payload: ByteArray
    )

    fun readLyrics(file: File): String? = readComments(file)?.let(::lyricsIn)

    /** The tags are at the start, so the whole file is only read when a big cover art needs it. */
    fun readComments(file: File): List<Pair<String, String>>? {
        if (file.length() > HEADER_READ_BYTES) {
            val start = ByteArray(HEADER_READ_BYTES)
            file.inputStream().buffered().use { input ->
                var read = 0
                while (read < start.size) {
                    val n = input.read(start, read, start.size - read)
                    if (n < 0) break
                    read += n
                }
            }
            runCatching { parseComments(start) }.getOrNull()?.let { return it }
        }
        return parseComments(file.readBytes())
    }

    private fun parseComments(bytes: ByteArray): List<Pair<String, String>>? {
        val pages = parseHeaderPages(bytes) ?: return null
        val (_, commentPacket) = extractOpusTagsPages(pages) ?: return null
        return parseOpusTagsPacket(commentPacket)?.second
    }

    fun lyricsIn(comments: List<Pair<String, String>>): String? {
        return comments.firstOrNull { (k, _) ->
            k.equals("LYRICS", ignoreCase = true) || k.equals("UNSYNCEDLYRICS", ignoreCase = true)
        }?.second?.takeIf { it.isNotBlank() }
    }

    fun writeLyrics(file: File, lyrics: String) = updateComments(file) { withoutLyrics(it) + ("LYRICS" to lyrics) }

    fun removeLyrics(file: File) = updateComments(file, ::withoutLyrics)

    private fun withoutLyrics(comments: List<Pair<String, String>>) = comments.filterNot { (k, _) ->
        k.equals("LYRICS", ignoreCase = true) || k.equals("UNSYNCEDLYRICS", ignoreCase = true)
    }

    fun updateComments(file: File, change: (List<Pair<String, String>>) -> List<Pair<String, String>>) {
        val bytes = file.readBytes()
        val pages = parseHeaderPages(bytes)
            ?: throw IllegalArgumentException("Not a valid Ogg Opus file: ${file.name}")

        val (tagPages, commentPacket) = extractOpusTagsPages(pages)
            ?: throw IllegalArgumentException("Missing OpusTags header in ${file.name}")

        val (vendor, existingComments) = parseOpusTagsPacket(commentPacket)
            ?: throw IllegalArgumentException("Corrupt OpusTags packet in ${file.name}")

        val newPacket = buildOpusTagsPacket(vendor, change(existingComments))
        val firstTagPage = tagPages.first()
        val lastTagPage = tagPages.last()
        val newTagPagesBytes = buildOggPagesForPacket(
            packet = newPacket,
            serialNumber = firstTagPage.serialNumber,
            startSequenceNumber = firstTagPage.sequenceNumber
        )

        val oldPageCount = tagPages.size
        val newPageCount = countOggPages(newTagPagesBytes)
        val seqDelta = newPageCount - oldPageCount

        val out = ByteArrayOutputStream(bytes.size + newTagPagesBytes.size)
        // Everything before OpusTags (i.e., OpusHead page)
        out.write(bytes, 0, firstTagPage.offset)
        // New OpusTags page(s)
        out.write(newTagPagesBytes)

        // Remaining audio pages (adjust sequence numbers + CRC if page count changed)
        val tailBytes = bytes.copyOfRange(lastTagPage.endOffset, bytes.size)
        if (seqDelta == 0) {
            out.write(tailBytes)
        } else {
            out.write(shiftSequenceNumbers(tailBytes, seqDelta))
        }

        file.writeBytes(out.toByteArray())
    }

    private fun parseHeaderPages(bytes: ByteArray): List<OggPage>? {
        val pages = mutableListOf<OggPage>()
        var pos = 0
        // Read pages until we've captured OpusHead + all OpusTags continuation pages
        while (pos + 27 <= bytes.size) {
            if (!matchesMagic(bytes, pos, OGG_MAGIC)) return null
            val headerType = bytes[pos + 5].toInt() and 0xFF
            val buf = ByteBuffer.wrap(bytes, pos + 6, 16).order(ByteOrder.LITTLE_ENDIAN)
            val granule = buf.long
            val serial = buf.int
            val seq = buf.int
            val segCount = bytes[pos + 26].toInt() and 0xFF
            val headerLen = 27 + segCount
            if (pos + headerLen > bytes.size) return null

            var payloadLen = 0
            for (i in 0 until segCount) {
                payloadLen += bytes[pos + 27 + i].toInt() and 0xFF
            }
            val end = pos + headerLen + payloadLen
            if (end > bytes.size) return null

            val payload = bytes.copyOfRange(pos + headerLen, end)
            pages.add(OggPage(pos, end, headerType, granule, serial, seq, payload))
            pos = end

            // Stop once we passed OpusTags (granule >= 0 audio page started)
            if (pages.size >= 2 && pages.last().payload.isNotEmpty() && pages.size > 2) {
                val prevWasComplete = (bytes[pages[pages.lastIndex - 1].offset + 27 +
                    ((bytes[pages[pages.lastIndex - 1].offset + 26].toInt() and 0xFF) - 1)].toInt() and 0xFF) < 255
                if (prevWasComplete) break
            }
        }
        return pages.takeIf { it.size >= 2 }
    }

    private fun extractOpusTagsPages(pages: List<OggPage>): Pair<List<OggPage>, ByteArray>? {
        val startIdx = pages.indexOfFirst { matchesMagic(it.payload, 0, OPUS_TAGS_MAGIC) }
        if (startIdx < 0) return null

        val collected = mutableListOf<OggPage>()
        val packetOut = ByteArrayOutputStream()
        collected.add(pages[startIdx])
        packetOut.write(pages[startIdx].payload)

        var idx = startIdx + 1
        while (idx < pages.size && (pages[idx].headerType and 0x01) != 0) {
            collected.add(pages[idx])
            packetOut.write(pages[idx].payload)
            idx++
        }
        return collected to packetOut.toByteArray()
    }

    private fun parseOpusTagsPacket(packet: ByteArray): Pair<String, List<Pair<String, String>>>? {
        if (packet.size < 16 || !matchesMagic(packet, 0, OPUS_TAGS_MAGIC)) return null
        val buf = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(8)
        val vendorLen = buf.int
        if (vendorLen < 0 || buf.remaining() < vendorLen + 4) return null
        val vendorBytes = ByteArray(vendorLen)
        buf.get(vendorBytes)
        val vendor = String(vendorBytes, Charsets.UTF_8)

        val count = buf.int
        if (count < 0 || count > 10_000) return null
        val comments = mutableListOf<Pair<String, String>>()
        for (i in 0 until count) {
            if (buf.remaining() < 4) return null // truncated: rewriting would drop tags
            val len = buf.int
            if (len < 0 || buf.remaining() < len) return null
            val cBytes = ByteArray(len)
            buf.get(cBytes)
            val str = String(cBytes, Charsets.UTF_8)
            val eq = str.indexOf('=')
            if (eq > 0) {
                comments.add(str.substring(0, eq) to str.substring(eq + 1))
            }
        }
        return vendor to comments
    }

    private fun buildOpusTagsPacket(vendor: String, comments: List<Pair<String, String>>): ByteArray {
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        val commentByteArrays = comments.map { (k, v) -> "$k=$v".toByteArray(Charsets.UTF_8) }
        val totalSize = 8 + 4 + vendorBytes.size + 4 + commentByteArrays.sumOf { 4 + it.size }
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(OPUS_TAGS_MAGIC)
        buf.putInt(vendorBytes.size)
        buf.put(vendorBytes)
        buf.putInt(commentByteArrays.size)
        for (cb in commentByteArrays) {
            buf.putInt(cb.size)
            buf.put(cb)
        }
        return buf.array()
    }

    private fun buildOggPagesForPacket(
        packet: ByteArray,
        serialNumber: Int,
        startSequenceNumber: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val maxPagePayload = 255 * 255 // 65025 bytes per Ogg page
        var offset = 0
        var seq = startSequenceNumber
        var isFirstPage = true

        while (offset < packet.size || isFirstPage) {
            val remaining = packet.size - offset
            val isLastPage = remaining < maxPagePayload
            val chunkLen = if (isLastPage) remaining else maxPagePayload
            val lacing = mutableListOf<Byte>()
            var rem = chunkLen
            while (rem >= 255) {
                lacing.add(255.toByte())
                rem -= 255
            }
            if (isLastPage) {
                lacing.add(rem.toByte())
            }

            val pageLen = 27 + lacing.size + chunkLen
            val page = ByteArray(pageLen)
            System.arraycopy(OGG_MAGIC, 0, page, 0, 4)
            page[4] = 0 // version
            page[5] = if (isFirstPage) 0 else 1 // continuation flag
            val hdrBuf = ByteBuffer.wrap(page, 6, 16).order(ByteOrder.LITTLE_ENDIAN)
            hdrBuf.putLong(0L) // granule position for header page
            hdrBuf.putInt(serialNumber)
            hdrBuf.putInt(seq)
            // CRC placeholder at 22..25 = 0
            page[26] = lacing.size.toByte()
            for (i in lacing.indices) {
                page[27 + i] = lacing[i]
            }
            System.arraycopy(packet, offset, page, 27 + lacing.size, chunkLen)

            val crc = computeOggCrc(page)
            ByteBuffer.wrap(page, 22, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
            out.write(page)

            offset += chunkLen
            seq++
            isFirstPage = false
            if (isLastPage) break
        }
        return out.toByteArray()
    }

    private fun countOggPages(data: ByteArray): Int {
        var pos = 0
        var count = 0
        while (pos + 27 <= data.size && matchesMagic(data, pos, OGG_MAGIC)) {
            val segCount = data[pos + 26].toInt() and 0xFF
            var payload = 0
            for (i in 0 until segCount) payload += data[pos + 27 + i].toInt() and 0xFF
            pos += 27 + segCount + payload
            count++
        }
        return count
    }

    private fun shiftSequenceNumbers(tail: ByteArray, delta: Int): ByteArray {
        val copy = tail.copyOf()
        var pos = 0
        while (pos + 27 <= copy.size && matchesMagic(copy, pos, OGG_MAGIC)) {
            val segCount = copy[pos + 26].toInt() and 0xFF
            var payload = 0
            for (i in 0 until segCount) payload += copy[pos + 27 + i].toInt() and 0xFF
            val pageLen = 27 + segCount + payload
            if (pos + pageLen > copy.size) break

            val oldSeq = ByteBuffer.wrap(copy, pos + 18, 4).order(ByteOrder.LITTLE_ENDIAN).int
            ByteBuffer.wrap(copy, pos + 18, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(oldSeq + delta)
            // Zero CRC and recompute
            copy[pos + 22] = 0; copy[pos + 23] = 0; copy[pos + 24] = 0; copy[pos + 25] = 0
            val crc = computeOggCrc(copy, pos, pageLen)
            ByteBuffer.wrap(copy, pos + 22, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
            pos += pageLen
        }
        return copy
    }

    fun computeOggCrc(data: ByteArray, offset: Int = 0, length: Int = data.size): Int {
        var crc = 0
        for (i in offset until offset + length) {
            val b = data[i].toInt() and 0xFF
            crc = (crc shl 8) xor CRC_TABLE[((crc ushr 24) xor b) and 0xFF]
        }
        return crc
    }

    private fun matchesMagic(data: ByteArray, offset: Int, magic: ByteArray): Boolean {
        if (offset + magic.size > data.size) return false
        for (i in magic.indices) {
            if (data[offset + i] != magic[i]) return false
        }
        return true
    }
}
