package com.jehutyx.apps.xpidermetal.core.model

/**
 * The AI apps that run in the phone itself and answer like OpenAI does to whoever asks them at [address], which is where
 * they listen unless the user changes it.
 */
enum class LocalAiApp(val address: String) {
    POCKETPAL("127.0.0.1:8080"),

    /** `llama-server`, inside Termux. */
    LLAMA_CPP("127.0.0.1:8080"),

    /** Also inside Termux. */
    OLLAMA("127.0.0.1:11434"),

    /** Any other one with the same protocol, in the phone or in the home network. */
    OTHER("")
}
