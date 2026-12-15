package app.liferpg.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.liferpg.core.data.common.SyncFields
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * Phase 4: the notes **index**. The `.md` files in the picked folder are the source of truth;
 * these tables are a cache rebuilt from them (incrementally, by modified time + size).
 *
 * Graph-ready (Phase 7): `note_links` keeps every outgoing link of a note with its raw target
 * (lower-cased for matching by title or path), `note_tags` every tag. A graph is a join of
 * notes ⨝ links (and tags as extra nodes); no migration needed.
 */

@Serializable
@Entity(tableName = "notes", indices = [Index(value = ["path"], unique = true), Index("folder"), Index("titleLower"), Index("deletedAt")])
data class NoteEntity(
    @PrimaryKey override val id: String,
    /** Relative path in the notes folder, e.g. `Daily/2026-11-18.md`. */
    val path: String,
    /** Parent folder path (`""` = root). */
    val folder: String,
    /** Title = file name without `.md`. */
    val title: String,
    val titleLower: String,
    val snippet: String = "",
    val words: Int = 0,
    /** File's last-modified time and size when indexed (detects external edits). */
    val fileModified: Long = 0,
    val fileSize: Long = 0,
    /** `yyyy-MM-dd` for daily notes (`Daily/yyyy-MM-dd.md`). */
    val dailyDate: String? = null,
    /** App state kept in the index (not in the file): survives rescans while the path is the same. */
    val pinned: Boolean = false,
    val lastOpenedAt: Long? = null,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "note_folders", indices = [Index(value = ["path"], unique = true), Index("deletedAt")])
data class NoteFolderEntity(
    @PrimaryKey override val id: String,
    val path: String,
    val parent: String,
    val name: String,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "note_tags", indices = [Index("noteId"), Index("tagLower")])
data class NoteTagEntity(
    @PrimaryKey override val id: String,
    val noteId: String,
    val tag: String,
    val tagLower: String,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "note_links", indices = [Index("sourceId"), Index("targetLower")])
data class NoteLinkEntity(
    @PrimaryKey override val id: String,
    val sourceId: String,
    /** Raw `[[target]]` (title or path, without `.md`). */
    val target: String,
    val targetLower: String,
    val alias: String? = null,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

/** Full-text search over title + body (unicode61: case-folds Cyrillic too). Derived, not synced. */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, notIndexed = ["noteId"])
@Entity(tableName = "notes_fts")
data class NoteFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Int? = null,
    val noteId: String,
    val title: String,
    val body: String,
)

data class TagCount(val tag: String, val count: Int)

@Dao
interface NotesDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY titleLower")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM note_folders WHERE deletedAt IS NULL ORDER BY path")
    fun observeFolders(): Flow<List<NoteFolderEntity>>

    @Query("SELECT * FROM notes") suspend fun allNotesIncludingDeleted(): List<NoteEntity>
    @Query("SELECT * FROM note_folders") suspend fun allFoldersIncludingDeleted(): List<NoteFolderEntity>
    @Query("SELECT * FROM notes WHERE id = :id") suspend fun note(id: String): NoteEntity?
    @Query("SELECT * FROM notes WHERE path = :path") suspend fun noteByPath(path: String): NoteEntity?
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL") suspend fun liveNotes(): List<NoteEntity>

    @Upsert suspend fun upsertNote(e: NoteEntity)
    @Upsert suspend fun upsertNotes(e: List<NoteEntity>)
    @Upsert suspend fun upsertFolders(e: List<NoteFolderEntity>)

    @Query("SELECT tag, COUNT(DISTINCT noteId) AS count FROM note_tags t WHERE EXISTS (SELECT 1 FROM notes n WHERE n.id = t.noteId AND n.deletedAt IS NULL) GROUP BY tagLower ORDER BY tagLower")
    fun observeTags(): Flow<List<TagCount>>

    @Query("SELECT * FROM note_tags") fun observeAllTags(): Flow<List<NoteTagEntity>>
    @Query("SELECT * FROM note_links") fun observeAllLinks(): Flow<List<NoteLinkEntity>>
    @Query("SELECT * FROM note_links WHERE sourceId = :noteId") suspend fun linksFrom(noteId: String): List<NoteLinkEntity>

    @Query("DELETE FROM note_tags WHERE noteId = :noteId") suspend fun clearTags(noteId: String)
    @Query("DELETE FROM note_links WHERE sourceId = :noteId") suspend fun clearLinks(noteId: String)
    @Upsert suspend fun insertTags(e: List<NoteTagEntity>)
    @Upsert suspend fun insertLinks(e: List<NoteLinkEntity>)

    @Query("DELETE FROM notes_fts WHERE noteId = :noteId") suspend fun clearFts(noteId: String)
    @androidx.room.Insert suspend fun insertFts(e: NoteFtsEntity)

    @Query("SELECT noteId FROM notes_fts WHERE notes_fts MATCH :query LIMIT 200")
    suspend fun search(query: String): List<String>

    /** Replaces everything derived from one note's text in one transaction. */
    @Transaction
    suspend fun reindex(note: NoteEntity, tags: List<NoteTagEntity>, links: List<NoteLinkEntity>, body: String) {
        upsertNote(note)
        clearTags(note.id); insertTags(tags)
        clearLinks(note.id); insertLinks(links)
        clearFts(note.id)
        if (note.deletedAt == null) insertFts(NoteFtsEntity(noteId = note.id, title = note.title, body = body))
    }

    @Query("DELETE FROM notes WHERE id = :id") suspend fun deleteNoteRow(id: String)

    /** Drops a stale (deleted) index row whose path is about to be reused. */
    @Transaction
    suspend fun forget(id: String) { deleteNoteRow(id); clearTags(id); clearLinks(id); clearFts(id) }

    @Query("DELETE FROM notes") suspend fun clearNotes()
    @Query("DELETE FROM note_folders") suspend fun clearFolders()
    @Query("DELETE FROM note_tags") suspend fun clearAllTags()
    @Query("DELETE FROM note_links") suspend fun clearAllLinks()
    @Query("DELETE FROM notes_fts") suspend fun clearAllFts()

    @Transaction
    suspend fun clearIndex() { clearNotes(); clearFolders(); clearAllTags(); clearAllLinks(); clearAllFts() }
}
