package com.jehutyx.apps.xpidermetal

import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.player.DotMatrixBitmapLoader
import com.jehutyx.apps.xpidermetal.ui.components.appLogoCover
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@UnstableApi
@RunWith(AndroidJUnit4::class)
class DotMatrixBitmapLoaderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val loader = DotMatrixBitmapLoader(
        DataSourceBitmapLoader(context),
        DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get()
    ) { appLogoCover(context, 384) }

    private fun load(metadata: MediaMetadata): Bitmap = loader.loadBitmapFromMetadata(metadata).get(10, TimeUnit.SECONDS)

    @Test
    fun aSongWithoutCoverGetsTheLogo() {
        val bitmap = load(MediaMetadata.EMPTY)
        assertTrue(bitmap.width > 0)
    }

    @Test
    fun aCoverThatFailsGetsTheLogo() {
        val missing = Uri.parse("content://media/external/audio/albumart/1")
        val bitmap = load(MediaMetadata.Builder().setArtworkUri(missing).build())
        assertTrue(bitmap.sameAs(load(MediaMetadata.EMPTY)))
    }

    @Test
    fun theSameCoverIsDrawnOnce() {
        assertSame(load(MediaMetadata.EMPTY), load(MediaMetadata.Builder().setTitle("Other").build()))
    }
}
