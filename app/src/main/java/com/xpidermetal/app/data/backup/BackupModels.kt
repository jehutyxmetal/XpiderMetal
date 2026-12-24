package com.xpidermetal.app.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What is read before the password: only what tells which backup it is. The rest is a [BackupContent], encrypted. */
@Serializable
data class BackupFile(val app: String, val version: Int, val createdAtMs: Long, val content: EncryptedText) {
    fun encode(): String = json.encodeToString(this)

    /** Null if the [password] is another one, or the file was changed. */
    fun open(password: String): BackupContent? {
        val text = BackupCipher.decrypt(content, password) ?: return null
        return runCatching { json.decodeFromString<BackupContent>(text) }.getOrNull()
    }

    companion object {
        const val APP = "xpidermetal"
        const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }

        fun seal(content: BackupContent, password: String, createdAtMs: Long): BackupFile {
            require(password.length >= BackupCipher.MIN_PASSWORD)
            return BackupFile(APP, VERSION, createdAtMs, BackupCipher.encrypt(json.encodeToString(content), password))
        }

        /** Null if [text] is not a backup of this app, or is of a version that is still unknown here. */
        fun decode(text: String): BackupFile? =
            runCatching { json.decodeFromString<BackupFile>(text) }.getOrNull()?.takeIf { it.app == APP && it.version in 1..VERSION }
    }
}

/** Each part is null if it was left out. */
@Serializable
data class BackupContent(
    val settings: Map<String, BackupValue>? = null,
    val history: BackupHistory? = null,
    /** The keys of the AIs by the name of their Secret. */
    val keys: Map<String, String>? = null
) {
    /** A data class would write the keys wherever it is printed. */
    override fun toString() = "BackupContent"
}

/** A setting with its type, which the storage needs to know. */
@Serializable
data class BackupValue(val type: Type, val text: String = "", val texts: Set<String> = emptySet()) {
    @Serializable
    enum class Type { BOOLEAN, INT, LONG, FLOAT, DOUBLE, TEXT, TEXTS }

    /** Null if the text is not of its type. */
    fun value(): Any? = when (type) {
        Type.BOOLEAN -> text.toBooleanStrictOrNull()
        Type.INT -> text.toIntOrNull()
        Type.LONG -> text.toLongOrNull()
        Type.FLOAT -> text.toFloatOrNull()
        Type.DOUBLE -> text.toDoubleOrNull()
        Type.TEXT -> text
        Type.TEXTS -> texts
    }

    companion object {
        /** Null for something that the settings of the app don't use. */
        fun of(value: Any): BackupValue? = when (value) {
            is Boolean -> BackupValue(Type.BOOLEAN, value.toString())
            is Int -> BackupValue(Type.INT, value.toString())
            is Long -> BackupValue(Type.LONG, value.toString())
            is Float -> BackupValue(Type.FLOAT, value.toString())
            is Double -> BackupValue(Type.DOUBLE, value.toString())
            is String -> BackupValue(Type.TEXT, value)
            is Set<*> -> BackupValue(Type.TEXTS, texts = value.filterIsInstance<String>().toSet())
            else -> null
        }
    }
}

/** The songs are told by their place in [songs], because their ids are other ones in another phone. */
@Serializable
data class BackupHistory(
    val songs: List<BackupSong> = emptyList(),
    val plays: List<BackupPlay> = emptyList(),
    val stats: List<BackupStat> = emptyList(),
    val months: List<BackupMonth> = emptyList(),
    val sleep: List<BackupSleep> = emptyList()
)

@Serializable
data class BackupSong(
    val id: Long,
    val folder: String = "",
    val file: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L
)

@Serializable
data class BackupPlay(val song: Int, val atMs: Long)

@Serializable
data class BackupStat(val song: Int, val count: Int, val lastMs: Long)

@Serializable
data class BackupMonth(val month: String, val song: Int, val count: Int)

@Serializable
data class BackupSleep(
    val startedAtMs: Long,
    val endedAtMs: Long,
    val listenedMs: Long,
    val plannedMs: Long,
    val plannedTracks: Int,
    val finishesSong: Boolean,
    val isComplete: Boolean,
    val songs: List<Int> = emptyList()
)

/** Finds the songs of a backup among those of this phone. */
class SongFinder(library: List<BackupSong>) {
    private val byFile = library.associateBy { fileKey(it) }
    private val byName = library.groupBy { nameKey(it) }

    /** Null if it is not here. */
    fun find(song: BackupSong): Long? {
        // Those of Jellyfin always have the same id, also when the server is not connected yet
        if (song.id < 0L) return song.id
        byFile[fileKey(song)]?.let { return it.id }
        val sameName = byName[nameKey(song)].orEmpty().filter { kotlin.math.abs(it.durationMs - song.durationMs) <= SAME_LENGTH_MS }
        return (sameName.find { it.album.equals(song.album, ignoreCase = true) } ?: sameName.firstOrNull())?.id
    }

    private fun fileKey(song: BackupSong) = "${song.folder}/${song.file}".lowercase()

    private fun nameKey(song: BackupSong) = song.artist.lowercase() to song.title.lowercase()

    private companion object {
        const val SAME_LENGTH_MS = 2_000L
    }
}
