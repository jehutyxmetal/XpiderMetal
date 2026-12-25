package com.jehutyx.apps.xpidermetal.core.model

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
    OPENAI,

    /** In the server of the user. */
    OLLAMA,

    /** In an AI app of the phone. */
    LOCAL_APP;

    val usesAi: Boolean get() = this != PHONE
}

/** The same AI for the mood. Null for those that only know how to listen to a song. */
val AiSyncEngine.moodSource: MoodSource?
    get() = when (this) {
        AiSyncEngine.GEMINI_AUDIO -> MoodSource.GEMINI
        AiSyncEngine.OPENAI_WHISPER -> MoodSource.OPENAI
        AiSyncEngine.OLLAMA -> MoodSource.OLLAMA
        AiSyncEngine.LOCAL_APP -> MoodSource.LOCAL_APP
        AiSyncEngine.WHISPERX_SERVER, AiSyncEngine.LOCAL_ON_DEVICE -> null
    }
