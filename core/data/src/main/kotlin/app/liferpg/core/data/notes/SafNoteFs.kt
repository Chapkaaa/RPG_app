package app.liferpg.core.data.notes

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.util.concurrent.ConcurrentHashMap

/**
 * [NoteFs] over the Storage Access Framework for a tree picked with `ACTION_OPEN_DOCUMENT_TREE`.
 * Uses `DocumentsContract` queries directly (one query per folder) instead of `DocumentFile`,
 * which queries per child and is very slow on large vaults. Document ids are cached by path.
 */
class SafNoteFs(private val resolver: ContentResolver, private val tree: Uri) : NoteFs {

    private val rootId: String = DocumentsContract.getTreeDocumentId(tree)
    private val ids = ConcurrentHashMap<String, String>().apply { put("", rootId) }

    private fun docUri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private data class Child(val id: String, val name: String, val isDir: Boolean, val modified: Long, val size: Long)

    private fun children(dirId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId)
        val cols = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE)
        val out = mutableListOf<Child>()
        resolver.query(uri, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                out += Child(
                    c.getString(0), c.getString(1) ?: continue, c.getString(2) == Document.MIME_TYPE_DIR,
                    if (c.isNull(3)) 0L else c.getLong(3), if (c.isNull(4)) 0L else c.getLong(4),
                )
            }
        }
        return out
    }

    private fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"

    /** Document id for [path], resolving (and caching) folder by folder. */
    private fun idOf(path: String): String? {
        ids[path]?.let { return it }
        val parent = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val pid = idOf(parent) ?: return null
        val match = children(pid).firstOrNull { it.name == name } ?: return null
        ids[path] = match.id
        return match.id
    }

    private fun forget(path: String) {
        ids.keys.filter { it == path || it.startsWith("$path/") }.forEach { ids.remove(it) }
    }

    override suspend fun walk(): List<FsEntry> {
        val out = mutableListOf<FsEntry>()
        ids.clear()
        ids[""] = rootId
        fun visit(dir: String, id: String) {
            for (ch in children(id)) {
                val p = join(dir, ch.name)
                ids[p] = ch.id
                out += FsEntry(p, ch.isDir, ch.modified, ch.size)
                if (ch.isDir && !NoteNames.isHidden(ch.name)) visit(p, ch.id)
            }
        }
        visit("", rootId)
        return out
    }

    override suspend fun list(dir: String): List<FsEntry> {
        val id = idOf(dir) ?: return emptyList()
        return children(id).map { ch -> join(dir, ch.name).also { ids[it] = ch.id }.let { FsEntry(it, ch.isDir, ch.modified, ch.size) } }
    }

    override suspend fun stat(path: String): FsEntry? {
        if (path.isEmpty()) return FsEntry("", true, 0, 0)
        val parent = path.substringBeforeLast('/', "")
        val pid = idOf(parent) ?: return null
        val ch = children(pid).firstOrNull { it.name == path.substringAfterLast('/') } ?: run { forget(path); return null }
        ids[path] = ch.id
        return FsEntry(path, ch.isDir, ch.modified, ch.size)
    }

    override suspend fun read(path: String): String? {
        val id = idOf(path) ?: return null
        return runCatching { resolver.openInputStream(docUri(id))?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }

    override suspend fun write(path: String, text: String) {
        val id = idOf(path) ?: run {
            val parent = path.substringBeforeLast('/', "")
            mkdirs(parent)
            val pid = idOf(parent) ?: error("no folder $parent")
            // octet-stream: providers keep the name exactly as given (no extra extension)
            val uri = DocumentsContract.createDocument(resolver, docUri(pid), "application/octet-stream", path.substringAfterLast('/'))
                ?: error("could not create $path")
            DocumentsContract.getDocumentId(uri).also { ids[path] = it }
        }
        resolver.openOutputStream(docUri(id), "wt")?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            (out as? java.io.FileOutputStream)?.fd?.sync()
        } ?: error("could not open $path")
    }

    override suspend fun mkdirs(dir: String) {
        if (dir.isEmpty() || idOf(dir) != null) return
        val parent = dir.substringBeforeLast('/', "")
        mkdirs(parent)
        val pid = idOf(parent) ?: error("no folder $parent")
        val uri = DocumentsContract.createDocument(resolver, docUri(pid), Document.MIME_TYPE_DIR, dir.substringAfterLast('/'))
            ?: error("could not create folder $dir")
        ids[dir] = DocumentsContract.getDocumentId(uri)
    }

    override suspend fun rename(path: String, newName: String): Boolean {
        val id = idOf(path) ?: return false
        val parent = path.substringBeforeLast('/', "")
        if (stat(join(parent, newName)) != null) return false
        val newUri = runCatching { DocumentsContract.renameDocument(resolver, docUri(id), newName) }.getOrNull() ?: return false
        forget(path)
        val newId = DocumentsContract.getDocumentId(newUri)
        // a provider may silently make the name unique ("x (1).md"): treat that as failure and undo
        val actual = children(idOf(parent) ?: return false).firstOrNull { it.id == newId }?.name
        if (actual != newName) {
            runCatching { DocumentsContract.renameDocument(resolver, docUri(newId), path.substringAfterLast('/')) }
            return false
        }
        ids[join(parent, newName)] = newId
        return true
    }

    override suspend fun move(path: String, toDir: String): Boolean {
        val id = idOf(path) ?: return false
        val fromDir = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        if (stat(join(toDir, name)) != null) return false
        val src = idOf(fromDir) ?: return false
        val dst = idOf(toDir) ?: return false
        val moved = runCatching { DocumentsContract.moveDocument(resolver, docUri(id), docUri(src), docUri(dst)) }.getOrNull()
        forget(path)
        if (moved != null) {
            ids[join(toDir, name)] = DocumentsContract.getDocumentId(moved)
            return true
        }
        // provider without move: copy files (folders are not copied)
        val e = stat(path) ?: return false
        if (e.isDir) return false
        val text = read(path) ?: return false
        write(join(toDir, name), text)
        return delete(path)
    }

    override suspend fun delete(path: String): Boolean {
        val id = idOf(path) ?: return false
        val ok = runCatching { DocumentsContract.deleteDocument(resolver, docUri(id)) }.getOrDefault(false)
        forget(path)
        return ok
    }
}
