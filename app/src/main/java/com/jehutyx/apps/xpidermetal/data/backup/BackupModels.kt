package com.jehutyx.apps.xpidermetal.data.backup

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
    /** The backups from before it existed don't have it. */
    val lists: BackupLists? = null,
    /** Those of the folders that are out of the library, to find them if they were moved. They go with the settings. */
    val removedSongs: List<BackupSong> = emptyList(),
    /** The best of the games. They go with the settings. */
    val games: BackupGames? = null,
    /** The one of the user, which goes with the settings. */
    val photo: String? = null,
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
    val sleep: List<BackupSleep> = emptyList(),
    /** The Very Important Songs. The backups from before they existed don't have them. */
    val vis: List<BackupVis> = emptyList(),
    val visComments: List<BackupVisComment> = emptyList(),
    val skips: List<BackupSkip> = emptyList(),
    val youTube: List<BackupYouTube> = emptyList(),
    val broadcasts: BackupBroadcasts = BackupBroadcasts()
)

/** What the user marked as favorite, and the playlists. The songs are told by their place in [songs], as in the history. */
@Serializable
data class BackupLists(
    val songs: List<BackupSong> = emptyList(),
    val favorites: List<Int> = emptyList(),
    val albums: List<BackupAlbum> = emptyList(),
    val artists: List<BackupArtist> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val stations: List<BackupStation> = emptyList(),
    val podcasts: List<BackupPodcast> = emptyList()
)

@Serializable
data class BackupAlbum(val id: Long, val name: String, val artist: String, val addedAtMs: Long)

@Serializable
data class BackupArtist(val name: String, val addedAtMs: Long)

/** @property songs in the order in which they play */
@Serializable
data class BackupPlaylist(val name: String, val createdAtMs: Long, val songs: List<Int> = emptyList()) {
    /** One of those of this phone. */
    data class Here(val id: Long, val name: String, val createdAtMs: Long)

    companion object {
        /**
         * Which one of [here] each of the [saved] is, or null for a new one. It is the same if it was made at the same
         * moment, also with another name, or else if it has the same name. None is taken twice.
         */
        fun match(saved: List<BackupPlaylist>, here: List<Here>): List<Long?> {
            val free = here.toMutableList()
            fun take(isIt: (Here) -> Boolean): Long? = free.find(isIt)?.also(free::remove)?.id
            val sameMoment = saved.map { playlist -> take { it.createdAtMs == playlist.createdAtMs } }
            return saved.mapIndexed { index, playlist ->
                sameMoment[index] ?: take { it.name.trim().equals(playlist.name.trim(), ignoreCase = true) }
            }
        }
    }
}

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
data class BackupVis(val song: Int, val addedAtMs: Long)

@Serializable
data class BackupVisComment(val song: Int, val text: String, val atMs: Long)

@Serializable
data class BackupSkip(val song: Int, val count: Int, val streak: Int, val lastMs: Long, val isKept: Boolean = false)

@Serializable
data class BackupYouTube(
    val id: String,
    val isVideo: Boolean,
    val atMs: Long,
    val title: String,
    val channel: String,
    val quality: Int,
    val sizeBytes: Long
)

/** The songs are told by their place in [songs], as in the history. */
@Serializable
data class BackupGames(
    val songs: List<BackupSong> = emptyList(),
    val scores: List<BackupScore> = emptyList(),
    val puzzles: List<BackupPuzzle> = emptyList(),
    /** How many puzzles the app solved. */
    val autoSolves: Int = 0
)

@Serializable
data class BackupScore(val song: Int, val level: String, val score: Long, val accuracy: Float, val combo: Int, val atMs: Long)

@Serializable
data class BackupPuzzle(
    val albumId: Long,
    val album: String,
    val artist: String,
    val size: Int,
    val timeMs: Long,
    val moves: Int,
    val atMs: Long
)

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

/** Finds the songs of a backup among those of this phone, also when they are in another folder or their tags changed. */
class SongFinder(library: List<BackupSong>) {
    private val byPath = library.associateBy { "${it.folder}/${it.file}".lowercase() }
    private val byName = library.groupBy { nameKey(it) }
    private val byFile = library.groupBy { it.file.lowercase() }

    /** Null if it is not here. */
    fun find(song: BackupSong): Long? {
        // Those of Jellyfin always have the same id, also when the server is not connected yet
        if (song.id < 0L) return song.id
        val samePath = byPath["${song.folder}/${song.file}".lowercase()]
        if (samePath != null && (nameKey(samePath) == nameKey(song) || isSameLength(samePath, song))) return samePath.id
        val moved = byName[nameKey(song)].orEmpty().filter { isSameLength(it, song) }.ifEmpty {
            // Many albums have a "01.mp3", so the name of the file is not enough
            byFile[song.file.lowercase()].orEmpty().filter { isSameLength(it, song) && hasSameOrigin(it, song) }
        }
        val best = moved.maxWithOrNull(
            compareBy<BackupSong> { it.album.equals(song.album, ignoreCase = true) }
                .thenBy { sharedFolders(it.folder, song.folder) }
                .thenBy { it.file.equals(song.file, ignoreCase = true) }
        )
        return (best ?: samePath)?.id
    }

    private fun isSameLength(one: BackupSong, other: BackupSong) = kotlin.math.abs(one.durationMs - other.durationMs) <= SAME_LENGTH_MS

    private fun hasSameOrigin(one: BackupSong, other: BackupSong) =
        one.artist.equals(other.artist, ignoreCase = true) || one.album.equals(other.album, ignoreCase = true) ||
            one.title.equals(other.title, ignoreCase = true) || sharedFolders(one.folder, other.folder) > 0

    /** How many of the last ones are the same: moving an album usually keeps its own folder. */
    private fun sharedFolders(one: String, other: String): Int =
        one.lowercase().trim('/').split('/').asReversed().zip(other.lowercase().trim('/').split('/').asReversed())
            .takeWhile { (a, b) -> a == b && a.isNotEmpty() }.size

    private fun nameKey(song: BackupSong) = song.artist.trim().lowercase() to song.title.trim().lowercase()

    private companion object {
        const val SAME_LENGTH_MS = 2_000L
    }
}

/** The folders that the user took out of the library, which may have another place now. */
object RemovedFolders {
    /** The songs by which each folder is known later. Without those that are also in the library: their copy must not be hidden. */
    fun songsToSave(removed: Set<String>, library: List<BackupSong>): List<BackupSong> {
        val (hidden, shown) = library.partition { it.folder in removed }
        val finder = SongFinder(shown)
        return hidden.filter { finder.find(it) == null }
    }

    /** A folder takes the place of the old one only if it has nothing else inside: other songs must not be hidden with it. */
    fun adapt(removed: Set<String>, saved: List<BackupSong>, library: List<BackupSong>): Set<String> {
        val byFolder = library.groupBy { it.folder }
        val finder = SongFinder(library)
        return removed.flatMapTo(LinkedHashSet()) { folder ->
            if (folder in byFolder) return@flatMapTo listOf(folder)
            val found = saved.filter { it.folder == folder }.mapNotNullTo(HashSet(), finder::find)
            byFolder.filterValues { songs -> songs.all { it.id in found } }.keys.ifEmpty { listOf(folder) }
        }
    }
}
