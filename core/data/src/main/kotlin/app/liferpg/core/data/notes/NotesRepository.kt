package app.liferpg.core.data.notes

import android.content.Context
import androidx.core.net.toUri
import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.NoteEntity
import app.liferpg.core.data.db.NoteFolderEntity
import app.liferpg.core.data.db.NoteLinkEntity
import app.liferpg.core.data.db.NoteTagEntity
import app.liferpg.core.data.db.NotesDao
import app.liferpg.core.data.db.TagCount
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.game.DailyNoteWritten
import app.liferpg.game.NoteCreated
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class NoteSummary(
    val id: String,
    val path: String,
    val folder: String,
    val title: String,
    val snippet: String,
    val words: Int,
    val modified: Long,
    val pinned: Boolean,
    val lastOpenedAt: Long?,
    val dailyDate: String?,
)

data class NoteFolder(val path: String, val name: String, val parent: String)

/** An opened note: the file's text and the stamp it had (for conflict detection). */
data class NoteDoc(val id: String, val path: String, val title: String, val text: String, val stamp: FileStamp?)

data class NotesLocation(val uri: String, val name: String)

/** Hub tile: how many notes and whether today's daily note has its 50 words. */
data class NotesSummary(val configured: Boolean, val count: Int, val dailyWritten: Boolean, val dailyStarted: Boolean)

sealed interface NoteSave {
    data class Saved(val stamp: FileStamp?) : NoteSave
    /** Changed elsewhere since it was opened: our text was saved as a new note [id] at [path]. */
    data class Conflict(val id: String, val path: String, val stamp: FileStamp?) : NoteSave
    data class Failed(val message: String) : NoteSave
}

enum class NoteOpResult { OK, NAME_TAKEN, FAILED }

interface NotesRepository {
    val location: Flow<NotesLocation?>
    val notes: Flow<List<NoteSummary>>
    val folders: Flow<List<NoteFolder>>
    val tags: Flow<List<TagCount>>
    val summary: Flow<NotesSummary>
    val scanning: StateFlow<Boolean>

    /** Stores the picked folder (permission already persisted) and rebuilds the index. */
    suspend fun setFolder(uri: String, name: String)

    /** Incremental refresh: recovers interrupted saves, re-reads changed files. Returns changed count. */
    suspend fun scan(): Int

    suspend fun search(query: String): List<NoteSummary>
    fun withTag(tag: String): Flow<List<NoteSummary>>
    fun backlinks(id: String): Flow<List<NoteSummary>>

    suspend fun open(id: String): NoteDoc?
    /** [baseText] = the text last loaded or saved (conflict check by content). */
    suspend fun save(id: String, text: String, baseline: FileStamp?, baseText: String?): NoteSave

    suspend fun create(folder: String, title: String): String?
    suspend fun rename(id: String, title: String): NoteOpResult
    suspend fun move(id: String, folder: String): NoteOpResult
    suspend fun trash(id: String): Boolean
    suspend fun setPinned(id: String, pinned: Boolean)

    suspend fun createFolder(parent: String, name: String): NoteOpResult
    suspend fun renameFolder(path: String, name: String): NoteOpResult
    suspend fun moveFolder(path: String, toParent: String): NoteOpResult
    suspend fun trashFolder(path: String): Boolean

    /**
     * Opens (creating from the template if needed) today's `Daily/yyyy-MM-dd.md` for the game day.
     * [weekdays] = localised names Monday…Sunday for `{{weekday}}`.
     */
    suspend fun openDaily(weekdays: List<String>): String?

    /** Note id for a `[[target]]`; creates the note in [createIn] if it doesn't exist (as Obsidian does). */
    suspend fun resolveLink(target: String, createIn: String): String?
}

