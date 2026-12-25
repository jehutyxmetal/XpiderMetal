package com.jehutyx.apps.xpidermetal.ui.info

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.ui.components.appLogoCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * What a song and its album are, for other apps. Never the file of the song. The picture carries the
 * same information as the text because some apps, such as Facebook, leave the text out.
 */
object TrackShare {
    private const val WIDTH = 1080
    private const val HEIGHT = 1330
    private const val MARGIN = 80
    private const val COVER = WIDTH - 2 * MARGIN
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    suspend fun chooser(context: Context, track: Track): Intent = withContext(Dispatchers.IO) {
        val send = Intent(Intent.ACTION_SEND)
            .putExtra(Intent.EXTRA_SUBJECT, "${track.title} · ${track.artist}")
            .putExtra(Intent.EXTRA_TEXT, text(context, track))
        try {
            val picture = save(context, track, draw(context, track))
            send.setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, picture)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Also gives the preview of the system the right to read it
            send.clipData = ClipData.newRawUri(null, picture)
        } catch (_: IOException) {
            // Without free space the text is still worth sending
            send.setType("text/plain")
        }
        Intent.createChooser(send, context.getString(R.string.share_song))
    }

    private fun text(context: Context, track: Track): String = listOfNotNull(
        "${track.title} · ${track.artist}",
        "${context.getString(R.string.info_album)}: ${albumLine(track)}",
        detailLine(context, track)
    ).joinToString("\n")

    private fun albumLine(track: Track) = track.album + track.year.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()

    private fun detailLine(context: Context, track: Track): String = listOfNotNull(
        // MediaStore stores the disc in the thousands
        (track.trackNumber % 1000).takeIf { it > 0 }?.let { "${context.getString(R.string.info_track_number)} $it" },
        track.genre.ifBlank { null },
        DurationFormatter.formatMs(track.durationMs)
    ).joinToString(" · ")

    private fun save(context: Context, track: Track, picture: Bitmap): Uri {
        val folder = File(context.cacheDir, "shared")
        folder.mkdirs()
        // Another app may still be reading the last ones
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        val file = File(folder, "song${track.id}.png")
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    }

    private suspend fun coverOf(context: Context, track: Track): Bitmap {
        val request = ImageRequest.Builder(context).data(track.albumArtUri).allowHardware(false).size(COVER).build()
        return context.imageLoader.execute(request).drawable?.toBitmap() ?: appLogoCover(context, COVER)
    }

    private suspend fun draw(context: Context, track: Track): Bitmap {
        val cover = coverOf(context, track)
        val picture = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(picture)
        canvas.drawColor(Color.BLACK)

        val side = minOf(cover.width, cover.height)
        val left = (cover.width - side) / 2
        val top = (cover.height - side) / 2
        canvas.drawBitmap(
            cover,
            Rect(left, top, left + side, top + side),
            Rect(MARGIN, MARGIN, MARGIN + COVER, MARGIN + COVER),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )

        fun line(text: String, y: Float, font: Int, size: Float, color: Int, spacing: Float = 0f) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = ResourcesCompat.getFont(context, font)
                textSize = size
                letterSpacing = spacing
                this.color = color
                if (font == R.font.space_grotesk) fontVariationSettings = "'wght' 500"
            }
            val shown = TextUtils.ellipsize(text, paint, COVER.toFloat(), TextUtils.TruncateAt.END)
            canvas.drawText(shown, 0, shown.length, MARGIN.toFloat(), y, paint)
        }
        line(track.title, 1090f, R.font.space_grotesk, 64f, Color.WHITE)
        line(track.artist, 1146f, R.font.space_grotesk, 40f, 0xFFE8E8E8.toInt())
        line(albumLine(track).uppercase(), 1212f, R.font.space_mono_regular, 30f, 0xFF999999.toInt(), 0.06f)
        line(detailLine(context, track).uppercase(), 1258f, R.font.space_mono_regular, 30f, 0xFF999999.toInt(), 0.06f)
        return picture
    }
}
