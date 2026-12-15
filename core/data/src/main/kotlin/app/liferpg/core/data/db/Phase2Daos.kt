package app.liferpg.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM tags WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun allIncludingDeleted(): List<TagEntity>

    @Upsert suspend fun upsert(e: TagEntity)
    @Upsert suspend fun upsertAll(e: List<TagEntity>)
    @Query("DELETE FROM tags") suspend fun clear()
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE deletedAt IS NULL ORDER BY archived, sortOrder, createdAt")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE deletedAt IS NULL")
    suspend fun liveHabits(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun habit(id: String): HabitEntity?

    @Query("SELECT * FROM habit_entries WHERE deletedAt IS NULL AND day >= :fromDay ORDER BY day")
    fun observeEntriesFrom(fromDay: String): Flow<List<HabitEntryEntity>>

    @Query("SELECT * FROM habit_entries WHERE deletedAt IS NULL AND habitId = :habitId ORDER BY day")
    fun observeEntries(habitId: String): Flow<List<HabitEntryEntity>>

    @Query("SELECT * FROM habit_entries WHERE deletedAt IS NULL AND habitId = :habitId ORDER BY day")
    suspend fun entries(habitId: String): List<HabitEntryEntity>

    @Query("SELECT * FROM habit_entries WHERE deletedAt IS NULL AND day >= :fromDay AND day <= :toDay")
    suspend fun entriesBetween(fromDay: String, toDay: String): List<HabitEntryEntity>

    @Query("SELECT * FROM habit_entries WHERE deletedAt IS NULL AND habitId = :habitId AND day = :day")
    suspend fun entry(habitId: String, day: String): HabitEntryEntity?

    @Query("SELECT * FROM habit_relapses WHERE deletedAt IS NULL ORDER BY occurredAt")
    fun observeRelapses(): Flow<List<RelapseEntity>>

    @Query("SELECT * FROM habit_relapses WHERE deletedAt IS NULL AND habitId = :habitId ORDER BY occurredAt")
    suspend fun relapses(habitId: String): List<RelapseEntity>

    @Query("SELECT * FROM habit_relapses WHERE id = :id")
    suspend fun relapse(id: String): RelapseEntity?

    @Upsert suspend fun upsertHabit(e: HabitEntity)
    @Upsert suspend fun upsertEntry(e: HabitEntryEntity)
    @Upsert suspend fun upsertRelapse(e: RelapseEntity)

    @Query("SELECT * FROM habits") suspend fun allHabitsIncludingDeleted(): List<HabitEntity>
    @Query("SELECT * FROM habit_entries") suspend fun allEntriesIncludingDeleted(): List<HabitEntryEntity>
    @Query("SELECT * FROM habit_relapses") suspend fun allRelapsesIncludingDeleted(): List<RelapseEntity>
    @Upsert suspend fun upsertHabits(e: List<HabitEntity>)
    @Upsert suspend fun upsertEntries(e: List<HabitEntryEntity>)
    @Upsert suspend fun upsertRelapses(e: List<RelapseEntity>)
    @Query("DELETE FROM habits") suspend fun clearHabits()
    @Query("DELETE FROM habit_entries") suspend fun clearEntries()
    @Query("DELETE FROM habit_relapses") suspend fun clearRelapses()

    @Transaction
    suspend fun replaceAll(h: List<HabitEntity>, e: List<HabitEntryEntity>, r: List<RelapseEntity>) {
        clearHabits(); clearEntries(); clearRelapses()
        upsertHabits(h); e.chunked(500).forEach { upsertEntries(it) }; r.chunked(500).forEach { upsertRelapses(it) }
    }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE deletedAt IS NULL")
    suspend fun liveTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: String): TaskEntity?

    @Query("SELECT * FROM task_lists WHERE deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeLists(): Flow<List<TaskListEntity>>

    @Query("SELECT * FROM task_lists WHERE id = :id")
    suspend fun list(id: String): TaskListEntity?

    @Upsert suspend fun upsertTask(e: TaskEntity)
    @Upsert suspend fun upsertTasks(e: List<TaskEntity>)
    @Upsert suspend fun upsertList(e: TaskListEntity)

    @Query("SELECT * FROM tasks") suspend fun allTasksIncludingDeleted(): List<TaskEntity>
    @Query("SELECT * FROM task_lists") suspend fun allListsIncludingDeleted(): List<TaskListEntity>
    @Upsert suspend fun upsertLists(e: List<TaskListEntity>)
    @Query("DELETE FROM tasks") suspend fun clearTasks()
    @Query("DELETE FROM task_lists") suspend fun clearLists()

    @Transaction
    suspend fun replaceAll(lists: List<TaskListEntity>, tasks: List<TaskEntity>) {
        clearTasks(); clearLists(); upsertLists(lists); tasks.chunked(500).forEach { upsertTasks(it) }
    }
}
