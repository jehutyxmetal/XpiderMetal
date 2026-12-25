package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.scanner.UnreadFiles
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UnreadFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun file(path: String) = File(temp.root, path).apply {
        parentFile!!.mkdirs()
        writeText("x")
    }

    @Test
    fun `finds the songs but not what is hidden on purpose`() {
        listOf(
            "Music/Chill/one.mp3", "Music/two.FLAC", "three.ogg", "Music/Android/four.mp3",
            "Music/one.lrc", "Music/cover.jpg", "Music/.trashed-five.mp3", ".hidden/six.mp3",
            "Android/media/app/seven.mp3", "Sounds/.nomedia", "Sounds/inside/eight.mp3"
        ).forEach(::file)
        assertEquals(
            setOf("Music/Chill/one.mp3", "Music/two.FLAC", "three.ogg", "Music/Android/four.mp3"),
            UnreadFiles.songsIn(temp.root).map { File(it).relativeTo(temp.root).path }.toSet()
        )
    }
}
