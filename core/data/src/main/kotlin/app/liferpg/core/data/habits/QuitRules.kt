package app.liferpg.core.data.habits

import app.liferpg.game.CleanDayElapsed
import app.liferpg.game.GameClock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Counter split for "0 d 03 h 15 min" (+ seconds when the toggle is on). */
data class CleanDuration(val days: Long, val hours: Long, val minutes: Long, val seconds: Long) {
    companion object {
        fun of(millis: Long): CleanDuration {
            val s = (millis.coerceAtLeast(0)) / 1000
            return CleanDuration(s / 86_400, s % 86_400 / 3_600, s % 3_600 / 60, s % 60)
        }
    }
}

data class QuitStats(
    val currentMillis: Long,
    val bestMillis: Long,
    /** Mean of closed clean periods (or the current one if there is none yet). */
    val averageMillis: Long,
    /** Relapses that counted (QUIT: all slips; REDUCE: uses over the weekly allowance). */
    val relapseCount: Int,
    /** All logged uses (REDUCE) / slips (QUIT). */
    val occurrenceCount: Int,
    /** Closed clean periods, oldest first, for the chart. */
    val periods: List<Long>,
    val moneySavedMinor: Long?,
    /** REDUCE: uses logged in the current ISO week. */
    val usedThisWeek: Int,
    /** Start and end (epoch ms) of each closed period in [periods], same order. */
    val periodBounds: List<Pair<Long, Long>> = emptyList(),
    /** Start of the current clean period. */
    val currentStart: Long = 0,
)

/**
 * Negative-habit rules (spec §6 + §4.3). A clean *day* is a full game day (rollover to rollover)
 * that started after the counter started and had no logged slip/use. In REDUCE mode every use
 * resets the counter, but only uses over the weekly allowance are relapses for the engine.
 */
object QuitRules {

    /** Game day [day] runs from rollover(day − 1) to rollover(day). */
    fun dayStart(clock: GameClock, day: LocalDate): Long = clock.rolloverInstant(day.minusDays(1))

    /** When the clean counter last reset (latest slip/use at or before [atMillis], else the start). */
    fun lastResetAt(h: Habit, occurrences: List<RelapseRecord>, atMillis: Long): Long =
        occurrences.filter { it.occurredAt <= atMillis }.maxOfOrNull { it.occurredAt }?.let { maxOf(it, h.startedAt) } ?: h.startedAt

    /**
     * Clean-day count if [day] is a full clean day, else null. The count restarts the day after the
     * last slip (or after the start day, which is only counted if the counter started exactly at its
     * beginning).
     */
    fun cleanDayCount(h: Habit, day: LocalDate, occurrences: List<RelapseRecord>, clock: GameClock): Int? {
        if (h.kind != HabitKind.NEGATIVE || day.isBefore(h.startDay)) return null
        val start = dayStart(clock, day)
        val end = clock.rolloverInstant(day)
        if (h.startedAt > start) return null // counter started during this day
        if (occurrences.any { it.occurredAt in start until end }) return null
        val lastReset = occurrences.filter { it.occurredAt < start }.maxOfOrNull { it.occurredAt }
        val base: LocalDate = if (lastReset != null) {
            clock.dayOf(lastReset)
        } else {
            val s = clock.dayOf(h.startedAt)
            if (h.startedAt <= dayStart(clock, s)) s.minusDays(1) else s
        }
        val n = ChronoUnit.DAYS.between(base, day).toInt()
        return if (n >= 1) n else null
    }

    /** A full game day after the counter started, with no slip/use (no reward rules — used for money saved). */
    fun isFullCleanDay(h: Habit, day: LocalDate, occurrences: List<RelapseRecord>, clock: GameClock): Boolean {
        val start = dayStart(clock, day)
        val end = clock.rolloverInstant(day)
        return h.startedAt <= start && occurrences.none { it.occurredAt in start until end }
    }

    /** All CleanDayElapsed events that *should* exist for [from]..[to] (reconciliation after a backdated slip). */
    fun expectedCleanDays(
        h: Habit,
        occurrences: List<RelapseRecord>,
        from: LocalDate,
        to: LocalDate,
        clock: GameClock,
        newId: (Long) -> String,
    ): List<CleanDayElapsed> {
        val out = ArrayList<CleanDayElapsed>()
        var d = maxOf(from, h.startDay)
        while (!d.isAfter(to)) {
            cleanDayCount(h, d, occurrences, clock)?.let { n ->
                val t = clock.closingStamp(d)
                out += CleanDayElapsed(newId(t), t, d.toString(), h.id, h.name, h.stat, h.difficulty, n, stats = app.liferpg.game.eventStats(h.stat, h.stats))
            }
            d = d.plusDays(1)
        }
        return out
    }

    /** REDUCE: would a use at [atMillis] exceed the allowance of its ISO week? QUIT: always counts. */
    fun isOverAllowance(h: Habit, occurrences: List<RelapseRecord>, atMillis: Long, clock: GameClock): Boolean {
        if (h.quitMode == QuitMode.QUIT) return true
        val week = GameClock.weekId(clock.dayOf(atMillis))
        val used = occurrences.count { GameClock.weekId(it.day) == week }
        return used + 1 > h.allowedPerWeek
    }

    fun stats(h: Habit, occurrences: List<RelapseRecord>, nowMillis: Long, clock: GameClock): QuitStats {
        val times = occurrences.map { it.occurredAt }.filter { it >= h.startedAt }.sorted()
        val bounds = listOf(h.startedAt) + times
        val closed = bounds.zipWithNext { a, b -> b - a }
        val current = nowMillis - (times.lastOrNull() ?: h.startedAt)
        val today = clock.dayOf(nowMillis)
        // Money counts every full clean day since the counter started (a tracker started "3 days ago"
        // has saved 3 days), while XP rewards only start after the habit was created.
        val money = h.costPerDayMinor?.let { cost ->
            var days = 0L
            var d = clock.dayOf(h.startedAt)
            while (d.isBefore(today)) { if (isFullCleanDay(h, d, occurrences, clock)) days++; d = d.plusDays(1) }
            cost * days
        }
        val week = GameClock.weekId(today)
        return QuitStats(
            currentMillis = current.coerceAtLeast(0),
            bestMillis = (closed + current).maxOrNull()?.coerceAtLeast(0) ?: 0,
            averageMillis = if (closed.isEmpty()) current.coerceAtLeast(0) else closed.sum() / closed.size,
            relapseCount = occurrences.count { it.counts },
            occurrenceCount = occurrences.size,
            periods = closed,
            moneySavedMinor = money,
            usedThisWeek = occurrences.count { GameClock.weekId(it.day) == week },
            periodBounds = bounds.zipWithNext(),
            currentStart = times.lastOrNull() ?: h.startedAt,
        )
    }

    /** Ids of ledger clean-day events for [habitId] (from their JSON payload). */
    fun cleanDayEventIds(events: List<app.liferpg.game.GameEvent>, habitId: String): List<String> =
        events.filterIsInstance<CleanDayElapsed>().filter { it.habitId == habitId }.map { it.id }

}
