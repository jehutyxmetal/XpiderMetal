package com.xpidermetal.app

import android.content.ComponentName
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xpidermetal.app.player.AutoMediaTree
import com.xpidermetal.app.player.XpiderPlaybackService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Browses and plays like Android Auto does, with the platform API. Needs an album of two songs or more on the phone. */
@RunWith(AndroidJUnit4::class)
class AndroidAutoTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var browser: MediaBrowser
    private lateinit var controller: MediaController

    @Before
    fun connect() {
        val connected = CountDownLatch(1)
        instrumentation.runOnMainSync {
            browser = MediaBrowser(
                context, ComponentName(context, XpiderPlaybackService::class.java),
                object : MediaBrowser.ConnectionCallback() {
                    override fun onConnected() = connected.countDown()
                }, null
            )
            browser.connect()
        }
        assertTrue(connected.await(10, TimeUnit.SECONDS))
        controller = MediaController(context, browser.sessionToken)
    }

    @After
    fun disconnect() {
        controller.transportControls.pause()
        instrumentation.runOnMainSync { browser.disconnect() }
    }

    private fun children(id: String): List<MediaBrowser.MediaItem> {
        val loaded = CountDownLatch(1)
        var items = emptyList<MediaBrowser.MediaItem>()
        instrumentation.runOnMainSync {
            browser.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                    items = children
                    loaded.countDown()
                }
            })
        }
        assertTrue("Nothing came for $id", loaded.await(10, TimeUnit.SECONDS))
        return items
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("$what: ${title()}, queue of ${controller.queue?.size}", System.currentTimeMillis() < end)
            Thread.sleep(50)
        }
    }

    private fun title() = controller.metadata?.description?.title?.toString()

    private fun albumSongs(): List<MediaBrowser.MediaItem> {
        val songs = children(AutoMediaTree.ALBUMS_ID).asSequence().map { children(it.mediaId!!) }.firstOrNull { it.size > 1 }
        assumeTrue("No album with several songs", songs != null)
        return songs!!
    }

    @Test
    fun theTabsFitInTheCar() = assertEquals(
        listOf(AutoMediaTree.ALBUMS_ID, AutoMediaTree.ARTISTS_ID, AutoMediaTree.PLAYLISTS_ID, AutoMediaTree.MORE_ID),
        children(browser.root).map { it.mediaId }
    )

    @Test
    fun aSongPlaysWithTheRestOfItsAlbum() {
        val songs = albumSongs()
        val titles = songs.map { it.description.title.toString() }
        controller.transportControls.playFromMediaId(songs[0].mediaId, Bundle.EMPTY)
        waitFor("The first song") { title() == titles[0] && controller.queue?.size == songs.size }
        controller.transportControls.skipToNext()
        waitFor("The next song") { title() == titles[1] }
    }

    @Test
    fun aSongInTheMiddleStartsThere() {
        val songs = albumSongs()
        controller.transportControls.playFromMediaId(songs.last().mediaId, Bundle.EMPTY)
        waitFor("The last song") {
            title() == songs.last().description.title.toString() && controller.queue?.size == songs.size
        }
    }

    @Test
    fun playsWhatIsAskedByVoice() {
        val song = albumSongs()[1].description.title.toString()
        controller.transportControls.playFromSearch(song, Bundle.EMPTY)
        waitFor("What was asked") { title() == song }
    }
}
