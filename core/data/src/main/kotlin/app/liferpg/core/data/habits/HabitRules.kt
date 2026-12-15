package app.liferpg.core.data.habits

import app.liferpg.game.EconomyConfig
import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import app.liferpg.game.HabitMissed
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** A habit's evaluation window: one day (daily/weekdays), an ISO week or a calendar month. */
data class Period(val start: LocalDate, val end: LocalDate) {
    val days: Long get() = ChronoUnit.DAYS.between(start, end) + 1
    operator fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)
}

/**
 * Pure positive-habit rules (spec §6 + §4.3). No Android, no I/O: everything is a function of
 * the habit definition, its day entries and the day being looked at.
 */
object HabitRules {

    fun isScheduled(h: Habit, day: LocalDate): Boolean = when (h.schedule) {
        ScheduleType.DAILY -> true
        ScheduleType.WEEKDAYS -> day.dayOfWeek in h.weekdays
        else -> false
    }

    fun periodOf(h: Habit, day: LocalDate): Period = when (h.schedule) {
        ScheduleType.PER_WEEK -> Period(day.with(DayOfWeek.MONDAY), day.with(DayOfWeek.SUNDAY))
        ScheduleType.PER_MONTH -> Period(day.withDayOfMonth(1), day.with(TemporalAdjusters.lastDayOfMonth()))
        else -> Period(day, day)
    }

    /** Does a period of [h] end with game day [day]? (That is when a miss can be judged.) */
    fun closesOn(h: Habit, day: LocalDate): Boolean = when (h.schedule) {
        ScheduleType.DAILY -> true
        ScheduleType.WEEKDAYS -> isScheduled(h, day)
        ScheduleType.PER_WEEK -> day.dayOfWeek == DayOfWeek.SUNDAY
        ScheduleType.PER_MONTH -> day == day.with(TemporalAdjusters.lastDayOfMonth())
        ScheduleType.OPTIONAL -> false
    }

    /** Target for the period, prorated when the habit started inside it (ceil). */
    fun requiredIn(h: Habit, p: Period): Int {
        if (!h.isFlexible) return if (h.startDay.isAfter(p.end)) 0 else 1
        val activeStart = maxOf(p.start, h.startDay)
        if (activeStart.isAfter(p.end)) return 0
        val active = ChronoUnit.DAYS.between(activeStart, p.end) + 1
        return ((h.target * active + p.days - 1) / p.days).toInt()
    }

    /** Done + skipped (rest days excuse an occurrence) within the active part of the period. */
    fun countIn(h: Habit, p: Period, entries: Map<LocalDate, HabitEntry>): Int =
        entries.values.count { it.day in p && !it.day.isBefore(h.startDay) && (it.state == DayState.DONE || it.state == DayState.SKIPPED) }

    fun periodMet(h: Habit, p: Period, entries: Map<LocalDate, HabitEntry>): Boolean = countIn(h, p, entries) >= requiredIn(h, p)

    /**
     * Engine events for closing game day [day] (spec §4.3): a strict scheduled habit with nothing
     * logged is missed; a strict flexible habit is missed once when its week/month closes below
     * target. Explicit "I messed up" was already sent when logged; skips and optional habits never
     * miss. Grace period, vacation and the rest token are applied by the engine.
     */
    fun closeDay(
        h: Habit,
        day: LocalDate,
        entries: Map<LocalDate, HabitEntry>,
        clock: GameClock,
        newId: (Long) -> String,
    ): List<GameEvent> {
        if (h.kind != HabitKind.POSITIVE || h.archived || day.isBefore(h.startDay) || !h.strict) return emptyList()
        if (!closesOn(h, day)) return emptyList()
        val stamp = clock.closingStamp(day)
        val missed = if (h.isFlexible) {
            val p = periodOf(h, day)
            requiredIn(h, p) > 0 && !periodMet(h, p, entries)
        } else {
            // the creation day is a free start: a habit added late in the evening is not "missed" that night
            entries[day] == null && day != h.startDay
        }
        return if (missed) listOf(HabitMissed(newId(stamp), stamp, day.toString(), h.id, h.name, h.stat, h.difficulty, stats = app.liferpg.game.eventStats(h.stat, h.stats))) else emptyList()
    }

    /** "All habits done" for On fire: every strict-or-not daily/weekday habit scheduled that day done or skipped. */
    fun allDone(habits: List<Habit>, day: LocalDate, entriesOf: (String) -> Map<LocalDate, HabitEntry>): Boolean? {
        val due = habits.filter {
            it.kind == HabitKind.POSITIVE && !it.archived && !day.isBefore(it.startDay) && isScheduled(it, day)
        }
        if (due.isEmpty()) return null
        return due.all { h -> entriesOf(h.id)[day]?.state.let { it == DayState.DONE || it == DayState.SKIPPED } }
    }

    // ------------------------------------------------------------------ streaks & stats

    /** "Don't miss twice" (Neon City § 7.1): the number lives in EconomyConfig, like every game rule. */
    private val PRESERVE_FIRST_MISS = EconomyConfig().comeback.missTwicePreservesStreak

