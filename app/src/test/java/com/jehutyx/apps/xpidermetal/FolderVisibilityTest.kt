package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.FolderVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderVisibilityTest {
    private val removed = setOf("Music", "Music/Metal", "Music/Metal/Live", "Music/Metalcore", "Download")

    @Test
    fun addingAFolderRestoresItAndItsSubfoldersOnly() {
        assertEquals(
            setOf("Music", "Music/Metalcore", "Download"),
            FolderVisibility.afterAdding("Music/Metal", removed)
        )
    }

    @Test
    fun addingTheStorageRootRestoresEverything() {
        assertEquals(emptySet<String>(), FolderVisibility.afterAdding("", removed))
    }

    @Test
    fun aSharedPrefixIsNotTheSameFolder() {
        assertTrue(FolderVisibility.isInside("music/metal", "Music/Metal"))
        assertFalse(FolderVisibility.isInside("Music/Metalcore", "Music/Metal"))
    }
}
