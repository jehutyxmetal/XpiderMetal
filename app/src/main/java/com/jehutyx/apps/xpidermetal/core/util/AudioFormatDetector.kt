package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat

object AudioFormatDetector {

    private val supportedFormats = setOf(
        AudioFormat.MP3,
        AudioFormat.FLAC,
        AudioFormat.M4A,
        AudioFormat.OGG,
        AudioFormat.OPUS
    )

    fun detect(fileName: String?, mimeType: String?): AudioFormat {
        val ext = fileName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase()
            ?.trim()
            .orEmpty()

        when (ext) {
            "mp3" -> return AudioFormat.MP3
            "flac" -> return AudioFormat.FLAC
            "m4a", "mp4", "aac", "alac" -> return AudioFormat.M4A
            "ogg", "oga" -> return AudioFormat.OGG
            "opus" -> return AudioFormat.OPUS
        }

        val mime = mimeType?.lowercase()?.trim().orEmpty()
        return when {
            mime == "audio/mpeg" || mime == "audio/mp3" -> AudioFormat.MP3
            mime == "audio/flac" || mime == "audio/x-flac" -> AudioFormat.FLAC
            mime == "audio/mp4" || mime == "audio/m4a" || mime == "audio/aac" || mime == "audio/x-m4a" -> AudioFormat.M4A
            mime == "audio/opus" -> AudioFormat.OPUS
            mime == "audio/ogg" || mime == "application/ogg" -> AudioFormat.OGG
            else -> AudioFormat.UNKNOWN
        }
    }

    fun isSupported(format: AudioFormat): Boolean = format in supportedFormats
}
