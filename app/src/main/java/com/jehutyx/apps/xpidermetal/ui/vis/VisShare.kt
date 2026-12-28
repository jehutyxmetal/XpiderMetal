package com.jehutyx.apps.xpidermetal.ui.vis

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.withTranslation
import coil.imageLoader
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.ui.components.PictureShare
import com.jehutyx.apps.xpidermetal.ui.settings.REPOSITORY
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The profile as a picture and as text, for other apps. Never the comments: they are only for whoever wrote them. */
internal object VisShare {
    private const val WIDTH = 1080
    private const val MAX_HEIGHT = 2600
    private const val MARGIN = 80
    private const val INSIDE = WIDTH - 2 * MARGIN
    private const val COVERS = 5
    private const val COVER_GAP = 16
    private const val COVER = (INSIDE - (COVERS - 1) * COVER_GAP) / COVERS
    private const val SEGMENTS = 20
    private const val QUIET = 0xFF999999.toInt()
    private const val EMPTY = 0xFF2A2A2A.toInt()

    suspend fun chooser(context: Context, state: VisUiState, picture: Bitmap): Intent = withContext(Dispatchers.IO) {
        PictureShare.chooser(
            context, context.getString(R.string.vis_share_title), subject = titleOf(context, state), text = text(context, state),
            name = "vis_profile", picture = picture
        )
    }

    private fun titleOf(context: Context, state: VisUiState) =
        context.getString(R.string.vis_share_subject, context.getString(state.profile?.mood?.visName ?: R.string.vis_play))

    private fun traitsOf(context: Context, state: VisUiState): List<Pair<String, Float>> =
        state.profile?.traits.orEmpty().map { (trait, value) -> context.getString(trait.label) to value }

    private fun playOf(context: Context, state: VisUiState): List<Pair<String, Float>> =
        state.play?.traits.orEmpty().map { (trait, value) -> context.getString(trait.label) to value }

    private fun factsOf(context: Context, profile: VisProfile): String = listOfNotNull(
        profile.topArtist, profile.topGenre, profile.decade?.let { context.getString(R.string.vis_widget_decade, it) },
        context.resources.getQuantityString(R.plurals.songs, profile.songs, profile.songs)
    ).joinToString(" · ")

    private fun percent(value: Float) = "${(value * 100).roundToInt()} %"

    private fun text(context: Context, state: VisUiState): String = buildList {
        add(titleOf(context, state))
        state.profile?.let {
            add(context.getString(it.mood.visDescription))
            add(factsOf(context, it))
            add(traitsOf(context, state).joinToString(" · ") { (name, value) -> "$name ${percent(value)}" })
        }
        val play = playOf(context, state)
        if (play.isNotEmpty()) add("${context.getString(R.string.vis_play)}: " + play.joinToString(" · ") { (name, value) -> "$name ${percent(value)}" })
        add(context.getString(R.string.vis_share_note))
        add("${context.getString(R.string.vis_share_get)}: $REPOSITORY")
    }.joinToString("\n\n")

    /** As tall as what there is to tell. */
    suspend fun draw(context: Context, state: VisUiState): Bitmap = withContext(Dispatchers.Default) {
        val covers = state.songs.distinctBy { it.albumId }.mapNotNull { it.albumArtUri }.take(COVERS * 3).readable(context)
        val tall = createBitmap(WIDTH, MAX_HEIGHT)
        val page = Page(context, Canvas(tall))
        with(page) {
            canvas.drawColor(Color.BLACK)
            line(context.getString(R.string.app_name).uppercase(), R.font.space_mono_bold, 30f, VisGold.toArgb(), spacing = 0.12f)
            space(36)
            if (covers.isNotEmpty()) {
                covers(covers)
                space(56)
            }
            state.profile?.let { profile ->
                line(context.getString(profile.mood.visName), R.font.space_grotesk, 84f, Color.WHITE)
                space(12)
                paragraph(context.getString(profile.mood.visDescription), 38f, 0xFFE8E8E8.toInt())
                space(24)
                paragraph(factsOf(context, profile), 32f, VisGold.toArgb())
                space(44)
                bars(traitsOf(context, state))
            }
            val play = playOf(context, state)
            if (play.isNotEmpty()) {
                space(36)
                line(context.getString(R.string.vis_play).uppercase(), R.font.space_mono_bold, 30f, VisGold.toArgb(), spacing = 0.12f)
                space(24)
                bars(play)
            }
            space(28)
            paragraph(context.getString(R.string.vis_share_note), 28f, QUIET)
            space(36)
            line(context.getString(R.string.vis_share_get).uppercase(), R.font.space_mono_bold, 30f, VisGold.toArgb(), spacing = 0.12f)
            space(12)
            line(REPOSITORY.removePrefix("https://"), R.font.space_grotesk, 38f, Color.WHITE)
        }
        val height = (page.y + MARGIN).roundToInt().coerceAtMost(MAX_HEIGHT)
        Bitmap.createBitmap(tall, 0, 0, WIDTH, height).also { if (it !== tall) tall.recycle() }
    }

