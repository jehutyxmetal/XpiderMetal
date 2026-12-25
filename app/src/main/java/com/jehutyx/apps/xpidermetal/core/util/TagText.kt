package com.jehutyx.apps.xpidermetal.core.util

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** Which text of a tag is right: the one in the file, or the one that Android made of it. */
object TagText {
    private val WINDOWS_1252 = Charset.forName("windows-1252")

    /**
     * Android guesses the encoding, and sometimes breaks accents that were fine. But in old files that don't
     * say which one they use, its guess is what makes them readable.
     *
     * @return null when that of Android has to stay.
     */
    fun better(inFile: String, fromAndroid: String): String? {
        val text = inFile.trim()
        if (text.isEmpty() || text == fromAndroid) return null
        val isAndroidWrong = repaired(fromAndroid) != null
        repaired(text)?.let { return if (isAndroidWrong) it else null }
        val isOnlyWestern = text.any { it.code > 0x7F } && text.all { it.code <= 0xFF }
        if (isOnlyWestern && !isAndroidWrong && fromAndroid.any { it.isLetter() && it.code > 0xFF }) return null
        return text
    }

    /** What [text] was before someone took its UTF-8 for a Western encoding ("MotÃ¶rhead"), or null if it is fine. */
    fun repaired(text: String): String? {
        if (text.all { it.code <= 0x7F }) return null
        return try {
            val bytes = ByteArray(text.length) { i ->
                val char = text[i]
                if (char.code <= 0xFF) {
                    char.code.toByte()
                } else {
                    WINDOWS_1252.newEncoder().encode(CharBuffer.wrap(charArrayOf(char))).get()
                }
            }
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }
}