@Singleton
class NotesRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: NotesDao,
    private val settings: SettingsRepository,
    private val game: GameRepository,
    private val time: TimeProvider,
) : NotesRepository {

    private val mutex = Mutex()
    private val _scanning = MutableStateFlow(false)
    override val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private var fsFor: Pair<String, NoteFs>? = null

    override val location: Flow<NotesLocation?> = settings.settings.map { s ->
        s.notesTreeUri?.let { NotesLocation(it, s.notesFolderName ?: it) }
    }.distinctUntilChanged()

    override val notes: Flow<List<NoteSummary>> = dao.observeNotes().map { rows -> rows.map { it.summary() } }

    override val folders: Flow<List<NoteFolder>> = dao.observeFolders().map { rows -> rows.map { NoteFolder(it.path, it.name, it.parent) } }

    override val tags: Flow<List<TagCount>> = dao.observeTags()

    override val summary: Flow<NotesSummary> = combine(location, notes, game.hero.filterNotNull()) { loc, n, hero ->
        val today = hero.today.toString()
        NotesSummary(
            configured = loc != null,
            count = n.size,
            dailyWritten = hero.state.lastDailyNoteDay == today,
            dailyStarted = n.any { it.dailyDate == today },
        )
    }

    override fun withTag(tag: String): Flow<List<NoteSummary>> = combine(notes, dao.observeAllTags()) { n, t ->
        val ids = t.filter { it.tagLower == tag.lowercase() }.map { it.noteId }.toSet()
        n.filter { it.id in ids }
    }

    override fun backlinks(id: String): Flow<List<NoteSummary>> = combine(notes, dao.observeAllLinks()) { n, links ->
        val me = n.firstOrNull { it.id == id } ?: return@combine emptyList()
        val keys = setOf(me.title.lowercase(), me.path.removeSuffix(NoteNames.EXT).lowercase())
        val sources = links.filter { it.targetLower in keys && it.sourceId != id }.map { it.sourceId }.toSet()
        n.filter { it.id in sources }
    }

    // ------------------------------------------------------------------ folder & scan

    private suspend fun fs(): NoteFs? {
        val uri = settings.settings.first().notesTreeUri ?: return null
        fsFor?.let { (u, f) -> if (u == uri) return f }
        return SafNoteFs(context.contentResolver, uri.toUri()).also { fsFor = uri to it }
    }

    override suspend fun setFolder(uri: String, name: String) {
        io {
            mutex.withLock {
                settings.setNotesFolder(uri, name)
                fsFor = null
                dao.clearIndex()
            }
        }
        scan()
    }

    override suspend fun scan(): Int = io {
        mutex.withLock {
            val fs = fs() ?: return@withLock 0
            _scanning.value = true
            try {
                val store = NoteStore(fs)
                var entries = runCatching { fs.walk() }.getOrElse { return@withLock 0 }
                if (store.recover(entries).isNotEmpty()) entries = fs.walk()
                val existing = dao.allNotesIncludingDeleted()
                val plan = NotesIndex.plan(entries, existing.map { NotesIndex.Indexed(it.path, FileStamp(it.fileModified, it.fileSize), it.deletedAt != null) })
                val now = time.nowMillis()
                val byPath = existing.associateBy { it.path }
                for (f in plan.read) {
                    val text = fs.read(f.path) ?: continue
                    index(byPath[f.path], f.path, text, f.stamp(), now)
                }
                plan.gone.forEach { p -> byPath[p]?.let { dao.reindex(it.copy(deletedAt = now, updatedAt = now), emptyList(), emptyList(), "") } }
                syncFolders(plan.folders, now)
                reconcileDaily()
                plan.read.size + plan.gone.size
            } finally {
                _scanning.value = false
            }
        }
    }

    private suspend fun syncFolders(dirs: List<FsEntry>, now: Long) {
        val old = dao.allFoldersIncludingDeleted().associateBy { it.path }
        val present = dirs.map { it.path }.toSet()
        val rows = dirs.map { d ->
            old[d.path]?.copy(deletedAt = null, updatedAt = if (old[d.path]?.deletedAt != null) now else old.getValue(d.path).updatedAt)
                ?: NoteFolderEntity(Ids.newId(now), d.path, d.parent, d.name, now, now)
        } + old.values.filter { it.path !in present && it.deletedAt == null }.map { it.copy(deletedAt = now, updatedAt = now) }
        dao.upsertFolders(rows)
    }

    /** (Re)indexes one note from its text. Keeps id, pin and last-opened of an existing row. */
    private suspend fun index(old: NoteEntity?, path: String, text: String, stamp: FileStamp?, now: Long): NoteEntity {
        val title = NoteNames.titleOf(path.substringAfterLast('/'))
        val id = old?.id ?: Ids.newId(now)
        val note = NoteEntity(
            id = id, path = path, folder = path.substringBeforeLast('/', ""), title = title, titleLower = title.lowercase(),
            snippet = Markdown.snippet(text, skip = title), words = Markdown.words(text),
            fileModified = stamp?.lastModified ?: 0, fileSize = stamp?.size ?: text.toByteArray().size.toLong(),
            dailyDate = NotesIndex.dailyDate(path)?.toString(),
            pinned = old?.pinned ?: false, lastOpenedAt = old?.lastOpenedAt,
            createdAt = old?.createdAt ?: now, updatedAt = now, deletedAt = null,
        )
        val tags = Markdown.tags(text).map { NoteTagEntity(Ids.newId(now), id, it, it.lowercase(), now, now) }
        val links = Markdown.wikilinks(text).map { NoteLinkEntity(Ids.newId(now), id, it.target, it.target.lowercase(), it.alias, now, now) }
        dao.reindex(note, tags, links, text)
        return note
    }

    override suspend fun search(query: String): List<NoteSummary> = io {
        val terms = query.trim().split(Regex("\\s+")).map { it.replace(Regex("""["*^():\-]"""), "") }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) return@io emptyList()
        val match = terms.joinToString(" ") { "$it*" }
        val ids = runCatching { dao.search(match) }.getOrDefault(emptyList()).toSet()
        val byTitle = dao.liveNotes().filter { n -> terms.all { n.titleLower.contains(it.lowercase()) } }.map { it.id }
        dao.liveNotes().filter { it.id in ids || it.id in byTitle }
            .sortedWith(compareByDescending<NoteEntity> { it.id in byTitle }.thenByDescending { it.fileModified })
            .map { it.summary() }
    }

    // ------------------------------------------------------------------ open / save

    override suspend fun open(id: String): NoteDoc? = io {
        val fs = fs() ?: return@io null
        val row = dao.note(id) ?: return@io null
        val st = fs.stat(row.path) ?: return@io null
        val text = fs.read(row.path) ?: return@io null
        val now = time.nowMillis()
        // pick up external edits right away
        val fresh = if (st.stamp() != FileStamp(row.fileModified, row.fileSize)) index(row, row.path, text, st.stamp(), now) else row
        dao.upsertNote(fresh.copy(lastOpenedAt = now))
        NoteDoc(id, row.path, row.title, text, st.stamp())
    }

    /** Text this app last wrote per path (see [NoteStore.saveChecked]). */
    private val lastWritten = java.util.concurrent.ConcurrentHashMap<String, String>()

    override suspend fun save(id: String, text: String, baseline: FileStamp?, baseText: String?): NoteSave = io {
        // a save that has started always finishes: cancelling it after the file was written would
        // leave the caller with a stale baseline and turn its own write into a "conflict"
        withContext(NonCancellable) { mutex.withLock {
            val fs = fs() ?: return@withLock NoteSave.Failed("no folder")
            val row = dao.note(id) ?: return@withLock NoteSave.Failed("unknown note")
            val now = time.nowMillis()
            val label = "conflict " + Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm"))
            val result = runCatching { NoteStore(fs).saveChecked(row.path, text, baseline, baseText, label, lastWritten[row.path]) }
                .getOrElse { return@withLock NoteSave.Failed(it.message ?: "write failed") }
            when (result) {
                is NoteStore.SaveResult.Saved -> {
                    lastWritten[row.path] = text
                    index(row, row.path, text, result.stamp, now)
                    if (row.dailyDate != null) reconcileDaily()
                    NoteSave.Saved(result.stamp)
                }
                is NoteStore.SaveResult.Conflict -> {
                    // re-index the external version too, then the conflict copy
                    fs.read(row.path)?.let { ext -> index(row, row.path, ext, fs.stat(row.path)?.stamp(), now) }
                    lastWritten[result.path] = text
                    val copy = index(dao.noteByPath(result.path), result.path, text, result.stamp, now)
                    NoteSave.Conflict(copy.id, copy.path, result.stamp)
                }
            }
        } }
    }

    // ------------------------------------------------------------------ structure

    private fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"

    override suspend fun create(folder: String, title: String): String? = io {
        mutex.withLock {
            val fs = fs() ?: return@withLock null
            val now = time.nowMillis()
            fs.mkdirs(folder)
            val taken = fs.list(folder).map { NoteNames.titleOf(it.name) }
            val name = NoteNames.unique(NoteNames.sanitize(title, "Untitled"), taken)
            val path = join(folder, name + NoteNames.EXT)
            val stamp = runCatching { NoteStore(fs).save(path, "") }.getOrElse { return@withLock null }
            val note = index(dao.noteByPath(path), path, "", stamp, now)
            val st = game.stamp(now)
            game.record(NoteCreated(st.id, st.occurredAt, st.day, note.id, note.title))
            note.id
        }
    }

    override suspend fun rename(id: String, title: String): NoteOpResult = io {
        mutex.withLock {
            val fs = fs() ?: return@withLock NoteOpResult.FAILED
            val row = dao.note(id) ?: return@withLock NoteOpResult.FAILED
            val name = NoteNames.sanitize(title, row.title)
            if (name == row.title) return@withLock NoteOpResult.OK
            val newPath = join(row.folder, name + NoteNames.EXT)
            if (!name.equals(row.title, ignoreCase = true) && fs.stat(newPath) != null) return@withLock NoteOpResult.NAME_TAKEN
            if (!fs.rename(row.path, name + NoteNames.EXT)) return@withLock NoteOpResult.FAILED
            repath(row, newPath)
            NoteOpResult.OK
        }
    }

    override suspend fun move(id: String, folder: String): NoteOpResult = io {
        mutex.withLock {
            val fs = fs() ?: return@withLock NoteOpResult.FAILED
            val row = dao.note(id) ?: return@withLock NoteOpResult.FAILED
            if (row.folder == folder) return@withLock NoteOpResult.OK
            val newPath = join(folder, row.path.substringAfterLast('/'))
            if (fs.stat(newPath) != null) return@withLock NoteOpResult.NAME_TAKEN
            fs.mkdirs(folder)
            if (!fs.move(row.path, folder)) return@withLock NoteOpResult.FAILED
            repath(row, newPath)
            NoteOpResult.OK
        }
    }

    private suspend fun repath(row: NoteEntity, newPath: String) {
        val now = time.nowMillis()
        lastWritten.remove(row.path)?.let { lastWritten[newPath] = it }
        // An existing (deleted) index row for the target path would clash on the unique index.
        dao.noteByPath(newPath)?.takeIf { it.id != row.id }?.let { dao.forget(it.id) }
        val title = NoteNames.titleOf(newPath.substringAfterLast('/'))
        val st = fs()?.stat(newPath)
        dao.upsertNote(
            row.copy(
                path = newPath, folder = newPath.substringBeforeLast('/', ""), title = title, titleLower = title.lowercase(),
                dailyDate = NotesIndex.dailyDate(newPath)?.toString(),
                fileModified = st?.lastModified ?: row.fileModified, fileSize = st?.size ?: row.fileSize, updatedAt = now,
            ),
        )
    }

    override suspend fun trash(id: String): Boolean = io {
        mutex.withLock {
            val fs = fs() ?: return@withLock false
            val row = dao.note(id) ?: return@withLock false
            if (!NoteStore(fs).trash(row.path)) return@withLock false
            val now = time.nowMillis()
            dao.reindex(row.copy(deletedAt = now, updatedAt = now, pinned = false), emptyList(), emptyList(), "")
            // a note created and deleted on the same game day gives nothing (closed days stay as they are)
            val today = game.clock().dayOf(now).toString()
            val created = game.liveEvents("note_created", today).filterIsInstance<NoteCreated>().filter { it.noteId == id && it.day == today }
            val daily = if (row.dailyDate == today) game.liveEvents("daily_note", today).filterIsInstance<DailyNoteWritten>().filter { it.day == today } else emptyList()
            if (created.isNotEmpty() || daily.isNotEmpty()) game.replace(created.map { it.id } + daily.map { it.id }, emptyList())
            true
        }
    }

    override suspend fun setPinned(id: String, pinned: Boolean) = io {
        val row = dao.note(id) ?: return@io
        dao.upsertNote(row.copy(pinned = pinned, updatedAt = time.nowMillis()))
    }

    override suspend fun createFolder(parent: String, name: String): NoteOpResult = io {
        mutex.withLock {
            val fs = fs() ?: return@withLock NoteOpResult.FAILED
            val clean = NoteNames.sanitize(name, "").ifEmpty { return@withLock NoteOpResult.FAILED }
            val path = join(parent, clean)
            if (fs.stat(path) != null) return@withLock NoteOpResult.NAME_TAKEN
            runCatching { fs.mkdirs(path) }.getOrElse { return@withLock NoteOpResult.FAILED }
            val now = time.nowMillis()
            dao.upsertFolders(listOf(NoteFolderEntity(Ids.newId(now), path, parent, clean, now, now)))
            NoteOpResult.OK
        }
    }

    override suspend fun renameFolder(path: String, name: String): NoteOpResult = structural {
        val fs = fs() ?: return@structural NoteOpResult.FAILED
        val clean = NoteNames.sanitize(name, "").ifEmpty { return@structural NoteOpResult.FAILED }
        val parent = path.substringBeforeLast('/', "")
        val newPath = join(parent, clean)
        if (newPath == path) return@structural NoteOpResult.OK
        if (fs.stat(newPath) != null) return@structural NoteOpResult.NAME_TAKEN
        if (!fs.rename(path, clean)) return@structural NoteOpResult.FAILED
        repathTree(path, newPath)
        NoteOpResult.OK
    }

    override suspend fun moveFolder(path: String, toParent: String): NoteOpResult = structural {
        val fs = fs() ?: return@structural NoteOpResult.FAILED
        if (toParent == path || toParent.startsWith("$path/")) return@structural NoteOpResult.FAILED
        val newPath = join(toParent, path.substringAfterLast('/'))
        if (fs.stat(newPath) != null) return@structural NoteOpResult.NAME_TAKEN
        if (!fs.move(path, toParent)) return@structural NoteOpResult.FAILED
        repathTree(path, newPath)
        NoteOpResult.OK
    }

    override suspend fun trashFolder(path: String): Boolean = structural {
        val fs = fs() ?: return@structural false
        if (!NoteStore(fs).trash(path)) return@structural false
        val now = time.nowMillis()
        dao.allNotesIncludingDeleted().filter { it.deletedAt == null && it.path.startsWith("$path/") }
            .forEach { dao.reindex(it.copy(deletedAt = now, updatedAt = now, pinned = false), emptyList(), emptyList(), "") }
        dao.upsertFolders(dao.allFoldersIncludingDeleted().filter { it.deletedAt == null && (it.path == path || it.path.startsWith("$path/")) }.map { it.copy(deletedAt = now, updatedAt = now) })
        true
    }

    private suspend fun <T> structural(block: suspend () -> T): T {
        val r = io { mutex.withLock { block() } }
        scan()
        return r
    }

    /** Rewrites index paths under a renamed / moved folder, keeping ids and pins. */
    private suspend fun repathTree(old: String, new: String) {
        val now = time.nowMillis()
        fun swap(p: String) = if (p == old) new else new + p.removePrefix(old)
        dao.upsertNotes(
            dao.allNotesIncludingDeleted().filter { it.path.startsWith("$old/") && it.deletedAt == null }.map {
                val p = swap(it.path)
                it.copy(path = p, folder = p.substringBeforeLast('/', ""), dailyDate = NotesIndex.dailyDate(p)?.toString(), updatedAt = now)
            },
        )
        val folders = dao.allFoldersIncludingDeleted()
        dao.upsertFolders(
            folders.filter { (it.path == old || it.path.startsWith("$old/")) && it.deletedAt == null }.map {
                val p = swap(it.path)
                it.copy(path = p, parent = p.substringBeforeLast('/', ""), name = p.substringAfterLast('/'), updatedAt = now)
            },
        )
    }

    // ------------------------------------------------------------------ daily note & links

    override suspend fun openDaily(weekdays: List<String>): String? {
        val today = game.clock().dayOf(time.nowMillis())
        val path = DailyTemplate.path(today)
        val existing = io { dao.noteByPath(path) }?.takeIf { it.deletedAt == null }
        if (existing != null) return existing.id
        return io {
            mutex.withLock {
                val fs = fs() ?: return@withLock null
                val now = time.nowMillis()
                fs.mkdirs(DailyTemplate.FOLDER)
                val st = fs.stat(path)
                val text = if (st != null) fs.read(path).orEmpty() else DailyTemplate.render(settings.settings.first().dailyTemplate, today, weekdays.getOrElse(today.dayOfWeek.value - 1) { today.dayOfWeek.name })
                val stamp = if (st != null) st.stamp() else runCatching { NoteStore(fs).save(path, text) }.getOrElse { return@withLock null }
                index(dao.noteByPath(path), path, text, stamp, now).id
            }
        }
    }

    /** Today's daily note vs the ledger (see [NotesIndex.daily]). Call under the mutex. */
    private suspend fun reconcileDaily() {
        val now = time.nowMillis()
        val today = game.clock().dayOf(now)
        val row = dao.noteByPath(DailyTemplate.path(today))?.takeIf { it.deletedAt == null }
        val text = row?.let { fs()?.read(it.path) }.orEmpty()
        val words = NotesIndex.userWords(text, settings.settings.first().dailyTemplate, today)
        val live = game.liveEvents("daily_note", today.toString()).filterIsInstance<DailyNoteWritten>().filter { it.day == today.toString() }
        when (val a = NotesIndex.daily(words, game.config.dailyNoteMinWords, live)) {
            NotesIndex.DailyAction.None -> Unit
            is NotesIndex.DailyAction.Record -> {
                val st = game.stamp(now)
                game.record(DailyNoteWritten(st.id, st.occurredAt, today.toString(), row!!.id, a.words))
            }
            is NotesIndex.DailyAction.Retract -> game.replace(a.eventIds, emptyList())
        }
    }

    override suspend fun resolveLink(target: String, createIn: String): String? {
        val t = target.removeSuffix(NoteNames.EXT).trim()
        val rows = io { dao.liveNotes() }
        rows.firstOrNull { it.path.removeSuffix(NoteNames.EXT).equals(t, ignoreCase = true) }?.let { return it.id }
        rows.firstOrNull { it.titleLower == t.substringAfterLast('/').lowercase() }?.let { return it.id }
        val folder = if (t.contains('/')) t.substringBeforeLast('/') else createIn
        return create(folder, t.substringAfterLast('/'))
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
}

private fun NoteEntity.summary() = NoteSummary(id, path, folder, title, snippet, words, fileModified, pinned, lastOpenedAt, dailyDate)
