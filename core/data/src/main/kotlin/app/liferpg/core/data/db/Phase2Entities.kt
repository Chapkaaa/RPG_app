package app.liferpg.core.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import app.liferpg.core.data.common.SyncFields
import kotlinx.serialization.Serializable

/**
 * Phase 2 tables (habits, tasks, shared tags). Every row: UUID id + createdAt/updatedAt/deletedAt
 * (soft delete). Enums are stored by name; tag references are a JSON array of tag ids on the row
 * (no join table: tiny data, one row = one sync unit).
 */

@Serializable
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey override val id: String,
    val name: String,
    /** Design-token accent key, e.g. "primary", "secondary" (see TagColor). */
    val color: String,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "habits", indices = [Index("kind"), Index("deletedAt")])
data class HabitEntity(
    @PrimaryKey override val id: String,
    val name: String,
    val description: String = "",
    /** POSITIVE | NEGATIVE */
    val kind: String,
    val stat: String,
    /** All stats, comma-separated, when the habit counts for several (v8); "" = just [stat]. */
    @androidx.room.ColumnInfo(defaultValue = "") val stats: String = "",
    val difficulty: String,
    val icon: String,
    val color: String,
    /** JSON array of tag ids. */
    val tagIds: String = "[]",
    /** DAILY | WEEKDAYS | PER_WEEK | PER_MONTH | OPTIONAL (positive habits). */
    val schedule: String = "DAILY",
    /** Bit 0 = Monday … bit 6 = Sunday (WEEKDAYS schedule). */
    val weekdays: Int = 0b1111111,
    /** N for PER_WEEK / PER_MONTH. */
    val target: Int = 1,
    val strict: Boolean = true,
    /** Minutes after midnight; stored now, used by notifications in Phase 5. */
    val reminderMinutes: Int? = null,
    /** v6: ring even inside quiet hours (explicitly chosen by the user). */
    @androidx.room.ColumnInfo(defaultValue = "0")
    val reminderIgnoresQuiet: Boolean = false,
    /** QUIT | REDUCE (negative habits). */
    val quitMode: String = "QUIT",
    /** REDUCE: allowed occurrences per ISO week. */
    val allowedPerWeek: Int = 0,
    /** MINOR | MAJOR (negative habits). */
    val severity: String = "MINOR",
    /** Money saved per clean day, minor units (kopiyky/cents). */
    val costPerDayMinor: Long? = null,
    val currency: String = "UAH",
    /** Negative: when the clean counter started (before any relapse). Positive: creation time. */
    val startedAt: Long,
    /** First game day on which the habit is evaluated. */
    val startDay: String,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

/** One state per habit per game day: DONE | SKIPPED | FAILED ("not done" = no row). */
@Serializable
@Entity(tableName = "habit_entries", indices = [Index(value = ["habitId", "day"]), Index("day")])
data class HabitEntryEntity(
    @PrimaryKey override val id: String,
    val habitId: String,
    val day: String,
    val state: String,
    val occurredAt: Long,
    /** Ledger event this entry produced (retracted on undo). */
    val gameEventId: String? = null,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

/** A slip on a negative habit (or a counted use in reduce mode). */
@Serializable
@Entity(tableName = "habit_relapses", indices = [Index("habitId"), Index("occurredAt")])
data class RelapseEntity(
    @PrimaryKey override val id: String,
    val habitId: String,
    val occurredAt: Long,
    val day: String,
    val severity: String,
    val note: String? = null,
    /** Reduce mode: within this week's allowance → logged, no penalty, counter keeps running. */
    val withinAllowance: Boolean = false,
    val gameEventId: String? = null,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "task_lists")
data class TaskListEntity(
    @PrimaryKey override val id: String,
    val name: String,
    val color: String,
    val sortOrder: Int = 0,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "tasks", indices = [Index("listId"), Index("parentId"), Index("dueDay"), Index("status"), Index("deletedAt")])
data class TaskEntity(
    @PrimaryKey override val id: String,
    val listId: String,
    val parentId: String? = null,
    val title: String,
    val description: String = "",
    /** Game-day date `yyyy-MM-dd` or null. */
    val dueDay: String? = null,
    /** Optional due time, minutes after midnight (local). */
    val dueMinutes: Int? = null,
    /** LOW | NORMAL | HIGH | URGENT → difficulty TRIVIAL | EASY | MEDIUM | HARD. */
    val priority: String = "NORMAL",
    val stat: String = "DIS",
    /** All stats, comma-separated, when the task counts for several (v8); "" = just [stat]. */
    @androidx.room.ColumnInfo(defaultValue = "") val stats: String = "",
    val tagIds: String = "[]",
    /** TODO | DOING | DONE */
    val status: String = "TODO",
    val completedAt: Long? = null,
    val completedDay: String? = null,
    val gameEventId: String? = null,
    val sortOrder: Int = 0,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields
