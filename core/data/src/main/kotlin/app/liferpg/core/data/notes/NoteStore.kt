package app.liferpg.core.data.notes

/** One file or folder inside the notes folder. [path] is relative, `/`-separated, no leading slash. */
data class FsEntry(val path: String, val isDir: Boolean, val lastModified: Long, val size: Long) {
    val name: String get() = path.substringAfterLast('/')
    val parent: String get() = path.substringBeforeLast('/', "")
}

/** Version of a file as we last saw it; a different stamp on disk means someone else changed it. */
data class FileStamp(val lastModified: Long, val size: Long)

fun FsEntry.stamp() = FileStamp(lastModified, size)

/**
 * The few filesystem primitives the notes module needs. The app implements them with the Storage
 * Access Framework ([SafNoteFs]); tests use an in-memory map. Paths are relative to the picked folder.
 */
interface NoteFs {
    /** Every entry under the root, recursively; hidden folders (`.obsidian`, `.trash`) are not entered. */
    suspend fun walk(): List<FsEntry>
    suspend fun list(dir: String): List<FsEntry>
    suspend fun stat(path: String): FsEntry?
    suspend fun read(path: String): String?

    /** Creates [path] (parent folder must exist) or truncates it, and writes [text] as UTF-8. */
    suspend fun write(path: String, text: String)
    suspend fun mkdirs(dir: String)

    /** Renames inside the same folder; false if [newName] already exists or the provider refuses. */
    suspend fun rename(path: String, newName: String): Boolean

    /** Moves [path] into folder [toDir] (keeping its name); false if a same-named entry exists there. */
    suspend fun move(path: String, toDir: String): Boolean
    suspend fun delete(path: String): Boolean
}

/**
 * Safe file operations on top of [NoteFs]:
 * - **atomic save:** write `.<name>.tmp` → rename the old file to `.<name>.bak` → rename the temp
 *   file into place → delete the backup. A crash at any step leaves either the old or the new
 *   complete file, and [recover] finishes the job on the next scan;
 * - **conflicts:** a save checks the file's stamp first; if the file changed since it was opened
 *   (Obsidian, Syncthing …) the edit goes to a separate "(conflict …)" copy and both are kept;
 * - **delete** moves to `.trash/` (Obsidian's convention), never erases.
 */
class NoteStore(private val fs: NoteFs) {

    sealed interface SaveResult {
        data class Saved(val stamp: FileStamp?) : SaveResult
        /** The file changed elsewhere; our text was written to [path] instead. */
        data class Conflict(val path: String, val stamp: FileStamp?) : SaveResult
    }

    private fun tmpName(name: String) = ".$name.tmp"
    private fun bakName(name: String) = ".$name.bak"
    private fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"

    suspend fun save(path: String, text: String): FileStamp? {
        val dir = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val tmp = join(dir, tmpName(name))
        val bak = join(dir, bakName(name))
        fs.delete(tmp)
        fs.write(tmp, text)
        val hadOld = fs.stat(path) != null
        if (hadOld) {
            fs.delete(bak)
            check(fs.rename(path, bakName(name))) { "could not back up $path" }
        }
        if (!fs.rename(tmp, name)) {
            // put the old file back; the new text stays in the temp file for recovery
            if (hadOld) fs.rename(bak, name)
            error("could not move the new version of $path into place")
        }
        if (hadOld) fs.delete(bak)
        return fs.stat(path)?.stamp()
    }

    /**
     * Saves unless someone else changed the file since we loaded or last saved it. The check is by
     * **content**: [baseText] is the text we last read or wrote (null = new file). Modified times
     * reported by storage providers can lag right after a rename, so a different [baseline] stamp
     * alone never means a conflict; it only skips the read when the stamp still matches.
     * [ownText] is the text this app last wrote to [path] (a save whose caller never saw the result
     * must not look like someone else's edit).
     * On a real conflict, [text] goes to a "(conflictLabel)" copy and both files are kept.
     */
    suspend fun saveChecked(path: String, text: String, baseline: FileStamp?, baseText: String?, conflictLabel: String, ownText: String? = null): SaveResult {
        val now = fs.stat(path)
        val changed = when {
            now == null -> false // new, or deleted elsewhere: (re)create with our text
            baseline != null && now.stamp() == baseline -> false
            // [ownText] = what this app last wrote there: never a conflict with ourselves
            else -> fs.read(path).orEmpty().let { disk -> disk != text && disk != baseText.orEmpty() && disk != ownText }
        }
        if (!changed) return SaveResult.Saved(save(path, text))
        val dir = path.substringBeforeLast('/', "")
        val title = NoteNames.titleOf(path.substringAfterLast('/'))
        val taken = fs.list(dir).map { NoteNames.titleOf(it.name) }
        val copy = join(dir, NoteNames.unique("$title ($conflictLabel)", taken) + NoteNames.EXT)
        return SaveResult.Conflict(copy, save(copy, text))
    }

    /**
     * Finishes interrupted saves found in [entries]. Returns the paths it touched.
     * - `X` missing, `.X.tmp` and `.X.bak` present → the temp file is complete: move it into place.
     * - `X` missing, only `.X.bak` → restore the backup.
     * - `X` missing, only `.X.tmp` → first save of a new note was interrupted: keep what was written.
     * - `X` present → leftovers are stale: delete them (the real file is intact).
     */
    suspend fun recover(entries: List<FsEntry>): List<String> {
        val touched = mutableListOf<String>()
        val byDir = entries.filter { !it.isDir }.groupBy { it.parent }
        for ((dir, files) in byDir) {
            val names = files.map { it.name }.toSet()
            val leftovers = files.map { it.name }.filter { it.startsWith(".") && (it.endsWith(".tmp") || it.endsWith(".bak")) }
            val targets = leftovers.map { it.removePrefix(".").removeSuffix(".tmp").removeSuffix(".bak") }.toSet()
            for (target in targets) {
                if (!NoteNames.isNoteFile(target)) continue
                val tmp = tmpName(target)
                val bak = bakName(target)
                val path = join(dir, target)
                when {
                    target in names -> {
                        if (tmp in names) fs.delete(join(dir, tmp))
                        if (bak in names) fs.delete(join(dir, bak))
                    }
                    tmp in names -> {
                        if (fs.rename(join(dir, tmp), target)) {
                            if (bak in names) fs.delete(join(dir, bak))
                        }
                    }
                    bak in names -> fs.rename(join(dir, bak), target)
                }
                touched += path
            }
        }
        return touched
    }

    /** Moves a note or folder to `.trash/` (unique name there). */
    suspend fun trash(path: String): Boolean {
        fs.mkdirs(TRASH)
        val name = path.substringAfterLast('/')
        val taken = fs.list(TRASH).map { it.name }.toSet()
        if (name !in taken) return fs.move(path, TRASH)
        val base = if (name.endsWith(NoteNames.EXT)) name.removeSuffix(NoteNames.EXT) else name
        val ext = if (name.endsWith(NoteNames.EXT)) NoteNames.EXT else ""
        var n = 2
        while ("$base $n$ext" in taken) n++
        val renamed = "$base $n$ext"
        if (!fs.rename(path, renamed)) return false
        return fs.move(join(path.substringBeforeLast('/', ""), renamed), TRASH)
    }

    companion object {
        const val TRASH = ".trash"
    }
}
