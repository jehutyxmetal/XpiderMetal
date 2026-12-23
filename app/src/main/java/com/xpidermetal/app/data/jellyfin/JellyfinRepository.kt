package com.xpidermetal.app.data.jellyfin

import android.os.Build
import com.xpidermetal.app.BuildConfig
import com.xpidermetal.app.core.model.JellyfinAccount
import com.xpidermetal.app.core.model.JellyfinPermissions
import com.xpidermetal.app.core.util.JellyfinUrl
import com.xpidermetal.app.data.prefs.Secret
import com.xpidermetal.app.data.prefs.SecretStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The Jellyfin session. All of it is stored encrypted and is left out of backups, see [SecretStore]. */
@Singleton
class JellyfinRepository @Inject constructor(
    private val client: JellyfinClient,
    private val secretStore: SecretStore
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** One change of the session at a time, so a slow refresh can't bring back a closed one. */
    private val sessionMutex = Mutex()

    /** Null without a server. An account whose session ended is kept, to sign in again. */
    val account: Flow<JellyfinAccount?> = secretStore.secrets
        .map { secrets ->
            secrets[Secret.JELLYFIN_ACCOUNT]?.let { stored ->
                runCatching { json.decodeFromString<JellyfinAccount>(stored) }.getOrNull()
            }
        }
        .distinctUntilChanged()

    suspend fun checkServer(address: String): JellyfinServerInfo = client.serverInfo(parse(address))

    suspend fun login(address: String, userName: String, password: String) = sessionMutex.withLock {
        val server = parse(address)
        val info = client.serverInfo(server)
        val login = client.login(server, device(), userName.trim(), password)
        // The server already opened the session: leaving now would lose its token
        withContext(NonCancellable) {
            save(
                JellyfinAccount(
                    serverUrl = server.toString(),
                    serverName = info.name.orEmpty().ifBlank { server.host },
                    serverVersion = info.version.orEmpty(),
                    userId = login.user.id,
                    userName = login.user.name ?: userName.trim(),
                    accessToken = login.accessToken,
                    permissions = login.user.policy?.toPermissions() ?: JellyfinPermissions()
                )
            )
        }
    }

    /** Reads the server and the permissions again, which an administrator can change at any time. */
    suspend fun refresh() = sessionMutex.withLock {
        val current = account.first()?.takeIf { it.isSignedIn } ?: return@withLock
        val server = parse(current.serverUrl)
        val info = client.serverInfo(server)
        val user = try {
            client.currentUser(server, device(), current.accessToken)
        } catch (e: JellyfinException) {
            if (e.failure == JellyfinFailure.SIGNED_OUT) save(current.copy(accessToken = ""))
            throw e
        }
        save(
            current.copy(
                serverName = info.name.orEmpty().ifBlank { current.serverName },
                serverVersion = info.version ?: current.serverVersion,
                userName = user.name ?: current.userName,
                permissions = user.policy?.toPermissions() ?: JellyfinPermissions()
            )
        )
    }

    /** Always forgets the session here. False if the server could not be told to end it too. */
    suspend fun logout(): Boolean = withContext(NonCancellable) {
        sessionMutex.withLock {
            val current = account.first() ?: return@withLock true
            secretStore.set(Secret.JELLYFIN_ACCOUNT, "")
            if (!current.isSignedIn) return@withLock true
            try {
                client.logout(parse(current.serverUrl), device(), current.accessToken)
                true
            } catch (e: JellyfinException) {
                e.failure == JellyfinFailure.SIGNED_OUT
            }
        }
    }

    private suspend fun save(account: JellyfinAccount) =
        secretStore.set(Secret.JELLYFIN_ACCOUNT, json.encodeToString(account))

    private suspend fun device(): JellyfinDevice {
        val id = secretStore.secrets.first()[Secret.JELLYFIN_DEVICE_ID]
            ?: UUID.randomUUID().toString().also { secretStore.set(Secret.JELLYFIN_DEVICE_ID, it) }
        return JellyfinDevice(id = id, name = Build.MODEL, appVersion = BuildConfig.VERSION_NAME)
    }

    private fun parse(address: String): HttpUrl = when (val result = JellyfinUrl.parse(address)) {
        is JellyfinUrl.Result.Valid -> result.url
        JellyfinUrl.Result.Invalid -> throw JellyfinException(JellyfinFailure.INVALID_URL)
        JellyfinUrl.Result.Insecure -> throw JellyfinException(JellyfinFailure.INSECURE_URL)
    }
}
