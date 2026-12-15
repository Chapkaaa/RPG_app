package app.liferpg.core.data.backup

import app.liferpg.core.data.db.HabitDao
import app.liferpg.core.data.db.HabitEntity
import app.liferpg.core.data.db.HabitEntryEntity
import app.liferpg.core.data.db.RelapseEntity
import app.liferpg.core.data.db.TagDao
import app.liferpg.core.data.db.TagEntity
import app.liferpg.core.data.db.TaskDao
import app.liferpg.core.data.db.TaskEntity
import app.liferpg.core.data.db.TaskListEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import javax.inject.Inject

/** Rows incl. soft-deleted ones, so a restore is a faithful copy (and sync-ready). */
class TagsBackupContributor @Inject constructor(private val dao: TagDao) : BackupContributor {
    override val key = "tags"
    private val ser = ListSerializer(TagEntity.serializer())
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(ser, dao.allIncludingDeleted())
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        dao.clear()
        dao.upsertAll(BackupJson.decodeFromJsonElement(ser, data))
    }
}

@Serializable
data class HabitsSection(
    val habits: List<HabitEntity> = emptyList(),
    val entries: List<HabitEntryEntity> = emptyList(),
    val relapses: List<RelapseEntity> = emptyList(),
)

class HabitsBackupContributor @Inject constructor(private val dao: HabitDao) : BackupContributor {
    override val key = "habits"
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(
        HabitsSection.serializer(),
        HabitsSection(dao.allHabitsIncludingDeleted(), dao.allEntriesIncludingDeleted(), dao.allRelapsesIncludingDeleted()),
    )
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        val s = BackupJson.decodeFromJsonElement(HabitsSection.serializer(), data)
        dao.replaceAll(s.habits, s.entries, s.relapses)
    }
}

@Serializable
data class TasksSection(val lists: List<TaskListEntity> = emptyList(), val tasks: List<TaskEntity> = emptyList())

class TasksBackupContributor @Inject constructor(private val dao: TaskDao) : BackupContributor {
    override val key = "tasks"
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(
        TasksSection.serializer(), TasksSection(dao.allListsIncludingDeleted(), dao.allTasksIncludingDeleted()),
    )
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        val s = BackupJson.decodeFromJsonElement(TasksSection.serializer(), data)
        dao.replaceAll(s.lists, s.tasks)
    }
}

@Serializable
data class FinanceSection(
    val accounts: List<app.liferpg.core.data.db.FinAccountEntity> = emptyList(),
    val categories: List<app.liferpg.core.data.db.FinCategoryEntity> = emptyList(),
    val budgets: List<app.liferpg.core.data.db.FinBudgetEntity> = emptyList(),
    val transactions: List<app.liferpg.core.data.db.FinTransactionEntity> = emptyList(),
    val goals: List<app.liferpg.core.data.db.FinGoalEntity> = emptyList(),
)

/** Phase 3: accounts, categories, budgets, transactions and savings goals (rates live in settings). */
class FinanceBackupContributor @Inject constructor(private val dao: app.liferpg.core.data.db.FinanceDao) : BackupContributor {
    override val key = "finance"
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(
        FinanceSection.serializer(),
        FinanceSection(
            dao.allAccountsIncludingDeleted(), dao.allCategoriesIncludingDeleted(), dao.allBudgetsIncludingDeleted(),
            dao.allTransactionsIncludingDeleted(), dao.allGoalsIncludingDeleted(),
        ),
    )
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        val s = BackupJson.decodeFromJsonElement(FinanceSection.serializer(), data)
        dao.replaceAll(s.accounts, s.categories, s.budgets, s.transactions, s.goals)
    }
}

@Serializable
data class NotesSection(
    /** Index rows: path, title, pin, last opened … (the note text stays in the .md files). */
    val notes: List<app.liferpg.core.data.db.NoteEntity> = emptyList(),
    val folders: List<app.liferpg.core.data.db.NoteFolderEntity> = emptyList(),
)

/**
 * Phase 4: notes are files in the user's folder (Obsidian vault), not Room data. The backup keeps
 * only the index metadata — paths, pins, last opened — never the text. On import, pins and
 * last-opened are re-applied by path to the notes that exist in the current folder; the index
 * itself is rebuilt from the files on the next scan.
 */
class NotesBackupContributor @Inject constructor(private val dao: app.liferpg.core.data.db.NotesDao) : BackupContributor {
    override val key = "notes"
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(
        NotesSection.serializer(),
        NotesSection(dao.allNotesIncludingDeleted().filter { it.deletedAt == null }, dao.allFoldersIncludingDeleted().filter { it.deletedAt == null }),
    )
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        val s = BackupJson.decodeFromJsonElement(NotesSection.serializer(), data)
        val byPath = s.notes.associateBy { it.path }
        val current = dao.allNotesIncludingDeleted()
        dao.upsertNotes(current.mapNotNull { n -> byPath[n.path]?.let { b -> n.copy(pinned = b.pinned, lastOpenedAt = b.lastOpenedAt ?: n.lastOpenedAt) } })
    }
}

@Serializable
data class WardrobeSection(
    val owned: List<app.liferpg.core.data.db.WardrobeOwnedEntity> = emptyList(),
    val equipped: List<app.liferpg.core.data.db.WardrobeEquippedEntity> = emptyList(),
)

/**
 * Phase 6: what the player owns and wears (the catalogue is app data, re-seeded from assets).
 * Achievements are not stored separately: the engine derives them from the ledger, which is its
 * own backup section, so they come back with it.
 */
class WardrobeBackupContributor @Inject constructor(private val dao: app.liferpg.core.data.db.WardrobeDao) : BackupContributor {
    override val key = "wardrobe"
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(
        WardrobeSection.serializer(), WardrobeSection(dao.allOwnedIncludingDeleted(), dao.equipped()),
    )
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        val s = BackupJson.decodeFromJsonElement(WardrobeSection.serializer(), data)
        dao.replaceUserData(s.owned, s.equipped)
    }
}
