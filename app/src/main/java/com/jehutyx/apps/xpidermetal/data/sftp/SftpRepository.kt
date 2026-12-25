package com.jehutyx.apps.xpidermetal.data.sftp

import com.jehutyx.apps.xpidermetal.core.model.SftpAccount
import com.jehutyx.apps.xpidermetal.data.prefs.Secret
import com.jehutyx.apps.xpidermetal.data.prefs.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SftpRepository @Inject constructor(private val secretStore: SecretStore) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Null until it is set up. */
    val account: Flow<SftpAccount?> = secretStore.secrets
        .map { secrets ->
            secrets[Secret.SFTP_ACCOUNT]?.let { stored ->
                runCatching { json.decodeFromString<SftpAccount>(stored) }.getOrNull()
            }
        }
        .distinctUntilChanged()

    val canUpload: Flow<Boolean> = account.map { !it?.libraries.isNullOrEmpty() }.distinctUntilChanged()

    /** Stores it only if it works, with permission to write in every library. */
    suspend fun checkAndSave(account: SftpAccount) {
        withContext(Dispatchers.IO) {
            SftpClient.connect(account).use { connection ->
                account.libraries.forEach { connection.checkWritable(it.path) }
            }
        }
        secretStore.set(Secret.SFTP_ACCOUNT, json.encodeToString(account))
    }

    suspend fun remove() = secretStore.set(Secret.SFTP_ACCOUNT, "")
}
