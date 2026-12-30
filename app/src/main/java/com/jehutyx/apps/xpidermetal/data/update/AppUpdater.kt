package com.jehutyx.apps.xpidermetal.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.prefs.settingsDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateState(
    /** The one that is newer than this app, if any is known. */
    val release: AppRelease? = null,
    val isChecking: Boolean = false,
    /** When GitHub answered for the last time, or 0. */
    val checkedAtMs: Long = 0L,
    /** From 0 to 1, or null if it is not being downloaded. */
    val progress: Float? = null,
    /** Already checked, only to be installed. */
    val file: File? = null,
    val failure: Failure? = null
) {
    enum class Failure { CHECK, DOWNLOAD, DAMAGED }
}

/** Looks for new versions of the app in its releases of GitHub, downloads them and hands them to the installer of Android. */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val notification: UpdateNotification
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloads by lazy { client.newBuilder().readTimeout(30, TimeUnit.SECONDS).build() }
    private val folder get() = File(context.cacheDir, "updates")

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Whether it looks by itself, once a day. */
    val isAutomatic: Flow<Boolean> = context.settingsDataStore.data.map { it[AUTOMATIC] ?: true }.distinctUntilChanged()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var triedAtMs = 0L

    /** What was known the last time. */
    private val restored = scope.launch {
        val prefs = context.settingsDataStore.data.first()
        val release = prefs[FOUND]?.let { runCatching { lenientJson.decodeFromString<AppRelease>(it) }.getOrNull() }
            ?.takeIf { it.isNewerThan(BuildConfig.VERSION_NAME) }
        // It is already installed
        if (release == null) folder.deleteRecursively()
        _state.update { it.copy(release = release, checkedAtMs = prefs[CHECKED] ?: 0L) }
    }

    suspend fun setAutomatic(isOn: Boolean) {
        context.settingsDataStore.edit { it[AUTOMATIC] = isOn }
    }

    /** Each time that the app is opened. */
    fun checkIfStale() {
        scope.launch {
            restored.join()
            val now = System.currentTimeMillis()
            // A clock that went back counts as stale too
            val isStale = now - _state.value.checkedAtMs !in 0L until DAY_MS && now - triedAtMs !in 0L until RETRY_MS
            if (isStale && isAutomatic.first()) check(isAsked = false)
        }
    }

    /** @param isAsked whether the user is waiting for it: then there is no need for a notification */
    fun check(isAsked: Boolean) {
        if (checkJob?.isActive == true || _state.value.progress != null) return
        checkJob = scope.launch {
            restored.join()
            triedAtMs = System.currentTimeMillis()
            _state.update { it.copy(isChecking = true, failure = null) }
            try {
                val found = newest()
                val release = found.takeIf { it.isNewerThan(BuildConfig.VERSION_NAME) }
                val now = System.currentTimeMillis()
                context.settingsDataStore.edit {
                    it[CHECKED] = now
                    if (release == null) it -= FOUND else it[FOUND] = lenientJson.encodeToString(release)
                }
                _state.update { it.copy(release = release, checkedAtMs = now, file = it.file.takeIf { _ -> it.release == release }) }
                if (release != null) tell(release, isAsked)
            } catch (_: IOException) {
                // Nobody asked for it: it will be tried again
                if (isAsked) _state.update { it.copy(failure = UpdateState.Failure.CHECK) }
            } finally {
                _state.update { it.copy(isChecking = false) }
            }
        }
    }

    /** Only once for each version. */
    private suspend fun tell(release: AppRelease, isAsked: Boolean) {
        if (context.settingsDataStore.data.first()[TOLD] == release.version) return
        if (isAsked || notification.tellNew(release)) context.settingsDataStore.edit { it[TOLD] = release.version }
    }

    @Throws(IOException::class)
    private fun newest(): AppRelease {
        val request = Request.Builder().url(LATEST).header("Accept", "application/vnd.github+json").build()
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
        return AppRelease.parse(body) ?: throw IOException("Not a release")
    }

    fun download() {
        val release = _state.value.release ?: return
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            _state.update { it.copy(progress = 0f, failure = null, file = null) }
            val target = File(folder, "XpiderMetal-${release.version}.apk")
            val part = File(folder, "${target.name}.part")
            try {
                if (!target.exists() || !isWhole(release, target)) {
                    // Those of other versions
                    folder.listFiles()?.filter { it != part }?.forEach(File::delete)
                    folder.mkdirs()
                    fetchAll(release, part)
                    if (!isWhole(release, part)) {
                        part.delete()
                        _state.update { it.copy(failure = UpdateState.Failure.DAMAGED) }
                        return@launch
                    }
                    if (!part.renameTo(target)) throw IOException("It can't be moved")
                }
                _state.update { it.copy(file = target) }
                notification.tellReady(release)
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                _state.update { it.copy(failure = UpdateState.Failure.DOWNLOAD) }
            } finally {
                // What there is of it stays, to go on from there
                _state.update { it.copy(progress = null) }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    /** It is large, and slow networks interrupt it: it goes on for as long as each try brings something. */
    @Throws(IOException::class)
    private suspend fun fetchAll(release: AppRelease, part: File) {
        var failures = 0
        while (true) {
            val before = part.length()
            try {
                return fetch(release, part)
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                failures = if (part.length() > before) 0 else failures + 1
                if (failures >= MAX_FAILURES) throw e
                delay(PAUSE_MS)
            }
        }
    }

    /** Adds to [part] what it lacks. */
    @Throws(IOException::class)
    private suspend fun fetch(release: AppRelease, part: File) {
        val had = part.length()
        if (release.sizeBytes in 1L..had) return
        val request = Request.Builder().url(release.apkUrl).apply { if (had > 0L) header("Range", "bytes=$had-") }.build()
        downloads.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty")
            // Otherwise it sends everything again
            val goesOn = response.code == HTTP_PARTIAL
            var done = if (goesOn) had else 0L
            val total = release.sizeBytes.takeIf { it > 0L } ?: (done + body.contentLength())
            FileOutputStream(part, goesOn).use { output ->
                val input = body.byteStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    done += count
                    // In steps of 1 %
                    val progress = if (total > 0L) (done * 100 / total).toInt().coerceIn(0, 100) / 100f else 0f
                    _state.update { if (it.progress == progress) it else it.copy(progress = progress) }
                }
            }
        }
    }

    private fun isWhole(release: AppRelease, file: File): Boolean =
        (release.sizeBytes <= 0L || file.length() == release.sizeBytes) && (release.sha256 == null || sha256Of(file) == release.sha256)

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Opens the installer of Android, which asks the user and only accepts the same signature. Null until it is downloaded. */
    fun installer(): Intent? {
        val file = _state.value.file?.takeIf(File::exists) ?: return null
        notification.forget()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        private const val LATEST = "https://api.github.com/repos/jehutyxmetal/XpiderMetal/releases/latest"
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private const val RETRY_MS = 30 * 60 * 1000L
        private const val MAX_FAILURES = 4
        private const val PAUSE_MS = 2_000L
        private const val HTTP_PARTIAL = 206
        private val AUTOMATIC = booleanPreferencesKey("update_automatic")
        private val CHECKED = longPreferencesKey("update_checked_ms")
        private val FOUND = stringPreferencesKey("update_found")
        private val TOLD = stringPreferencesKey("update_told")

        /** What only makes sense in this phone. */
        val ONLY_HERE = setOf(CHECKED.name, FOUND.name, TOLD.name)
    }
}
