package com.jehutyx.apps.xpidermetal.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.core.graphics.createBitmap
import com.jehutyx.apps.xpidermetal.R

/** The launcher art leaves an empty margin around the circle: this makes it almost as large as the cover. */
private const val LOGO_SCALE = 1.45f

/** In place of a cover that is missing. */
@Composable
fun AppLogoCover(modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clipToBounds()
            .background(androidx.compose.ui.graphics.Color(0xFF111111))
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().scale(LOGO_SCALE)
        )
    }
}

/** The same, for what is not drawn with Compose. */
fun appLogoCover(context: Context, size: Int): Bitmap {
    val logo = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher_foreground)
    val margin = (logo.width * (1 - 1 / LOGO_SCALE) / 2).toInt()
    val bitmap = createBitmap(size, size)
    Canvas(bitmap).apply {
        drawColor(Color.rgb(0x11, 0x11, 0x11))
        drawBitmap(
            logo,
            Rect(margin, margin, logo.width - margin, logo.height - margin),
            Rect(0, 0, size, size),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )
    }
    return bitmap
}
