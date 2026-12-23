package com.xpidermetal.app.data.translate

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.xpidermetal.app.core.util.TranslationText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class TranslationException(cause: Throwable) : Exception(cause)

/**
 * Between English and Spanish, without any account. The text never leaves the phone: only the Spanish
 * model, about 30 MB, is downloaded the first time.
 */
@Singleton
class TextTranslator @Inject constructor() {
    private val mutex = Mutex()

    /** The last texts, since the same song or band is often opened again. */
    private val cache = Collections.synchronizedMap(object : LinkedHashMap<Pair<String, List<String>>, List<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<String, List<String>>, List<String>>?) = size > 40
    })

    /** Its code, such as `en`, or null if it is not clear. */
    suspend fun languageOf(text: String): String? {
        val client = LanguageIdentification.getClient()
        return try {
            client.identifyLanguage(text.take(2_000)).await().takeIf { it != "und" }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            client.close()
        }
    }

    /**
     * One translation for each of [texts], in the same order. [from] and [to] are `en` or `es`.
     * [onDownload] is called if the model has to be downloaded before.
     */
    suspend fun translate(texts: List<String>, from: String, to: String, onDownload: () -> Unit = {}): List<String> {
        cache[to to texts]?.let { return it }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(checkNotNull(TranslateLanguage.fromLanguageTag(from)))
            .setTargetLanguage(checkNotNull(TranslateLanguage.fromLanguageTag(to)))
            .build()
        // One at a time: two downloads of the same model would get in each other's way
        return mutex.withLock {
            val translator = Translation.getClient(options)
            try {
                val spanish = TranslateRemoteModel.Builder(TranslateLanguage.SPANISH).build()
                if (!RemoteModelManager.getInstance().isModelDownloaded(spanish).await()) onDownload()
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                withContext(Dispatchers.Default) {
                    // The chorus is only translated once
                    val done = HashMap<String, String>()
                    texts.map { text ->
                        done.getOrPut(text) { TranslationText.mapSentences(text) { translator.translate(it).await() } }
                    }
                }.also { cache[to to texts] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw TranslationException(e)
            } finally {
                translator.close()
            }
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            val error = task.exception
            when {
                task.isCanceled -> continuation.cancel()
                error != null -> continuation.resumeWithException(error)
                else -> continuation.resume(task.result)
            }
        }
    }
}
