package app.liferpg.game

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Facts for the weekly note (spec § 2.5): computed from the effects of one closed ISO week, no
 * ledger event of its own (DECISIONS 0.7 phase B). Text is assembled by the UI from these numbers;
 * the advice line and the signature are copy keys.
 */
data class WeeklyNoteFacts(
    val monday: LocalDate,
    /** ISO week number. */
    val week: Int,
    val actions: Int,
    val activeDays: Int,
    val bestDay: LocalDate?,
    val bestDayActions: Int,
    /** Stat that gained least this week (null when nothing happened). */
    val weakestStat: Stat?,
    /** Days of the week without any XP for [weakestStat]. */
    val weakestStatIdleDays: Int,
    val xp: Long,
    val crits: Int,
    val comebacks: Int,
)

object WeeklyNote {
    /** Reasons that mean "the user did something". */
    val ACTION_REASONS = setOf(
        Reason.HABIT_COMPLETED, Reason.TASK_COMPLETED, Reason.SUBTASK_COMPLETED, Reason.NOTE_CREATED,
        Reason.DAILY_NOTE, Reason.FIRST_TRANSACTION, Reason.BUDGET_KEPT, Reason.SAVINGS_GOAL,
    )

    /** [effects] may contain more than the week; only Monday..Sunday of [anyDayInWeek] is used. */
    fun compose(effects: List<Effect>, anyDayInWeek: LocalDate): WeeklyNoteFacts {
        val monday = anyDayInWeek.with(DayOfWeek.MONDAY)
        val days = (0L..6L).map { monday.plusDays(it).toString() }
        val week = effects.filter { it.day in days }
        val actionsByDay = week.filter { it.kind == EffectKind.XP && it.reason in ACTION_REASONS }
            .groupBy { it.day }.mapValues { (_, l) -> l.distinctBy { it.eventId }.size }
        val best = actionsByDay.maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })
        val gains = week.filter { it.kind == EffectKind.STAT_XP && it.amount > 0 && it.stat != null }
        val byStat = Stat.entries.associateWith { s -> gains.filter { it.stat == s }.sumOf { it.amount } }
        val weakest = if (gains.isEmpty()) null else byStat.minWith(compareBy<Map.Entry<Stat, Long>> { it.value }.thenBy { it.key.ordinal }).key
        val idle = weakest?.let { s -> days.count { d -> gains.none { it.stat == s && it.day == d } } } ?: 0
        return WeeklyNoteFacts(
            monday = monday,
            week = monday.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR),
            actions = actionsByDay.values.sum(),
            activeDays = actionsByDay.size,
            bestDay = best?.key?.let(LocalDate::parse),
            bestDayActions = best?.value ?: 0,
            weakestStat = weakest,
            weakestStatIdleDays = idle,
            xp = week.filter { it.kind == EffectKind.XP }.sumOf { it.amount },
            crits = week.count { it.reason == Reason.CRITICAL_HIT },
            comebacks = week.count { it.reason == Reason.COMEBACK_COMPLETED && it.kind == EffectKind.NOTE },
        )
    }
}
