package com.jehutyx.apps.xpidermetal.data.newmusic

import com.jehutyx.apps.xpidermetal.core.util.ArchiveName
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewFileKind
import com.jehutyx.apps.xpidermetal.core.util.NewFolder
import com.jehutyx.apps.xpidermetal.core.util.NewMusic
import com.jehutyx.apps.xpidermetal.core.util.TakenChoice
import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import com.jehutyx.apps.xpidermetal.data.scanner.FileTree
import com.jehutyx.apps.xpidermetal.data.scanner.SafTree
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

class NameTakenException : IOException()

/** Everything in the folder, except what is hidden. */
data class NewMusicContent(val files: List<NewFile> = emptyList(), val folders: List<NewFolder> = emptyList()) {
    val songs: List<NewFile> = files.filter { it.kind == NewFileKind.SONG }
}

/** Something that was thrown away at once. [folder] is where it was. */
data class TrashItem(val stamp: String, val name: String, val folder: String, val isFolder: Boolean, val songs: Int)

/** For telling Android, and so that favorites and playlists follow the songs. */
data class ChangedPath(val old: File?, val new: File?)

/**
 * The files of the new music and what can be done to them. No file is ever written over, and none is deleted other than
 * from the trash, after a copy of it was read back and is the same, or with a folder that the user wants to delete.
 */
