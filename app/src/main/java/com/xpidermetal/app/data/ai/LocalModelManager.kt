package com.xpidermetal.app.data.ai

import android.content.Context
import com.xpidermetal.app.core.model.LocalAiModelSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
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
    private val okHttpClient: OkHttpClient
) {
    private val modelsDir: File
        get() = File(context.filesDir, "ai_models").apply { mkdirs() }

    private val _statuses = MutableStateFlow<List<LocalModelStatus>>(buildCurrentStatuses())
    val statuses: StateFlow<List<LocalModelStatus>> = _statuses.asStateFlow()

    fun refresh() {
        _statuses.value = buildCurrentStatuses()
    }

    fun getInstalledModelFile(modelId: String): File? {
        val spec = LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId } ?: return null
        val file = File(modelsDir, spec.fileName)
        return file.takeIf { it.exists() && it.length() > 10_000L }
    }

    suspend fun downloadModel(modelId: String): Result<File> = withContext(Dispatchers.IO) {
        val spec = LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId }
            ?: return@withContext Result.failure(IllegalArgumentException("Modelo desconocido: $modelId"))

        updateStatus(modelId) { it.copy(isDownloading = true, downloadProgress = 0f, error = null) }

        val finalFile = File(modelsDir, spec.fileName)
        val partFile = File(modelsDir, "${spec.fileName}.part")

        try {
            val req = Request.Builder()
                .url(spec.downloadUrl)
                .header("User-Agent", "XpiderMetal/0.4.0")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code} al descargar ${spec.displayName}")
                }
                val body = resp.body ?: error("Respuesta vacía")
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    partFile.outputStream().use { output ->
                        val buf = ByteArray(16_384)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                updateStatus(modelId) { it.copy(downloadProgress = pct) }
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            updateStatus(modelId) {
                it.copy(
                    isInstalled = true,
                    installedSizeBytes = finalFile.length(),
                    isDownloading = false,
                    downloadProgress = 1f,
                    error = null
                )
            }
            Result.success(finalFile)
        } catch (e: Exception) {
            partFile.delete()
            val msg = e.localizedMessage ?: "Error al descargar el modelo"
            updateStatus(modelId) {
                it.copy(isDownloading = false, downloadProgress = 0f, error = msg)
            }
            Result.failure(e)
        }
    }

    fun deleteModel(modelId: String) {
        val spec = LocalAiModelSpec.Catalog.firstOrNull { it.id == modelId } ?: return
        File(modelsDir, spec.fileName).delete()
        File(modelsDir, "${spec.fileName}.part").delete()
        refresh()
    }

    private fun buildCurrentStatuses(): List<LocalModelStatus> =
        LocalAiModelSpec.Catalog.map { spec ->
            val file = File(modelsDir, spec.fileName)
            val exists = file.exists() && file.length() > 10_000L
            LocalModelStatus(
                spec = spec,
                isInstalled = exists,
                installedSizeBytes = if (exists) file.length() else 0L
            )
        }

    private fun updateStatus(modelId: String, transform: (LocalModelStatus) -> LocalModelStatus) {
        _statuses.update { list ->
            list.map { if (it.spec.id == modelId) transform(it) else it }
        }
    }
}