    /** The first ones that can be read: many songs say that they have a cover and don't. */
    private suspend fun List<String>.readable(context: Context): List<Bitmap> {
        val found = ArrayList<Bitmap>()
        for (uri in this) {
            if (found.size == COVERS) break
            val request = ImageRequest.Builder(context).data(uri).allowHardware(false).size(COVER).build()
            context.imageLoader.execute(request).drawable?.toBitmap()?.let(found::add)
        }
        return found
    }

    /** Writes from the top to the bottom. */
    private class Page(private val context: Context, val canvas: Canvas) {
        var y = MARGIN.toFloat()
            private set

        fun space(height: Int) {
            y += height
        }

        private fun paint(font: Int, size: Float, color: Int, spacing: Float = 0f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, font)
            textSize = size
            letterSpacing = spacing
            this.color = color
            if (font == R.font.space_grotesk) fontVariationSettings = "'wght' 500"
        }

        fun line(text: String, font: Int, size: Float, color: Int, spacing: Float = 0f) {
            val paint = paint(font, size, color, spacing)
            // A name is better small than cut
            while (paint.measureText(text) > INSIDE && paint.textSize > size * 0.6f) paint.textSize -= 2f
            val shown = TextUtils.ellipsize(text, paint, INSIDE.toFloat(), TextUtils.TruncateAt.END)
            y -= paint.fontMetrics.ascent
            canvas.drawText(shown, 0, shown.length, MARGIN.toFloat(), y, paint)
            y += paint.fontMetrics.descent
        }

        fun paragraph(text: String, size: Float, color: Int) {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint(R.font.space_grotesk, size, color), INSIDE)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.12f).build()
            canvas.withTranslation(MARGIN.toFloat(), y) { layout.draw(this) }
            y += layout.height
        }

        fun covers(covers: List<Bitmap>) {
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            covers.forEachIndexed { index, cover ->
                val side = minOf(cover.width, cover.height)
                val left = (cover.width - side) / 2
                val top = (cover.height - side) / 2
                val x = MARGIN + index * (COVER + COVER_GAP).toFloat()
                canvas.drawBitmap(cover, Rect(left, top, left + side, top + side), RectF(x, y, x + COVER, y + COVER), paint)
            }
            y += COVER
        }

        fun bars(values: List<Pair<String, Float>>) = values.forEach { (name, value) ->
            val names = paint(R.font.space_grotesk, 34f, Color.WHITE)
            val numbers = paint(R.font.space_mono_regular, 30f, Color.WHITE)
            y -= names.fontMetrics.ascent
            canvas.drawText(name, MARGIN.toFloat(), y, names)
            val number = percent(value)
            canvas.drawText(number, WIDTH - MARGIN - numbers.measureText(number), y, numbers)
            y += names.fontMetrics.descent + 6
            val step = INSIDE / SEGMENTS.toFloat()
            val fill = Paint()
            repeat(SEGMENTS) { index ->
                fill.color = if (value * SEGMENTS > index) VisGold.toArgb() else EMPTY
                canvas.drawRect(MARGIN + index * step, y, MARGIN + (index + 1) * step - 5, y + 16, fill)
            }
            y += 16 + 22
        }
    }
}
