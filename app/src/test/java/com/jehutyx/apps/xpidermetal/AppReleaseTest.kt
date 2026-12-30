package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.update.AppRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseTest {
    private fun answer(tag: String, apk: String) = """{"tag_name":"$tag","html_url":"https://github.com/o/r/releases/tag/$tag","body":"## New",
        "assets":[{"name":"SHA256SUMS.txt","size":99,"browser_download_url":"https://github.com/o/r/s.txt"},$apk]}"""

    private val apk = """{"name":"App-1.0.93-universal.apk","size":720,"digest":"sha256:E4A2","browser_download_url":"https://github.com/o/r/a.apk"}"""

    @Test
    fun theApkOfTheReleaseIsFound() {
        val release = AppRelease.parse(answer("v1.0.93", apk))!!
        assertEquals(AppRelease("1.0.93", "## New", "https://github.com/o/r/releases/tag/v1.0.93", "https://github.com/o/r/a.apk", 720, "e4a2"), release)
    }

    @Test
    fun whatIsNotAReleaseWithAnApkIsLeftOut() {
        assertNull(AppRelease.parse("<html>"))
        assertNull(AppRelease.parse("""{"message":"Not Found"}"""))
        assertNull(AppRelease.parse(answer("v1.0.93", """{"name":"notes.txt"}""")))
        assertNull(AppRelease.parse(answer("nightly", apk)))
        assertNull(AppRelease.parse(answer("v1.0.93", apk.replace("https://github.com", "http://other.example"))))
    }

    @Test
    fun theVersionsAreComparedAsNumbers() {
        fun release(version: String) = AppRelease(version, "", "", "", 0)
        assertTrue(release("1.0.100").isNewerThan("1.0.99"))
        assertTrue(release("1.1").isNewerThan("1.0.110-debug"))
        assertFalse(release("1.0.110").isNewerThan("1.0.110-debug"))
        assertFalse(release("1.0.93").isNewerThan("1.0.110"))
        assertFalse(release("1.0").isNewerThan("1.0.0"))
    }

    @Test
    fun theMarksOfTheNotesAreTakenOut() {
        assertEquals("News\n\n• Radio: see the page\n  • More", AppRelease.plain("## News\n\n- **Radio:** see [the page](https://a.b)\n  - `More`\n"))
    }
}
