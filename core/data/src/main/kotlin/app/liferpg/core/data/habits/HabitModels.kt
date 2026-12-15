package app.liferpg.core.data.habits

import app.liferpg.game.Difficulty
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat
import java.time.DayOfWeek
import java.time.LocalDate

enum class HabitKind { POSITIVE, NEGATIVE }

/** Positive-habit schedules (spec §6). DAILY/WEEKDAYS close every scheduled day; PER_* are flexible. */
enum class ScheduleType { DAILY, WEEKDAYS, PER_WEEK, PER_MONTH, OPTIONAL }

/** Logged state of a game day ("not done" has no entry). */
enum class DayState { DONE, SKIPPED, FAILED }

/** Negative habits: QUIT = target 0; REDUCE = up to N per ISO week, more counts as a relapse. */
enum class QuitMode { QUIT, REDUCE }

data class Habit(
    val id: String,
    val name: String,
    val description: String = "",
    val kind: HabitKind,
    /** Primary stat (first of [stats]). */
    val stat: Stat,
    val difficulty: Difficulty,
    /** Every stat the habit counts for, XP split equally; empty = just [stat]. */
    val stats: List<Stat> = emptyList(),
    val icon: String = "habits",
    val color: String = "primary",
    val tagIds: List<String> = emptyList(),
    val schedule: ScheduleType = ScheduleType.DAILY,
    val weekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val target: Int = 1,
    val strict: Boolean = true,
    val reminderMinutes: Int? = null,
    /** The user explicitly wants this reminder even inside quiet hours. */
    val reminderIgnoresQuiet: Boolean = false,
    val quitMode: QuitMode = QuitMode.QUIT,
    val allowedPerWeek: Int = 0,
    val severity: RelapseSeverity = RelapseSeverity.MINOR,
    val costPerDayMinor: Long? = null,
    val currency: String = "UAH",
    /** Negative: clean counter start. Positive: creation time. */
    val startedAt: Long,
    /** First evaluated game day. */
    val startDay: LocalDate,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = startedAt,
    val updatedAt: Long = startedAt,
) {
    val allStats: List<Stat> get() = app.liferpg.game.statsOf(stat, stats)
    val isFlexible: Boolean get() = schedule == ScheduleType.PER_WEEK || schedule == ScheduleType.PER_MONTH
}

data class HabitEntry(
    val id: String,
    val habitId: String,
    val day: LocalDate,
    val state: DayState,
    val occurredAt: Long,
    val gameEventId: String? = null,
)

/** A slip (QUIT) or a logged use (REDUCE). [counts] = it was a relapse for the engine. */
data class RelapseRecord(
    val id: String,
    val habitId: String,
    val occurredAt: Long,
    val day: LocalDate,
    val severity: RelapseSeverity,
    val note: String? = null,
    val withinAllowance: Boolean = false,
    val gameEventId: String? = null,
) {
    val counts: Boolean get() = !withinAllowance
}

enum class StreakUnit { DAYS, WEEKS, MONTHS }

data class StreakInfo(val current: Int, val best: Int, val unit: StreakUnit)

/** Calendar heatmap cell (colour is never the only signal: UI adds legend/underline). */
enum class Cell { DONE, SKIPPED, FAILED, MISSED, OPEN, OFF }
