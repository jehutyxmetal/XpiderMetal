package com.jehutyx.apps.xpidermetal.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Writes down what the app runs when it opens and in its main screens, so that Android compiles it when it is installed.
 * Best in an emulator, since it installs the release version and clears it: `./gradlew :app:generateReleaseBaselineProfile`
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = targetPackage) {
        allowMusic()
        pressHome()
        startActivityAndWait()
        // The first time it has to find the songs
        device.wait(Until.hasObject(By.scrollable(true)), 10_000)
        scroll()
        listOf("LIBRARY", "BIBLIOTECA").forEach { openTab(it) }
        scroll()
        listOf("NOW PLAYING", "REPRODUCIENDO").forEach { openTab(it) }
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.openTab(tab: String) {
        val label = device.findObject(By.text(tab)) ?: return
        label.click()
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.scroll() {
        val list = device.findObjects(By.scrollable(true)).maxByOrNull { it.visibleBounds.height() } ?: return
        list.setGestureMargin(device.displayWidth / 5)
        list.fling(Direction.DOWN)
        device.waitForIdle()
    }
}

internal val targetPackage: String
    get() = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.jehutyx.apps.xpidermetal"

/** Without it there is only a button to ask for it. */
internal fun MacrobenchmarkScope.allowMusic() {
    listOf("READ_MEDIA_AUDIO", "POST_NOTIFICATIONS", "READ_EXTERNAL_STORAGE").forEach {
        device.executeShellCommand("pm grant $packageName android.permission.$it")
    }
    // The app asks for it over its first screen
    device.executeShellCommand("appops set $packageName MANAGE_EXTERNAL_STORAGE allow")
}
