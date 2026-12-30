package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import android.content.Context
import com.jehutyx.apps.xpidermetal.core.model.LocalAiModelSpec
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class LocalModelStatus(
    val spec: LocalAiModelSpec,
    val isInstalled: Boolean,
    val installedSizeBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val error: String? = null
)

/**
 * Manages on-demand downloading, storage, and removal of quantized ONNX models in internal app
 * storage (`filesDir/ai_models/`) so the Play Store APK stays lightweight.
 */
@Singleton
class LocalModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    private val modelsDir: File
        get() = File(context.filesDir, "ai_models").apply { mkdirs() }

    private val _statuses = MutableStateFlow<List<LocalModelStatus>>(buildCurrentStatuses())
    val statuses: StateFlow<List<LocalModelStatus>> = _statuses.asStateFlow()

    init {
        // Whisper encoders that older versions offered but never used (42 and 82 MB)
        listOf("whisper_tiny_encoder.int8.onnx", "whisper_base_encoder.int8.onnx")
            .forEach { File(modelsDir, it).delete() }
    }

    fun refresh() {
        _statuses.value = buildCurrentStatuses()
    }

    /** All its files, in the order of the catalog, or null if any is missing. */
    fun getInstalledModelFiles(modelId: String): List<File>? =
        LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId }?.let { installedFiles(it) }

    fun getInstalledModelFile(modelId: String): File? = getInstalledModelFiles(modelId)?.firstOrNull()

    private fun installedFiles(spec: LocalAiModelSpec): List<File>? =
        spec.files.map { File(modelsDir, it.name) to it.sizeBytes }
            .takeIf { files -> files.all { (file, size) -> if (size != null) file.length() == size else file.length() > 10_000L } }
            ?.map { it.first }

    /** In the background: it is a big file. */
    fun startDownload(modelId: String) {
        val spec = LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId } ?: return
        queue.start(TaskKind.AI_MODEL, title = spec.displayName, key = modelId) {
            downloadModel(modelId) { show("${(it * 100).toInt()} %", it) }.getOrElse { error ->
                throw TaskFailure(error.localizedMessage ?: strings.get(R.string.model_download_error))
            }
            strings.get(R.string.task_model_ready)
        }
    }

    private suspend fun downloadModel(modelId: String, onProgress: (Float) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        val spec = LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId }
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown model: $modelId"))

        updateStatus(modelId) { it.copy(isDownloading = true, downloadProgress = 0f, error = null) }

        val partFiles = spec.files.map { File(modelsDir, "${it.name}.part") }
        val knownBytes = spec.files.mapNotNull { it.sizeBytes }.takeIf { it.size == spec.files.size }?.sum()

        try {
            var downloaded = 0L
            var shown = -1
            spec.files.zip(partFiles).forEach { (wanted, partFile) ->
                val req = Request.Builder()
                    .url(wanted.url)
                    .header("User-Agent", "XpiderMetal/0.4.0")
                    .build()
                val digest = MessageDigest.getInstance("SHA-256")

                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error(strings.get(R.string.model_download_http_error, resp.code, spec.displayName))
                    }
                    val body = resp.body ?: error(strings.get(R.string.model_download_error))
                    val totalBytes = knownBytes ?: body.contentLength()

                    body.byteStream().use { input ->
                        partFile.outputStream().use { output ->
                            val buf = ByteArray(16_384)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                ensureActive()
                                output.write(buf, 0, read)
                                digest.update(buf, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    // Whole percents: the screen draws each change
                                    if ((pct * 100).toInt() != shown) {
                                        shown = (pct * 100).toInt()
                                        updateStatus(modelId) { it.copy(downloadProgress = pct) }
                                        onProgress(pct)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }
                val found = digest.digest().joinToString("") { "%02x".format(it) }
                if (wanted.sha256 != null && wanted.sha256 != found) error(strings.get(R.string.model_download_error))
            }

            // Only when all of them are here, so that half a model is never installed
            val finalFiles = spec.files.map { File(modelsDir, it.name) }
            partFiles.zip(finalFiles).forEach { (partFile, finalFile) ->
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
            }

            updateStatus(modelId) {
                it.copy(
                    isInstalled = true,
                    installedSizeBytes = finalFiles.sumOf { file -> file.length() },
                    isDownloading = false,
                    downloadProgress = 1f,
                    error = null
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            partFiles.forEach { it.delete() }
            updateStatus(modelId) { it.copy(isDownloading = false, downloadProgress = 0f) }
            throw e
        } catch (e: Exception) {
            partFiles.forEach { it.delete() }
            val msg = e.localizedMessage ?: strings.get(R.string.model_download_error)
            updateStatus(modelId) {
                it.copy(isDownloading = false, downloadProgress = 0f, error = msg)
            }
            Result.failure(e)
        }
    }

    fun deleteModel(modelId: String) {
        val spec = LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId } ?: return
        spec.files.forEach {
            File(modelsDir, it.name).delete()
            File(modelsDir, "${it.name}.part").delete()
        }
        refresh()
    }

    private fun buildCurrentStatuses(): List<LocalModelStatus> =
        LocalAiModelSpec.Catalog.map { spec ->
            val files = installedFiles(spec)
            LocalModelStatus(
                spec = spec,
                isInstalled = files != null,
                installedSizeBytes = files.orEmpty().sumOf { it.length() }
            )
        }

    private fun updateStatus(modelId: String, transform: (LocalModelStatus) -> LocalModelStatus) {
        _statuses.update { list ->
            list.map { if (it.spec.id == modelId) transform(it) else it }
        }
    }
}
