package com.jehutyx.apps.xpidermetal.ui.info

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.data.translate.TextTranslator
import com.jehutyx.apps.xpidermetal.data.translate.TranslationException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface TextTranslation {
    data class Working(val isDownloading: Boolean = false) : TextTranslation
    data class Ready(val text: String) : TextTranslation
    data object Failed : TextTranslation
}

/** Those that the user asked for in a screen: to Spanish, or to English if the text is in Spanish. */
class TextTranslations(private val translator: TextTranslator, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<Map<String, TextTranslation>>(emptyMap())

    /** By the original text. */
    val state: StateFlow<Map<String, TextTranslation>> = _state.asStateFlow()

    /** Shows the original again if it was already translated. [language] is null if it is not known. */
    fun toggle(text: String, language: String?) {
        when (_state.value[text]) {
            is TextTranslation.Working -> return
            is TextTranslation.Ready -> return _state.update { it - text }
            else -> Unit
        }
        fun show(translation: TextTranslation) = _state.update { it + (text to translation) }
        show(TextTranslation.Working())
        scope.launch {
            val from = language ?: translator.languageOf(text) ?: "en"
            if (!translator.canTranslate(from)) return@launch show(TextTranslation.Failed)
            try {
                val translated = translator.translate(listOf(text), from, to = if (from == "es") "en" else "es") {
                    show(TextTranslation.Working(isDownloading = true))
                }
                show(TextTranslation.Ready(translated.single()))
            } catch (_: TranslationException) {
                show(TextTranslation.Failed)
            }
        }
    }
}

@HiltViewModel
class TranslationViewModel @Inject constructor(private val translator: TextTranslator) : ViewModel() {
    val translations = TextTranslations(translator, viewModelScope)

    suspend fun languageOf(text: String): String? = translator.languageOf(text)
}

/** A text of any language, with a button to translate it. */
@Composable
internal fun ForeignText(text: String, collapsedLines: Int) {
    val viewModel: TranslationViewModel = hiltViewModel()
    val translations by viewModel.translations.state.collectAsStateWithLifecycle()
    val language by produceState<String?>(null, text) { value = viewModel.languageOf(text) }
    TranslatableText(text, language, translations[text], collapsedLines) { viewModel.translations.toggle(text, language) }
}
