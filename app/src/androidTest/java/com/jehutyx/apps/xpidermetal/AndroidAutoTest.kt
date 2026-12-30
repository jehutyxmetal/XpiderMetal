package com.jehutyx.apps.xpidermetal

import android.content.ComponentName
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.net.Uri
import android.os.Bundle
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.player.AutoMediaTree
import com.jehutyx.apps.xpidermetal.player.CarCovers
import com.jehutyx.apps.xpidermetal.player.LastQueueStore
import com.jehutyx.apps.xpidermetal.player.XpiderPlaybackService
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileNotFoundException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import androidx.media3.session.MediaController as Media3Controller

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

    /**
     * The platform API cannot change the shuffle mode, so this uses Media3, and leaves it as the user had it.
     * Only once something plays: the service brings back the mode of the last queue when it starts.
     */
    private fun withoutShuffle(block: () -> Unit) {
        val token = SessionToken(context, ComponentName(context, XpiderPlaybackService::class.java))
        val player = Media3Controller.Builder(context, token)
            .setApplicationLooper(context.mainLooper)
            .buildAsync()
            .get(10, TimeUnit.SECONDS)
        val store = LastQueueStore(context)
        fun shuffle(isEnabled: Boolean) {
            instrumentation.runOnMainSync { player.shuffleModeEnabled = isEnabled }
            waitFor("Shuffle $isEnabled") { store.load()?.isShuffled == isEnabled }
        }
        var wasShuffled = false
        instrumentation.runOnMainSync { wasShuffled = player.shuffleModeEnabled }
        try {
            shuffle(false)
            block()
        } finally {
            shuffle(wasShuffled)
            // The app is killed when the tests end, which can be before the mode is written to the disk
            context.getSharedPreferences("last_queue", Context.MODE_PRIVATE).edit().commit()
            instrumentation.runOnMainSync { player.release() }
        }
    }

    @Test
    fun theTabsFitInTheCar() = assertEquals(
        listOf(AutoMediaTree.ALBUMS_ID, AutoMediaTree.ARTISTS_ID, AutoMediaTree.PLAYLISTS_ID, AutoMediaTree.MORE_ID),
        children(browser.root).map { it.mediaId }
    )

    @Test
    fun theRadioAndThePodcastsAreUnderMore() {
        val more = children(AutoMediaTree.MORE_ID).map { it.mediaId }
        assertEquals(listOf(AutoMediaTree.RADIO_ID, AutoMediaTree.PODCASTS_ID), more.takeLast(2))
        // Only what the user has, which may be nothing
        val station = children(AutoMediaTree.RADIO_ID).firstOrNull() ?: return
        controller.transportControls.playFromMediaId(station.mediaId, Bundle.EMPTY)
        waitFor("The station") { controller.metadata?.description?.mediaId == station.mediaId }
        controller.transportControls.pause()
    }

    @Test
    fun aSongPlaysWithTheRestOfItsAlbum() {
        val songs = albumSongs()
        val titles = songs.map { it.description.title.toString() }
        controller.transportControls.playFromMediaId(songs[0].mediaId, Bundle.EMPTY)
        waitFor("The first song") { title() == titles[0] && controller.queue?.size == songs.size }
        withoutShuffle {
            controller.transportControls.skipToNext()
            waitFor("The next song") { title() == titles[1] }
        }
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

    private fun button(name: String) = controller.playbackState?.customActions.orEmpty().firstOrNull { it.action.endsWith(name) }

    /** Not the first one, which another test waits for. */
    private fun playTheLastSong() {
        val song = albumSongs().last()
        controller.transportControls.playFromMediaId(song.mediaId, Bundle.EMPTY)
        waitFor("The last song") { title() == song.description.title.toString() }
    }

    /** Presses it twice, so that everything is left as the user had it. */
    private fun changesAndComesBack(name: String) {
        waitFor("The button $name") { button(name) != null }
        // The one of the song that was playing before may still be there
        Thread.sleep(1_000)
        val icon = button(name)!!.icon
        var isChanged = false
        fun press() {
            controller.transportControls.sendCustomAction(button(name)!!.action, null)
            isChanged = !isChanged
        }
        try {
            press()
            waitFor("The other icon of $name") { button(name)?.icon != icon }
            press()
            waitFor("The same icon of $name") { button(name)?.icon == icon }
        } finally {
            if (isChanged) press()
        }
    }

    @Test
    fun theFavoriteButtonFollowsTheSong() {
        playTheLastSong()
        changesAndComesBack("FAVORITE")
    }

    @Test
    fun theShuffleButtonFollowsTheMode() {
        playTheLastSong()
        changesAndComesBack("SHUFFLE")
        context.getSharedPreferences("last_queue", Context.MODE_PRIVATE).edit().commit()
    }

    @Test
    fun theCoversOfTheListsAreDots() {
        val cover = children(AutoMediaTree.ALBUMS_ID).first().description.iconUri!!
        val bitmap = context.contentResolver.openInputStream(cover).use(BitmapFactory::decodeStream)
        assertEquals(bitmap.width, bitmap.height)
        // The gap between four dots
        assertEquals(Color.BLACK, bitmap.getPixel(0, 0))
        assertThrows(FileNotFoundException::class.java) {
            context.contentResolver.openInputStream(cover.buildUpon().appendPath("other").build())
        }
    }

    @Test
    fun aCoverIsDrawnOnlyOnce() {
        CarCovers.forgetDrawn(context)
        fun drawn() = CarCovers.folder(context).listFiles().orEmpty().associate { it.name to it.lastModified() }
        fun read(cover: Uri) = context.contentResolver.openInputStream(cover)!!.use { it.readBytes() }
        val covers = children(AutoMediaTree.ALBUMS_ID).mapNotNull { it.description.iconUri }.distinct()
        val first = covers.map(::read)
        val kept = drawn()
        assumeTrue("No album has a cover", kept.isNotEmpty())
        assertTrue(kept.keys.all { it.endsWith(".png") })
        Thread.sleep(20)
        covers.map(::read).zip(first).forEach { (again, before) -> assertArrayEquals(before, again) }
        assertEquals(kept, drawn())
    }
}
