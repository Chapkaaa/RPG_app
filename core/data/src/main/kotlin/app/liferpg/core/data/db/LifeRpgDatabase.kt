package app.liferpg.core.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Single Room database for all non-note data. Schema JSON is exported to core/data/schemas
 * so every future version ships an explicit, tested migration (no destructive fallback).
 */
@Database(
    entities = [
        AppMetaEntity::class, GameEventEntity::class, GameEffectEntity::class,
        TagEntity::class, HabitEntity::class, HabitEntryEntity::class, RelapseEntity::class,
        TaskListEntity::class, TaskEntity::class,
        FinAccountEntity::class, FinCategoryEntity::class, FinBudgetEntity::class, FinTransactionEntity::class, FinGoalEntity::class,
        NoteEntity::class, NoteFolderEntity::class, NoteTagEntity::class, NoteLinkEntity::class, NoteFtsEntity::class,
        WardrobeItemEntity::class, WardrobeOwnedEntity::class, WardrobeEquippedEntity::class,
    ],
    version = 8,
    exportSchema = true,
    autoMigrations = [
        // v2: game ledger + derived effects (Phase 1). Additive only → safe auto-migration.
        AutoMigration(from = 1, to = 2),
        // v3: tags, habits (+ day entries, relapses), task lists, tasks (Phase 2). Additive only.
        AutoMigration(from = 2, to = 3),
        // v4: finance accounts, categories, budgets, transactions, savings goals (Phase 3). Additive only.
        AutoMigration(from = 3, to = 4),
        // v5: notes index (notes, folders, tags, links, FTS) — a cache of the .md files (Phase 4). Additive only.
        AutoMigration(from = 4, to = 5),
        // v6: habits.reminderIgnoresQuiet (Phase 5 quiet hours). Added column with a default.
        AutoMigration(from = 5, to = 6),
        // v7: wardrobe catalogue, owned items, equipped slots (Phase 6). Additive only.
        AutoMigration(from = 6, to = 7),
        // v8: habits.stats, tasks.stats — several stats per habit / task (0.6.1). Added columns with a default.
        AutoMigration(from = 7, to = 8),
    ],
)
abstract class LifeRpgDatabase : RoomDatabase() {
    abstract fun appMetaDao(): AppMetaDao
    abstract fun gameLedgerDao(): GameLedgerDao
    abstract fun tagDao(): TagDao
    abstract fun habitDao(): HabitDao
    abstract fun taskDao(): TaskDao
    abstract fun financeDao(): FinanceDao
    abstract fun notesDao(): NotesDao
    abstract fun wardrobeDao(): WardrobeDao

    companion object {
        const val NAME = "liferpg.db"
    }
}
