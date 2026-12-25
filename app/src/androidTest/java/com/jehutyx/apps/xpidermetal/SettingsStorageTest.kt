package com.jehutyx.apps.xpidermetal

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.core.util.AppLocale
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.prefs.PlainTextKeysMigration
import com.jehutyx.apps.xpidermetal.data.prefs.Secret
import com.jehutyx.apps.xpidermetal.data.prefs.SecretStore
import com.jehutyx.apps.xpidermetal.data.prefs.settingsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SettingsStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun secretsAreEncryptedOnDiskInTheFileExcludedFromBackups() = runBlocking {
        val store = SecretStore(context)
        store.set(Secret.OPENAI_API_KEY, " plain-test-value ")
        try {
            assertEquals("plain-test-value", store.secrets.first()[Secret.OPENAI_API_KEY])
            val file = File(context.filesDir, "datastore/xpidermetal_secrets.preferences_pb")
            assertTrue(file.exists())
            assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("plain-test-value"))
        } finally {
            store.set(Secret.OPENAI_API_KEY, "")
        }
        assertEquals(null, store.secrets.first()[Secret.OPENAI_API_KEY])
    }

    @Test
    fun plainTextKeysAreMovedOutOfTheSettings() = runBlocking {
        context.settingsDataStore.edit { it[Secret.GEMINI_API_KEY.key] = "old-plain-value" }
        val migration = PlainTextKeysMigration(context)

        assertTrue(migration.shouldMigrate(emptyPreferences()))
        val moved = migration.migrate(emptyPreferences())[Secret.GEMINI_API_KEY.key]
        migration.cleanUp()

        assertNotNull(moved)
        assertFalse(moved!!.contains("old-plain-value"))
        assertFalse(migration.shouldMigrate(emptyPreferences()))
    }

    @Test
    fun chosenLanguageIsUsedOutsideActivities() {
        val previous = AppLocale.tag(context)
        val strings = AppStrings(context)
        try {
            AppLocale.setTag(context, "es")
            assertEquals("Canciones", strings.get(R.string.tab_songs))
            assertEquals("1 canción", strings.plural(R.plurals.songs, 1))
            AppLocale.setTag(context, "en")
            assertEquals("Songs", strings.get(R.string.tab_songs))
        } finally {
            AppLocale.setTag(context, previous)
        }
    }
}
