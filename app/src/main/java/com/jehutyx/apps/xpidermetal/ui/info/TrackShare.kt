package com.jehutyx.apps.xpidermetal.ui.info

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.ui.components.PictureShare
import com.jehutyx.apps.xpidermetal.ui.components.appLogoCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What a song and its album are, for other apps. Never the file of the song. The picture carries the
 * same information as the text because some apps, such as Facebook, leave the text out.
 */
object TrackShare {
    private const val WIDTH = 1080
    private const val HEIGHT = 1330
    private const val MARGIN = 80
    private const val COVER = WIDTH - 2 * MARGIN

    suspend fun chooser(context: Context, track: Track): Intent = withContext(Dispatchers.IO) {
        PictureShare.chooser(
            context, context.getString(R.string.share_song), subject = "${track.title} · ${track.artist}", text = text(context, track),
            name = "song${track.id}", picture = draw(context, track)
        )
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
