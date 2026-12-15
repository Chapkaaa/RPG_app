package app.liferpg.game

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Input to the engine. Feature modules append events; the engine turns them into [Effect]s.
 * Events are immutable and append-only. [day] is the *game day* (local date shifted by the
 * rollover hour, ISO `yyyy-MM-dd`) so late-night activity counts for "today".
 *
 * Ordering is by [EventKey]: (occurredAt, priority, id). Rollover-generated events are stamped
 * one millisecond before the rollover instant, and [DayRollover] sorts last among equals.
 */
@Serializable
sealed interface GameEvent {
    val id: String
    val occurredAt: Long
    val day: String

    /** Within the same millisecond, higher runs later. */
    val priority: Int get() = 0
}

/** Events produced by the user doing something positive (they also count for HP recovery). */
sealed interface PositiveAction : GameEvent

@Serializable @SerialName("habit_completed")
data class HabitCompleted(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val habitId: String,
    val habitName: String,
    val stat: Stat,
    val difficulty: Difficulty,
    /** Consecutive completed periods including this one (1 = first / streak restarted). */
    val streak: Int,
    /** Every stat this counts for (XP split equally); empty = just [stat] (events before 0.6.1). */
    val stats: List<Stat> = emptyList(),
) : PositiveAction

/** A scheduled strict habit's period ended without completion, or the user tapped "I messed up". */
@Serializable @SerialName("habit_missed")
data class HabitMissed(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val habitId: String,
    val habitName: String,
    val stat: Stat,
    val difficulty: Difficulty,
    /** true = explicit "I messed up"; false = period closed without completion. */
    val explicit: Boolean = false,
    /** Every stat this counts for (XP split equally); empty = just [stat] (events before 0.6.1). */
    val stats: List<Stat> = emptyList(),
) : GameEvent

/** Rest day: no effect, kept for history. */
@Serializable @SerialName("habit_skipped")
data class HabitSkipped(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val habitId: String,
    val habitName: String,
) : GameEvent

@Serializable @SerialName("relapse")
data class Relapse(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val habitId: String,
    val habitName: String,
    val stat: Stat = Stat.WIL,
    val difficulty: Difficulty,
    val severity: RelapseSeverity,
    val note: String? = null,
    /** Every stat this counts for (XP split equally); empty = just [stat] (events before 0.6.1). */
    val stats: List<Stat> = emptyList(),
) : GameEvent

/** A full clean day on a negative habit, emitted at rollover. [cleanDays] counts this day. */
@Serializable @SerialName("clean_day")
data class CleanDayElapsed(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val habitId: String,
    val habitName: String,
    val stat: Stat = Stat.WIL,
    val difficulty: Difficulty,
    val cleanDays: Int,
    /** Every stat this counts for (XP split equally); empty = just [stat] (events before 0.6.1). */
    val stats: List<Stat> = emptyList(),
) : GameEvent

@Serializable @SerialName("task_completed")
data class TaskCompleted(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val taskId: String,
    val title: String,
    val stat: Stat,
    val difficulty: Difficulty,
    val overdue: Boolean = false,
    /** Parent task completed with every subtask done: +20 %. */
    val allSubtasksDone: Boolean = false,
    /** Every stat this counts for (XP split equally); empty = just [stat] (events before 0.6.1). */
    val stats: List<Stat> = emptyList(),
) : PositiveAction

@Serializable @SerialName("subtask_completed")
data class SubtaskCompleted(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val taskId: String,
    val title: String,
    val stat: Stat,
    val difficulty: Difficulty,
    val overdue: Boolean = false,
    /** A subtask with its own children, completed after all of them: +20 % like a parent task. */
    val allSubtasksDone: Boolean = false,
    /** Every stat this counts for (XP split equally); empty = just [stat] (events before 0.6.1). */
    val stats: List<Stat> = emptyList(),
) : PositiveAction

@Serializable @SerialName("note_created")
data class NoteCreated(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val noteId: String,
    val title: String,
) : PositiveAction

@Serializable @SerialName("daily_note")
data class DailyNoteWritten(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val noteId: String,
    val words: Int,
) : PositiveAction

@Serializable @SerialName("transaction_logged")
data class TransactionLogged(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val transactionId: String,
) : PositiveAction

@Serializable @SerialName("budget_kept")
data class BudgetKept(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val categoryId: String,
    val categoryName: String,
    /** `yyyy-MM` of the closed month. */
    val month: String,
) : PositiveAction

/** Not in the spec's event list but required by §4.2 ("hitting a savings goal +100 WLT"). */
@Serializable @SerialName("savings_goal")
data class SavingsGoalReached(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val goalId: String,
    val goalName: String,
) : PositiveAction

/**
 * Closes [day]. Emitted once per game day by the rollover job (with catch-up for missed days).
 * [allHabitsDone] comes from the habits module (null = unknown / no habits yet).
 */
@Serializable @SerialName("day_rollover")
data class DayRollover(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val allHabitsDone: Boolean? = null,
) : GameEvent {
    override val priority: Int get() = 9
}

@Serializable @SerialName("achievement")
data class AchievementUnlocked(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val achievementId: String,
    val xp: Long,
    val credits: Long,
) : GameEvent

@Serializable @SerialName("item_purchased")
data class ItemPurchased(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val itemId: String,
    val price: Long,
    /** Claimed with a wardrobe voucher of this rarity instead of credits (Neon City chests). */
    val voucher: Rarity? = null,
) : GameEvent

/** Vacation mode: no penalties and no decay on days in [from]..[to] (inclusive, game days). */
@Serializable @SerialName("vacation")
data class VacationScheduled(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val from: String,
    val to: String,
) : GameEvent

/** Removes a previously scheduled vacation range (exact match); days already closed keep their history. */
@Serializable @SerialName("vacation_cancelled")
data class VacationCancelled(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val from: String,
    val to: String,
) : GameEvent

/** Manually spend this week's rest token on an already-penalised miss (refunds that penalty). */
@Serializable @SerialName("rest_token_applied")
data class RestTokenApplied(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val targetEventId: String,
) : GameEvent

/** Total order of the ledger. */
@Serializable
data class EventKey(val occurredAt: Long, val priority: Int, val id: String) : Comparable<EventKey> {
    override fun compareTo(other: EventKey): Int =
        compareValuesBy(this, other, EventKey::occurredAt, EventKey::priority, EventKey::id)
}

val GameEvent.key: EventKey get() = EventKey(occurredAt, priority, id)

/** The stats an event counts for: [list] when given, else the single [primary] one (older events). */
fun statsOf(primary: Stat, list: List<Stat>): List<Stat> = list.ifEmpty { listOf(primary) }.distinct()

/** [total] split into [n] near-equal shares; the remainder goes to the first share(s). Sum == total. */
fun splitEvenly(total: Long, n: Int): List<Long> {
    if (n <= 1) return listOf(total)
    val base = total / n
    val rest = total - base * n
    return List(n) { i -> base + if (i < rest) 1 else 0 }
}

/** Value for an event's `stats` field: the list only when there are several (single-stat events stay as before). */
fun eventStats(primary: Stat, list: List<Stat>): List<Stat> = statsOf(primary, list).takeIf { it.size > 1 }.orEmpty()
