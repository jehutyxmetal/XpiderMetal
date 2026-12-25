package com.jehutyx.apps.xpidermetal.data.prefs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

enum class Secret(keyName: String) {
    MUSIXMATCH_API_KEY("musixmatch_api_key"),
    GENIUS_ACCESS_TOKEN("genius_access_token"),
    GEMINI_API_KEY("gemini_api_key"),
    OPENAI_API_KEY("openai_api_key"),
    WHISPERX_AUTH_TOKEN("whisperx_auth_token"),
    LOCAL_AI_KEY("local_ai_key"),
    LOCAL_IMAGE_KEY("local_image_key"),
    JELLYFIN_ACCOUNT("jellyfin_account"),
    JELLYFIN_DEVICE_ID("jellyfin_device_id"),
    SFTP_ACCOUNT("sftp_account");

    internal val key = stringPreferencesKey(keyName)
}

// The file name is also in res/xml/backup_rules.xml and data_extraction_rules.xml
private val Context.secretsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "xpidermetal_secrets",
    produceMigrations = { context -> listOf(PlainTextKeysMigration(context)) }
)

/** API keys, the Jellyfin session and the SFTP account, encrypted with a key that never leaves this device and left out of backups. */
@Singleton
class SecretStore @Inject constructor(@ApplicationContext private val context: Context) {

    val secrets: Flow<Map<Secret, String>> = context.secretsDataStore.data
        .map { prefs ->
            Secret.entries.mapNotNull { secret ->
                prefs[secret.key]?.let(SecretCipher::decrypt)?.let { secret to it }
            }.toMap()
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    suspend fun set(secret: Secret, value: String) {
        val clean = value.trim()
        // Encrypted inside the transaction, so quick edits can't be stored out of order
        context.secretsDataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(secret.key) else prefs[secret.key] = SecretCipher.encrypt(clean)
        }
    }
}

/** Up to 0.4.0 the keys were stored as plain text next to the other settings. */
internal class PlainTextKeysMigration(private val context: Context) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val settings = context.settingsDataStore.data.first()
        return Secret.entries.any { it.key in settings }
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val settings = context.settingsDataStore.data.first()
        return currentData.toMutablePreferences().apply {
            for (secret in Secret.entries) {
                val plain = settings[secret.key]?.takeIf { it.isNotBlank() } ?: continue
                if (secret.key !in this) this[secret.key] = SecretCipher.encrypt(plain)
            }
        }
    }

    override suspend fun cleanUp() {
        context.settingsDataStore.edit { settings -> Secret.entries.forEach { settings.remove(it.key) } }
    }
}

private object SecretCipher {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "xpidermetal_secrets"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** Keystore calls are slow and settings are re-read on every change. */
    private val decrypted = ConcurrentHashMap<String, String>()

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val bytes = cipher.iv + cipher.doFinal(plain.toByteArray())
        return Base64.encodeToString(bytes, Base64.NO_WRAP).also { decrypted[it] = plain }
    }

    /** Null if the key is gone, e.g. app data copied to another device. */
    fun decrypt(encoded: String): String? = decrypted[encoded] ?: runCatching {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        }
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()?.also { decrypted[encoded] = it }

    @Synchronized
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }
}