    /**
     * [preserveFirstMiss]: a single missed period right after a done one pauses the streak (a
     * "crack") instead of resetting it; the second miss in a row resets it.
     */
    fun streaks(h: Habit, entries: Map<LocalDate, HabitEntry>, today: LocalDate, preserveFirstMiss: Boolean = PRESERVE_FIRST_MISS): StreakInfo = when (h.schedule) {
        ScheduleType.PER_WEEK -> periodStreak(h, entries, today, StreakUnit.WEEKS, preserveFirstMiss) { it.plusWeeks(1) }
        ScheduleType.PER_MONTH -> periodStreak(h, entries, today, StreakUnit.MONTHS, preserveFirstMiss) { it.plusMonths(1) }
        else -> dayStreak(h, entries, today, preserveFirstMiss)
    }

    /** Streak bookkeeping shared by daily and period streaks. */
    private class Run(private val preserveFirstMiss: Boolean) {
        var run = 0
        var best = 0
        private var misses = 0
        fun done() { run++; misses = 0; best = maxOf(best, run) }
        fun missed() {
            misses++
            if (!(preserveFirstMiss && misses == 1 && run > 0)) run = 0
        }
    }

    private fun dayStreak(h: Habit, entries: Map<LocalDate, HabitEntry>, today: LocalDate, preserveFirstMiss: Boolean): StreakInfo {
        val r = Run(preserveFirstMiss)
        var d = h.startDay
        while (!d.isAfter(today)) {
            val counts = h.schedule == ScheduleType.OPTIONAL || isScheduled(h, d)
            if (counts) {
                when (entries[d]?.state) {
                    DayState.DONE -> r.done()
                    DayState.SKIPPED -> Unit // rest day: neither breaks nor extends
                    DayState.FAILED -> r.missed()
                    null -> if (d != today) r.missed() // today is still open
                }
            }
            d = d.plusDays(1)
        }
        return StreakInfo(r.run, r.best, StreakUnit.DAYS)
    }

    private fun periodStreak(h: Habit, entries: Map<LocalDate, HabitEntry>, today: LocalDate, unit: StreakUnit, preserveFirstMiss: Boolean, next: (LocalDate) -> LocalDate): StreakInfo {
        val r = Run(preserveFirstMiss)
        var p = periodOf(h, h.startDay)
        while (!p.start.isAfter(today)) {
            val met = requiredIn(h, p) > 0 && periodMet(h, p, entries)
            when {
                met -> r.done()
                today in p -> Unit // current period still open
                requiredIn(h, p) > 0 -> r.missed()
            }
            p = periodOf(h, next(p.start))
        }
        return StreakInfo(r.run, r.best, unit)
    }

    /** Streak value to put on a HabitCompleted event (≥ 1, includes the period just completed). */
    fun streakForCompletion(h: Habit, entries: Map<LocalDate, HabitEntry>, today: LocalDate): Int =
        maxOf(1, streaks(h, entries, today).current)

    /** Share of judged periods completed in the last [windowDays] (null for optional habits). */
    fun completionRate(h: Habit, entries: Map<LocalDate, HabitEntry>, today: LocalDate, windowDays: Int = 30): Float? {
        if (h.schedule == ScheduleType.OPTIONAL) return null
        val from = maxOf(h.startDay, today.minusDays(windowDays.toLong() - 1))
        if (h.isFlexible) {
            var p = periodOf(h, from)
            var judged = 0
            var met = 0
            while (!p.start.isAfter(today)) {
                val open = today in p
                val ok = periodMet(h, p, entries)
                if (!open || ok) { if (requiredIn(h, p) > 0) { judged++; if (ok) met++ } }
                p = periodOf(h, if (h.schedule == ScheduleType.PER_WEEK) p.start.plusWeeks(1) else p.start.plusMonths(1))
            }
            return if (judged == 0) null else met.toFloat() / judged
        }
        var judged = 0
        var done = 0
        var d = from
        while (!d.isAfter(today)) {
            if (isScheduled(h, d)) {
                when (entries[d]?.state) {
                    DayState.DONE -> { judged++; done++ }
                    DayState.FAILED -> judged++
                    DayState.SKIPPED -> Unit
                    null -> if (d != today) judged++
                }
            }
            d = d.plusDays(1)
        }
        return if (judged == 0) null else done.toFloat() / judged
    }

    /** Heatmap cell for [day]. Flexible/optional habits are never "missed" on a single day. */
    fun cell(h: Habit, day: LocalDate, entries: Map<LocalDate, HabitEntry>, today: LocalDate): Cell {
        entries[day]?.let {
            return when (it.state) {
                DayState.DONE -> Cell.DONE
                DayState.SKIPPED -> Cell.SKIPPED
                DayState.FAILED -> Cell.FAILED
            }
        }
        if (day.isBefore(h.startDay) || day.isAfter(today)) return Cell.OFF
        if (day == today) return if (h.isFlexible || h.schedule == ScheduleType.OPTIONAL || isScheduled(h, day)) Cell.OPEN else Cell.OFF
        return if (!h.isFlexible && h.schedule != ScheduleType.OPTIONAL && isScheduled(h, day) && h.strict) Cell.MISSED else Cell.OFF
    }

    /** Which day actions make sense today. Explicit fail only for day-scheduled habits. */
    fun canFail(h: Habit): Boolean = h.kind == HabitKind.POSITIVE && !h.isFlexible && h.schedule != ScheduleType.OPTIONAL
}
