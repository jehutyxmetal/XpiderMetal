package com.jehutyx.apps.xpidermetal.data.jellyfin

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.core.model.JellyfinAccount
import com.jehutyx.apps.xpidermetal.core.model.JellyfinPermissions
import com.jehutyx.apps.xpidermetal.core.util.JellyfinUrl
import com.jehutyx.apps.xpidermetal.data.db.JellyfinDao
import com.jehutyx.apps.xpidermetal.data.prefs.Secret
import com.jehutyx.apps.xpidermetal.data.prefs.SecretStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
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
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** The Jellyfin session. All of it is stored encrypted and is left out of backups, see [SecretStore]. */
@Singleton
class JellyfinRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val client: JellyfinClient,
    private val secretStore: SecretStore,
    private val dao: JellyfinDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** One change of the session at a time, so a slow refresh can't bring back a closed one. */
    private val sessionMutex = Mutex()

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val addressMutex = Mutex()

    /** Changes with the network and with the account: what was found out before is no longer valid. */
    private val generation = AtomicInteger()

    @Volatile
    private var connected: Pair<Int, JellyfinSession>? = null

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                generation.incrementAndGet()
            }
        })
    }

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
        val previous = account.first()
        // The server already opened the session: leaving now would lose its token
        withContext(NonCancellable) {
            // The songs of another user or server
            if (previous?.userId != login.user.id) dao.clear()
            save(
                JellyfinAccount(
                    serverUrl = server.toString(),
                    serverName = info.name.orEmpty().ifBlank { server.host },
                    serverVersion = info.version.orEmpty(),
                    userId = login.user.id,
                    userName = login.user.name ?: userName.trim(),
                    accessToken = login.accessToken,
                    permissions = login.user.policy?.toPermissions() ?: JellyfinPermissions(),
                    serverId = info.id.orEmpty(),
                    awayUrl = previous?.takeIf { it.serverId == info.id }?.awayUrl.orEmpty()
                )
            )
        }
    }

    /** Reads the server and the permissions again, which an administrator can change at any time. */
    suspend fun refresh() {
        if (account.first()?.isSignedIn != true) return
        val (info, user) = withSession { session ->
            client.serverInfo(session.server) to client.currentUser(session.server, session.device, session.token)
        }
        sessionMutex.withLock {
            // It may have been closed meanwhile
            val current = account.first()?.takeIf { it.isSignedIn && it.userId == user.id } ?: return@withLock
            save(
                current.copy(
                    serverId = info.id.orEmpty(),
                    serverName = info.name.orEmpty().ifBlank { current.serverName },
                    serverVersion = info.version ?: current.serverVersion,
                    userName = user.name ?: current.userName,
                    permissions = user.policy?.toPermissions() ?: JellyfinPermissions()
                )
            )
        }
    }

    /**
     * The session, at the first address where this very server answers. Checking who answers matters:
     * in another network the address at home can belong to a stranger, who would receive the token.
     */
    suspend fun session(): JellyfinSession = addressMutex.withLock {
        val current = generation.get()
        connected?.let { (found, session) -> if (found == current) return@withLock session }
        val account = account.first()?.takeIf { it.isSignedIn } ?: throw JellyfinException(JellyfinFailure.SIGNED_OUT)
        val home = parse(account.serverUrl)
        val addresses = listOfNotNull(home, account.awayUrl.takeIf { it.isNotEmpty() }?.let(::parse)).distinct()
        val server = findServer(addresses, account.serverId)
        JellyfinSession(server, device(), account.userId, account.accessToken, isAway = server != home)
            .also { connected = current to it }
    }

    /** All at once, but the first in the list wins if it answers. */
    private suspend fun findServer(addresses: List<HttpUrl>, serverId: String): HttpUrl = coroutineScope {
        val answers = addresses.map { address ->
            async {
                try {
                    checkIdentity(client.serverInfo(address, isQuick = true), serverId)
                    null
                } catch (e: JellyfinException) {
                    e
                }
            }
        }
        var failure: JellyfinException? = null
        for ((address, answer) in addresses.zip(answers)) {
            val problem = answer.await()
            if (problem == null) {
                coroutineContext.cancelChildren()
                return@coroutineScope address
            }
            failure = failure ?: problem
        }
        throw failure ?: JellyfinException(JellyfinFailure.UNREACHABLE)
    }

    private fun checkIdentity(info: JellyfinServerInfo, serverId: String) {
        // Accounts from before the id was stored get it in refresh()
        if (serverId.isNotEmpty() && info.id != serverId) throw JellyfinException(JellyfinFailure.OTHER_SERVER)
    }

    /** Away from home, or using mobile data: there the quality matters. */
    fun isAway(): Boolean = connectivity.isActiveNetworkMetered || connected?.second?.isAway == true

    /** The address of [session] stopped answering: looks for it again the next time. */
    fun forgetAddress(session: JellyfinSession) {
        if (connected?.second === session) connected = null
    }

    /** The server no longer accepts [token]. */
    suspend fun endSession(token: String) = sessionMutex.withLock {
        // Unless there is a new session since
        val latest = account.first()
        if (latest != null && latest.accessToken == token) save(latest.copy(accessToken = ""))
    }

    /** Runs [block] as the user, and remembers it if the server says that the session is over. */
    suspend fun <T> withSession(block: suspend (JellyfinSession) -> T): T {
        val session = session()
        try {
            return block(session)
        } catch (e: JellyfinException) {
            when (e.failure) {
                JellyfinFailure.SIGNED_OUT -> endSession(session.token)
                JellyfinFailure.UNREACHABLE -> forgetAddress(session)
                else -> Unit
            }
            throw e
        }
    }

    /**
     * Changes the addresses of the server. False if one of them doesn't answer from here, which is
     * normal: the one at home doesn't answer away, and some routers can't reach the other from inside.
     */
    suspend fun setAddresses(home: String, away: String): Boolean = sessionMutex.withLock {
        val current = account.first() ?: return@withLock true
        val urls = listOfNotNull(parse(home), away.takeIf { it.isNotBlank() }?.let(::parse))
        var allAnswer = true
        for (url in urls) {
            // Correcting one must be possible where the other doesn't answer, or a stranger does
            if (url.toString() == current.serverUrl || url.toString() == current.awayUrl) continue
            try {
                checkIdentity(client.serverInfo(url, isQuick = true), current.serverId)
            } catch (e: JellyfinException) {
                if (e.failure != JellyfinFailure.UNREACHABLE) throw e
                allAnswer = false
            }
        }
        save(current.copy(serverUrl = urls[0].toString(), awayUrl = urls.getOrNull(1)?.toString().orEmpty()))
        allAnswer
    }

    /** Always forgets the session here. False if the server could not be told to end it too. */
    suspend fun logout(): Boolean = withContext(NonCancellable) {
        sessionMutex.withLock {
            val current = account.first() ?: return@withLock true
            val session = if (current.isSignedIn) runCatching { session() }.getOrNull() else null
            secretStore.set(Secret.JELLYFIN_ACCOUNT, "")
            generation.incrementAndGet()
            dao.clear()
            if (!current.isSignedIn) return@withLock true
            if (session == null) return@withLock false
            try {
                client.logout(session.server, session.device, session.token)
                true
            } catch (e: JellyfinException) {
                e.failure == JellyfinFailure.SIGNED_OUT
            }
        }
    }

    private suspend fun save(account: JellyfinAccount) {
        secretStore.set(Secret.JELLYFIN_ACCOUNT, json.encodeToString(account))
        generation.incrementAndGet()
    }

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
