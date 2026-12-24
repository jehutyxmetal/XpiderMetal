package com.xpidermetal.app.core.model

/** How the songs of a mix go into each other. */
data class MixSettings(
    val fadeSeconds: Int = 8,
    /** Whether the beats of both songs are put together when they are about as fast. */
    val matchesTempo: Boolean = true
) {
    companion object {
        val FADES = 3..12
    }
}

enum class MoodSource {
    /** With the genres and what the songs sound like, without sending anything anywhere. */
    PHONE,
    GEMINI,

    /** In the server of the user. */
    OLLAMA;

    val usesAi: Boolean get() = this != PHONE
}
