package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track

enum class NewFileKind {
    SONG, LYRICS, IMAGE, CUE, ARCHIVE,

    /** The second one and those that follow, of an archive that was cut in parts. */
    ARCHIVE_PART, OTHER;

    companion object {
        private val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

        fun of(name: String): NewFileKind {
            ArchiveName.of(name)?.let { return if (it.isFirst) ARCHIVE else ARCHIVE_PART }
            val format = AudioFormatDetector.detect(name, null)
            return when (name.substringAfterLast('.', "").lowercase()) {
                "lrc" -> LYRICS
                "cue" -> CUE
                in IMAGES -> IMAGE
                else -> if (AudioFormatDetector.isSupported(format)) SONG else OTHER
            }
        }
    }
}

/** One in the folder of the new music. [folder] is inside of it, and blank for the ones that are right there. */
data class NewFile(val id: String, val parentId: String, val folder: String, val name: String) {
    val kind: NewFileKind = NewFileKind.of(name)
    val path: String get() = NewMusic.join(folder, name)
    val baseName: String get() = name.substringBeforeLast('.')

    /** Whether it has the lyrics of [song], and so goes wherever it goes. */
    fun isLyricsOf(song: NewFile): Boolean =
        kind == NewFileKind.LYRICS && song.kind == NewFileKind.SONG && parentId == song.parentId && baseName.equals(song.baseName, ignoreCase = true)
}

data class NewFolder(val id: String, val parentId: String, val path: String) {
    val name: String get() = path.substringAfterLast('/')
    val parent: String get() = path.substringBeforeLast('/', "")
}

enum class MoveLayout { ARTIST_ALBUM, AS_IT_IS }

/** What to do with a song when there is another one with its name. */
enum class TakenChoice { SKIP, REPLACE, KEEP_BOTH }

data class SongMove(val file: NewFile, val folder: String)

/** @property missingTags they say nothing of where they go
 *  @property clashing another one of them goes to the same place with the same name */
data class MovePlan(val moves: List<SongMove>, val missingTags: List<NewFile> = emptyList(), val clashing: List<NewFile> = emptyList())

/** Decides about the files of the new music without touching any. */
object NewMusic {
    fun join(folder: String, name: String) = if (folder.isEmpty()) name else "$folder/$name"

    fun isIn(folder: String, root: String) = root.isEmpty() || folder == root || folder.startsWith("$root/")

    fun segments(path: String): List<String> = path.split('/').filter { it.isNotBlank() }

    /** For a folder: a dot in its name is not that of an extension. */
    fun freeFolder(name: String, taken: Set<String>): String =
        if (name.lowercase() !in taken) name else generateSequence(2) { it + 1 }.map { "$name ($it)" }.first { it.lowercase() !in taken }

    /** A name that is not in [taken], which are in lower case. */
    fun freeName(name: String, taken: Set<String>): String {
        if (name.lowercase() !in taken) return name
        val base = name.substringBeforeLast('.')
        val extension = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(2) { it + 1 }.map { "$base ($it)$extension" }.first { it.lowercase() !in taken }
    }

    fun plan(
        songs: List<NewFile>, layout: MoveLayout, tracks: Map<String, Track>, albumArtists: Map<String, String>, unknown: Set<String>, various: String
    ): MovePlan {
        if (layout == MoveLayout.AS_IT_IS) return MovePlan(songs.map { SongMove(it, it.folder) })
        val numbers = songs.withIndex().associate { (index, song) -> index + 1L to song }
        val moves = FileMovePlanner.restructure(
            // What they are now must not be taken for a place where they go
            tracks = numbers.mapNotNull { (id, song) -> tracks[song.id]?.copy(id = id, folderPath = "\u0000/${song.folder}", fileName = song.name) },
            root = "",
            albumArtists = numbers.mapNotNull { (id, song) -> albumArtists[song.id]?.let { id to it } }.toMap(),
            unknown = unknown + "",
            variousArtists = various,
            library = emptyList()
        ).associateBy { numbers.getValue(it.track.id).id }
        return MovePlan(
            moves = songs.mapNotNull { song -> moves[song.id]?.takeIf { it.problem == null }?.let { SongMove(song, it.folderPath) } },
            missingTags = songs.filter { song -> moves[song.id].let { it == null || it.problem == MoveProblem.MISSING_TAGS } },
            clashing = songs.filter { moves[it.id]?.problem == MoveProblem.NAME_TAKEN }
        )
    }

    /**
     * The covers and the rest of an album, once all of its songs are gone, and where they go.
     * @param all the files as they were, and [moved] where each song went, by its id
     */
    fun companions(all: List<NewFile>, moved: Map<String, String>, layout: MoveLayout): List<SongMove> {
        val songs = all.filter { it.kind == NewFileKind.SONG }
        val folders = songs.groupBy { it.folder }
        return all.filter { it.kind == NewFileKind.IMAGE || it.kind == NewFileKind.CUE || it.kind == NewFileKind.LYRICS && songs.none(it::isLyricsOf) }
            .mapNotNull { file ->
                // Its own folder, or one above for a folder of scans
                val album = generateSequence(file.folder) { if (it.isEmpty()) null else it.substringBeforeLast('/', "") }.firstOrNull { it in folders }
                    ?.takeIf { it.isNotEmpty() || file.folder.isEmpty() }
                val owners = if (album != null) folders.getValue(album) else {
                    // That of an album with a folder for each disc
                    if (file.folder.isEmpty()) return@mapNotNull null
                    songs.filter { isIn(it.folder, file.folder) }
                }
                if (owners.isEmpty() || owners.any { it.id !in moved }) return@mapNotNull null
                if (layout == MoveLayout.AS_IT_IS) return@mapNotNull SongMove(file, file.folder)
                val target = owners.map { moved.getValue(it.id) }.distinct().singleOrNull() ?: return@mapNotNull null
                val inside = if (album == null) "" else file.folder.removePrefix(album).trim('/')
                SongMove(file, if (inside.isEmpty()) target else join(target, inside))
            }
    }

    /**
     * What to throw away for the files with these [ids]: whole folders if everything that they have is there,
     * and the lyrics of each song with it.
     */
    fun whole(files: List<NewFile>, folders: List<NewFolder>, ids: Set<String>): Pair<List<NewFolder>, List<NewFile>> {
        val songs = files.filter { it.kind == NewFileKind.SONG && it.id in ids }.mapTo(HashSet()) { it.parentId to it.baseName.lowercase() }
        val gone = files.filterTo(HashSet()) { it.id in ids || it.kind == NewFileKind.LYRICS && (it.parentId to it.baseName.lowercase()) in songs }
        val complete = folders.filter { folder ->
            val inside = files.filter { isIn(it.folder, folder.path) }
            inside.isNotEmpty() && inside.all(gone::contains)
        }
        val top = complete.filter { folder -> complete.none { it !== folder && isIn(folder.path, it.path) } }
        val loose = files.filter { file -> file.id in ids && top.none { isIn(file.folder, it.path) } }
        return top to loose
    }
}