class NewMusicFiles(
    private val tree: SafTree,
    private val rootId: String,
    private val checkFree: (tree: SafTree, id: String) -> Unit = { _, _ -> },
    private val now: () -> Long = System::currentTimeMillis
) {
    val changes = mutableListOf<ChangedPath>()

    fun read(): NewMusicContent {
        val files = mutableListOf<NewFile>()
        val folders = mutableListOf<NewFolder>()
        fun walk(id: String, path: String) {
            for (entry in tree.list(id).filterNot { it.name.startsWith('.') }) {
                if (entry.isDirectory) {
                    val folder = NewFolder(entry.id, id, NewMusic.join(path, entry.name))
                    folders += folder
                    walk(folder.id, folder.path)
                } else {
                    files += NewFile(entry.id, id, path, entry.name)
                }
            }
        }
        walk(rootId, "")
        return NewMusicContent(files.sortedWith(compareBy(NATURAL) { it.path }), folders.sortedWith(compareBy(NATURAL) { it.path }))
    }

    /** With its lyrics. [name] has the extension. */
    fun rename(file: NewFile, name: String) {
        if (file.name == name) return
        checkFree(tree, file.id)
        val siblings = tree.list(file.parentId)
        if (siblings.any { it.id != file.id && it.name.equals(name, ignoreCase = true) }) throw NameTakenException()
        val old = tree.fileOf(file.id)
        val lyrics = siblings.find { NewFile(it.id, file.parentId, file.folder, it.name).isLyricsOf(file) }
        changes += ChangedPath(old, tree.fileOf(renameEntry(file.id, file.name, name)))
        if (lyrics != null) {
            val lyricsName = name.substringBeforeLast('.') + ".lrc"
            if (siblings.none { it.id != lyrics.id && it.name.equals(lyricsName, ignoreCase = true) }) renameEntry(lyrics.id, lyrics.name, lyricsName)
        }
    }

    fun rename(folder: NewFolder, name: String) {
        if (folder.name == name) return
        if (tree.list(folder.parentId).any { it.id != folder.id && it.name.equals(name, ignoreCase = true) }) throw NameTakenException()
        val old = songsIn(folder.id)
        old.forEach { checkFree(tree, it) }
        val oldFolder = tree.fileOf(folder.id)
        val newFolder = tree.fileOf(renameEntry(folder.id, folder.name, name))
        changesInside(old, oldFolder, newFolder)
    }

    /**
     * To [path], from the root, creating the folders above that are not there. It can be inside of a folder with the name that
     * it has now. Never into one that already exists.
     */
    fun relocate(folder: NewFolder, path: String) {
        val segments = NewMusic.segments(path)
        val name = segments.lastOrNull() ?: return
        val above = segments.dropLast(1)
        if (above.joinToString("/").equals(folder.parent, ignoreCase = true)) return rename(folder, name)
        if (tree.findFolder(rootId, segments) != null) throw NameTakenException()
        val songs = songsIn(folder.id)
        songs.forEach { checkFree(tree, it) }
        val oldFolder = tree.fileOf(folder.id)
        // With a name that nobody has, because one of the folders above can have the one of now
        val passing = NewMusic.freeFolder(name + PART, namesIn(folder.parentId))
        var current = tree.rename(folder.id, passing)
        var parentId = folder.parentId
        try {
            val to = tree.findOrCreateFolder(rootId, above)
            current = tree.move(current, parentId, to)
            parentId = to
            current = tree.rename(current, name)
        } catch (e: Exception) {
            // As it was. The folders that were made for it go before, since one of them can have its name
            runCatching { if (parentId != folder.parentId) current = tree.move(current, parentId, folder.parentId) }
            runCatching { removeEmpty(listOf(above.joinToString("/"))) }
            runCatching { tree.rename(current, folder.name) }
            throw e
        }
        changesInside(songs, oldFolder, tree.fileOf(current))
    }

    private fun renameEntry(id: String, old: String, name: String): String {
        // The storage ignores the case, so it would find its own old name taken
        val current = if (old.equals(name, ignoreCase = true)) tree.rename(id, "$name$PART") else id
        return tree.rename(current, name)
    }

    fun trash(file: NewFile) {
        val lyrics = tree.list(file.parentId).find { NewFile(it.id, file.parentId, file.folder, it.name).isLyricsOf(file) }
        checkFree(tree, file.id)
        val old = tree.fileOf(file.id)
        val to = newTrash(file.folder)
        tree.move(file.id, file.parentId, to)
        changes += ChangedPath(old, null)
        lyrics?.let { tree.move(it.id, file.parentId, to) }
    }

    fun trash(folder: NewFolder) {
        val songs = songsIn(folder.id)
        songs.forEach { checkFree(tree, it) }
        val old = songs.map { tree.fileOf(it) }
        tree.move(folder.id, folder.parentId, newTrash(folder.parent))
        old.forEach { changes += ChangedPath(it, null) }
    }

    /** With all that it has, and without going through the trash. */
    fun delete(folder: NewFolder) {
        val songs = songsIn(folder.id)
        songs.forEach { checkFree(tree, it) }
        val old = songs.map { tree.fileOf(it) }
        if (!tree.deleteForever(folder.id)) throw IOException("Could not delete ${folder.name}")
        old.forEach { changes += ChangedPath(it, null) }
    }

    private fun songsIn(folderId: String): List<String> = tree.list(folderId).flatMap {
        if (it.isDirectory) songsIn(it.id) else if (NewFileKind.of(it.name) == NewFileKind.SONG) listOf(it.id) else emptyList()
    }

    private fun changesInside(songs: List<String>, old: File?, new: File?) {
        for (id in songs) {
            val file = tree.fileOf(id) ?: continue
            if (old != null && new != null) changes += ChangedPath(file, File(new, file.path.removePrefix(old.path).trim('/')))
        }
    }

    /** Each thing has its own folder there, with the folders where it was, so that it can go back. */
    private fun newTrash(folder: String): String {
        val trash = tree.findOrCreateFolder(rootId, listOf(TRASH))
        val taken = tree.list(trash).mapTo(HashSet()) { it.name }
        val stamp = generateSequence(now()) { it + 1 }.first { it.toString() !in taken }
        return tree.findOrCreateFolder(trash, listOf(stamp.toString()) + NewMusic.segments(folder))
    }

    /** The last one first. */
    fun trashed(): List<TrashItem> {
        val trash = tree.findFolder(rootId, listOf(TRASH)) ?: return emptyList()
        return tree.list(trash).filter { it.isDirectory }.mapNotNull { stamp ->
            var folder = ""
            var inside = tree.list(stamp.id)
            var last: String? = null
            // The folders where it was only have the next one
            while (inside.size == 1 && inside.single().isDirectory) {
                last?.let { folder = NewMusic.join(folder, it) }
                last = inside.single().name
                inside = tree.list(inside.single().id)
            }
            if (inside.isEmpty()) return@mapNotNull null
            val song = inside.filterNot { it.isDirectory }.let { files ->
                files.singleOrNull() ?: files.find { NewFileKind.of(it.name) == NewFileKind.SONG }?.takeIf { files.size == 2 && inside.size == 2 && files.any { file -> NewFileKind.of(file.name) == NewFileKind.LYRICS } }
            }
            val count = songsIn(stamp.id).size
            if (song != null && inside.size <= 2) TrashItem(stamp.name, song.name, last?.let { NewMusic.join(folder, it) }.orEmpty(), isFolder = false, songs = count)
            else TrashItem(stamp.name, last ?: inside.first().name, folder, isFolder = true, songs = count)
        }.sortedByDescending { it.stamp }
    }

    /** Where it was. If there is another one with its name, both stay. */
    fun restore(item: TrashItem) {
        val stamp = tree.findFolder(rootId, listOf(TRASH, item.stamp)) ?: return
        fun walk(id: String, path: List<String>) {
            // The lyrics last, to give them the name that their song gets
            val newNames = HashMap<String, String>()
            for (entry in tree.list(id).sortedBy { NewFileKind.of(it.name) == NewFileKind.LYRICS }) {
                if (entry.isDirectory) {
                    walk(entry.id, path + entry.name)
                    continue
                }
                val to = tree.findOrCreateFolder(rootId, path)
                val base = entry.name.substringBeforeLast('.')
                val wanted = newNames[base.lowercase()]?.takeIf { NewFileKind.of(entry.name) == NewFileKind.LYRICS }?.let { "$it.lrc" } ?: entry.name
                val name = NewMusic.freeName(wanted, namesIn(to) + (namesIn(id) - entry.name.lowercase()))
                if (NewFileKind.of(name) == NewFileKind.SONG) newNames[base.lowercase()] = name.substringBeforeLast('.')
                val moved = tree.move(if (name == entry.name) entry.id else tree.rename(entry.id, name), id, to)
                if (NewFileKind.of(name) == NewFileKind.SONG) changes += ChangedPath(null, tree.fileOf(moved))
            }
        }
        walk(stamp, emptyList())
        tree.deleteForever(stamp)
    }

    fun emptyTrash() {
        tree.findFolder(rootId, listOf(TRASH))?.let { if (!tree.deleteForever(it)) throw IOException("Could not empty the trash") }
    }

    /** The [file] and the rest of its parts, in order. */
    fun volumes(file: NewFile): List<SafTree.Entry> {
        val siblings = tree.list(file.parentId).filterNot { it.isDirectory }
        return ArchiveName.volumes(file.name, siblings.map { it.name }).map { name -> siblings.first { it.name == name } }
    }

    /**
     * To a folder next to it, with its name, or that of the only folder that it has inside. It has another name until it is whole:
     * if something fails, nothing of it is left.
     * @return the path of the new folder
     */
    fun unpack(file: NewFile, open: (List<SafTree.Entry>) -> PackedFiles, checkActive: () -> Unit = {}, onFile: (String) -> Unit = {}): String {
        tree.findFolder(file.parentId, listOf(UNPACKING))?.let { tree.deleteForever(it) }
        val temporary = tree.findOrCreateFolder(file.parentId, listOf(UNPACKING))
        try {
            open(volumes(file)).use { unpackAll(it, temporary, checkActive, onFile) }
            val inside = tree.list(temporary)
            if (inside.isEmpty()) throw IOException("${file.name} is empty")
            val only = inside.filter { it.isDirectory }.singleOrNull()
            val taken = namesIn(file.parentId)
            val folder = if (only == null) {
                val name = NewMusic.freeFolder(UploadPaths.cleanName(ArchiveName.of(file.name)?.base ?: file.baseName), taken)
                tree.rename(temporary, name) to name
            } else {
                // What was next to the folder goes in it
                for (entry in inside.filterNot { it.isDirectory }) {
                    val free = NewMusic.freeName(entry.name, namesIn(only.id) + (namesIn(temporary) - entry.name.lowercase()))
                    tree.move(if (free == entry.name) entry.id else tree.rename(entry.id, free), temporary, only.id)
                }
                val name = NewMusic.freeFolder(only.name, taken)
                val id = tree.move(if (name == only.name) only.id else tree.rename(only.id, name), temporary, file.parentId)
                tree.deleteForever(temporary)
                id to name
            }
            songsIn(folder.first).forEach { changes += ChangedPath(null, tree.fileOf(it)) }
            return NewMusic.join(file.folder, folder.second)
        } catch (e: Throwable) {
            runCatching { tree.deleteForever(temporary) }
            throw e
        }
    }

    private fun unpackAll(packed: PackedFiles, root: String, checkActive: () -> Unit, onFile: (String) -> Unit) {
        val folders = hashMapOf("" to root)
        val names = HashMap<String, MutableSet<String>>()
        fun folderOf(segments: List<String>): String = folders.getOrPut(segments.joinToString("/").lowercase()) {
            names.getOrPut(folderOf(segments.dropLast(1))) { HashSet() } += segments.last().lowercase()
            tree.findOrCreateFolder(root, segments)
        }
        val buffer = ByteArray(256 * 1024)
        while (true) {
            checkActive()
            val entry = packed.next() ?: return
            val segments = PackedPaths.segments(entry.path) ?: continue
            if (entry.isFolder) {
                folderOf(segments)
                continue
            }
            onFile(segments.last())
            val folder = folderOf(segments.dropLast(1))
            val inFolder = names.getOrPut(folder) { HashSet() }
            val name = NewMusic.freeName(segments.last(), inFolder)
            inFolder += name.lowercase()
            val id = tree.createFileId(folder, name) ?: throw IOException("Could not create $name")
            var size = 0L
            tree.openOutput(id).use { output ->
                while (true) {
                    checkActive()
                    val count = packed.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    size += count
                }
            }
            if (entry.size != null && entry.size != size) throw IOException("${entry.path} is cut short")
        }
    }

    /** With all of its parts. */
    fun trashArchive(file: NewFile) = volumes(file).forEach { trash(NewFile(it.id, file.parentId, file.folder, it.name)) }

    fun deleteArchive(file: NewFile) = volumes(file).forEach { if (!tree.deleteForever(it.id)) throw IOException("Could not delete ${it.name}") }

    private fun namesIn(folderId: String, of: SafTree = tree): Set<String> = of.list(folderId).mapTo(HashSet()) { it.name.lowercase() }

    /** Whether each of the [paths] is already in [to], without creating anything. */
    fun takenIn(to: SafTree, toRootId: String, paths: List<Pair<String, String>>): Set<String> {
        val names = HashMap<String, Set<String>>()
        return paths.filter { (folder, name) ->
            name.lowercase() in names.getOrPut(folder.lowercase()) {
                to.findFolder(toRootId, NewMusic.segments(folder))?.let { namesIn(it, to) }.orEmpty()
            }
        }.mapTo(HashSet()) { (folder, name) -> NewMusic.join(folder, name) }
    }

    /**
     * To [folder] inside of [toRootId], with its lyrics.
     * @return false if it stayed because its name is taken
     */
    fun moveOut(file: NewFile, to: SafTree, toRootId: String, folder: String, choice: TakenChoice, checkActive: () -> Unit = {}): Boolean {
        checkFree(tree, file.id)
        val toFolder = to.findOrCreateFolder(toRootId, NewMusic.segments(folder))
        val there = to.list(toFolder)
        val taken = there.find { it.name.equals(file.name, ignoreCase = true) }
        if (taken != null && choice == TakenChoice.SKIP) return false
        val lyrics = tree.list(file.parentId).find { NewFile(it.id, file.parentId, file.folder, it.name).isLyricsOf(file) }
        val old = tree.fileOf(file.id)
        var name = file.name
        var replaced: Replaced? = null
        if (taken != null && choice == TakenChoice.KEEP_BOTH) {
            name = NewMusic.freeName(file.name, there.mapTo(HashSet()) { it.name.lowercase() } + namesIn(file.parentId))
        } else if (taken != null) {
            if (taken.isDirectory) throw NameTakenException()
            checkFree(to, taken.id)
            val trash = newTrash(folder)
            replaced = Replaced(transfer(to, taken.id, taken.name, toFolder, tree, trash, taken.name, checkActive), trash, taken.name)
        }
        val moved = try {
            transfer(tree, file.id, file.name, file.parentId, to, toFolder, name, checkActive)
        } catch (e: Throwable) {
            // As it was: nobody has to look for it in the trash
            replaced?.let { transfer(tree, it.id, it.name, it.folderId, to, toFolder, it.name) {} }
            throw e
        }
        changes += ChangedPath(old, to.fileOf(moved))
        if (lyrics != null) {
            val lyricsName = name.substringBeforeLast('.') + ".lrc"
            // The song is already there: this is not worth an error
            runCatching {
                to.findFile(toFolder, lyricsName)?.let { other ->
                    if (replaced == null) return@runCatching
                    transfer(to, other.id, other.name, toFolder, tree, replaced.folderId, other.name) {}
                }
                transfer(tree, lyrics.id, lyrics.name, file.parentId, to, toFolder, lyricsName) {}
            }
        }
        return true
    }

    private class Replaced(val id: String, val folderId: String, val name: String)

    /** False if there is one with that name, and then it stays. */
    fun moveCompanion(file: NewFile, to: SafTree, toRootId: String, folder: String, checkActive: () -> Unit = {}): Boolean {
        val toFolder = to.findOrCreateFolder(toRootId, NewMusic.segments(folder))
        if (file.name.lowercase() in namesIn(toFolder, to)) return false
        transfer(tree, file.id, file.name, file.parentId, to, toFolder, file.name, checkActive)
        return true
    }

    /** These and the ones above, if nothing is left in them. */
    fun removeEmpty(paths: Collection<String>) {
        for (path in paths.distinct().sortedByDescending { NewMusic.segments(it).size }) {
            var segments = NewMusic.segments(path)
            while (segments.isNotEmpty()) {
                val id = tree.findFolder(rootId, segments)
                if (id != null) {
                    if (tree.list(id).isNotEmpty()) break
                    tree.deleteFolder(id)
                }
                segments = segments.dropLast(1)
            }
        }
    }

    companion object {
        const val TRASH = ".xpider_trash"

        /** Of a copy that has not ended, so that nobody takes it for a song. */
        const val PART = ".xpider-part"

        /** Of the folder of an archive that is not whole yet. */
        const val UNPACKING = ".xpider_unpacking"

        private val NUMBERS = Regex("""\d+""")

        /** "2" before "10". */
        val NATURAL: Comparator<String> = compareBy { text -> NUMBERS.replace(text.lowercase()) { it.value.trimStart('0').padStart(12, '0') } }

        /** @return its new id. Between two storages it is copied, compared, and only then deleted from the first one. */
        internal fun transfer(
            from: SafTree, id: String, oldName: String, parentId: String, to: SafTree, toFolderId: String, name: String, checkActive: () -> Unit
        ): String {
            if (to.list(toFolderId).any { it.name.equals(name, ignoreCase = true) }) throw NameTakenException()
            if (from is FileTree && to is FileTree) {
                val target = File(toFolderId, name)
                if (File(id).renameTo(target)) return target.path
            } else if (from === to) {
                val renamed = if (name == oldName) id else from.rename(id, name)
                try {
                    return from.move(renamed, parentId, toFolderId)
                } catch (e: Exception) {
                    if (renamed != id) from.rename(renamed, oldName)
                    throw e
                }
            }
            return copy(from, id, to, toFolderId, name, checkActive)
        }

        internal fun copy(from: SafTree, id: String, to: SafTree, toFolderId: String, name: String, checkActive: () -> Unit): String {
            // Of one that was cut short
            to.findFile(toFolderId, name + PART)?.let { to.deleteForever(it.id) }
            val part = to.createFileId(toFolderId, name + PART) ?: throw IOException("Could not create $name")
            var current = part
            var isWhole = false
            try {
                val original = MessageDigest.getInstance("SHA-256")
                from.openInput(id).use { input -> to.openOutput(part).use { output -> each(input, checkActive) { bytes, count -> original.update(bytes, 0, count); output.write(bytes, 0, count) } } }
                val written = MessageDigest.getInstance("SHA-256")
                to.openInput(part).use { input -> each(input, checkActive) { bytes, count -> written.update(bytes, 0, count) } }
                if (!original.digest().contentEquals(written.digest())) throw IOException("The copy of $name is not the same")
                isWhole = true
                current = to.rename(part, name)
                if (!from.deleteForever(id)) throw IOException("Could not take $name out of its folder")
                return current
            } catch (e: Throwable) {
                // One that is whole, only while the original is there
                if (!isWhole || runCatching { from.openInput(id).close() }.isSuccess) runCatching { to.deleteForever(current) }
                throw e
            }
        }

        private inline fun each(input: InputStream, checkActive: () -> Unit, use: (ByteArray, Int) -> Unit) {
            val buffer = ByteArray(256 * 1024)
            while (true) {
                checkActive()
                val count = input.read(buffer)
                if (count < 0) return
                use(buffer, count)
            }
        }
    }
}
