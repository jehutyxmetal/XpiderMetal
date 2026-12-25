package com.jehutyx.apps.xpidermetal.data.youtube

/**
 * How well a video is seen. H.264 goes no further than 1080p in YouTube, and it is the one that every phone plays
 * and that can be put together with its sound without FFmpeg.
 */
enum class YouTubeVideoQuality(val height: Int) {
    P1080(1080), P720(720), P480(480), P360(360);

    companion object {
        /** As YouTube names them: a film of 640x272 is one of 360p, and so is one that was recorded with the phone upright. */
        fun linesOf(width: Int, height: Int): Int = maxOf(minOf(width, height), maxOf(width, height) * 9 / 16)
    }

    /** The closest one below if the video doesn't have it, and the smallest one if there is none below. */
    internal val format: String
        get() = "bv[ext=mp4][vcodec^=avc1][height<=$height]/b[ext=mp4][height<=$height]/wv[ext=mp4][vcodec^=avc1]/b[ext=mp4]"
}

/** The sound of YouTube in AAC, which comes in these two. */
enum class YouTubeAudioQuality(val kbps: Int) {
    HIGH(128), LOW(48);

    companion object {
        /** The real one is never exact, such as 129.6. Any other that YouTube gives is told as it is. */
        fun roundKbps(bitsPerSecond: Long): Int {
            val kbps = ((bitsPerSecond + 500) / 1000).toInt()
            return entries.map { it.kbps }.find { kotlin.math.abs(it - kbps) <= it / 8 } ?: kbps
        }
    }

    internal val format: String get() = if (this == HIGH) "ba[ext=m4a]/b[ext=mp4]" else "wa[ext=m4a]/ba[ext=m4a]/b[ext=mp4]"
}

data class YouTubeQuality(
    val video: YouTubeVideoQuality = YouTubeVideoQuality.P1080,
    val audio: YouTubeAudioQuality = YouTubeAudioQuality.HIGH
)
