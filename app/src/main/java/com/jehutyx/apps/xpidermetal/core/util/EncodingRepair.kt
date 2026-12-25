package com.jehutyx.apps.xpidermetal.core.util

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** MediaStore reads some UTF-8 tags as if they were Windows-1252: "Oheň" arrives as "OheÅˆ". */
object EncodingRepair {
    private val WINDOWS_1252 = Charset.forName("windows-1252")

    /** The original text, or [text] itself unless it is certainly damaged. */
    fun repair(text: String): String {
        if (text.all { it.code < 0x80 }) return text
        val bytes = ByteArray(text.length)
        text.forEachIndexed { i, char ->
            bytes[i] = when {
                // Also the five bytes that Windows-1252 leaves undefined
                char.code < 0x100 -> char.code.toByte()
                else -> char.toString().toByteArray(WINDOWS_1252).single()
                    .also { if (it == '?'.code.toByte()) return text }
            }
        }
        return try {
            // Reports malformed input instead of replacing it: text that was fine is almost never valid UTF-8
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            text
        }
    }
}
