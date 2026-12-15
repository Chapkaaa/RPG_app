package app.liferpg.core.data.habits

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HabitRulesTest {
    private val w = HabitWorld()
    private val mon = w.install // 2026-01-05 is a Monday

    private fun entries(h: Habit, vararg days: Pair<LocalDate, DayState>) =
        days.associate { (d, s) -> d to HabitEntry("e$d", h.id, d, s, 0) }

    @Test fun `periods close on the right day`() {
        val daily = w.positive("d")
        val wd = w.positive("wd", ScheduleType.WEEKDAYS, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        val week = w.positive("w", ScheduleType.PER_WEEK, target = 3)
        val month = w.positive("m", ScheduleType.PER_MONTH, target = 10)
        val opt = w.positive("o", ScheduleType.OPTIONAL)
        val sunday = mon.plusDays(6)
        assertThat(HabitRules.closesOn(daily, mon.plusDays(2))).isTrue()
        assertThat(HabitRules.closesOn(wd, mon)).isTrue()
        assertThat(HabitRules.closesOn(wd, mon.plusDays(1))).isFalse()
        assertThat(HabitRules.closesOn(week, sunday)).isTrue()
        assertThat(HabitRules.closesOn(week, sunday.minusDays(1))).isFalse()
        assertThat(HabitRules.closesOn(month, LocalDate.parse("2026-01-31"))).isTrue()
        assertThat(HabitRules.closesOn(month, LocalDate.parse("2026-02-28"))).isTrue()
        assertThat(HabitRules.closesOn(month, LocalDate.parse("2026-01-30"))).isFalse()
        assertThat(HabitRules.closesOn(opt, sunday)).isFalse()
        assertThat(HabitRules.periodOf(week, mon.plusDays(3))).isEqualTo(Period(mon, sunday))
    }

    @Test fun `targets are prorated when a habit starts mid-period`() {
        val sat = mon.plusDays(5)
        val h = w.positive("w", ScheduleType.PER_WEEK, target = 3, startDay = sat)
        assertThat(HabitRules.requiredIn(h, HabitRules.periodOf(h, sat))).isEqualTo(1)   // ceil(3 × 2/7)
        assertThat(HabitRules.requiredIn(h, HabitRules.periodOf(h, sat.plusDays(7)))).isEqualTo(3)
        val m = w.positive("m", ScheduleType.PER_MONTH, target = 10, startDay = LocalDate.parse("2026-01-29"))
        assertThat(HabitRules.requiredIn(m, HabitRules.periodOf(m, LocalDate.parse("2026-01-31")))).isEqualTo(1) // ceil(10 × 3/31)
    }

    @Test fun `daily streak - skips keep it, misses reset it, today stays open`() {
        val h = w.positive("d")
        val e = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.DONE, mon.plusDays(2) to DayState.SKIPPED,
            mon.plusDays(3) to DayState.DONE, mon.plusDays(5) to DayState.DONE)
        assertThat(HabitRules.streaks(h, e, mon.plusDays(3)).current).isEqualTo(3)
        assertThat(HabitRules.streaks(h, e, mon.plusDays(4)).current).isEqualTo(3) // today (day 4) open
        val later = HabitRules.streaks(h, e, mon.plusDays(5), preserveFirstMiss = false)
        assertThat(later.current).isEqualTo(1) // day 4 missed (pre-0.7 rule)
        assertThat(later.best).isEqualTo(3)
        val failed = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.FAILED)
        assertThat(HabitRules.streaks(h, failed, mon.plusDays(1), preserveFirstMiss = false).current).isEqualTo(0)
    }

    @Test fun `don't miss twice - one miss pauses the streak, two in a row reset it`() {
        val h = w.positive("d")
        val e = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.DONE, mon.plusDays(2) to DayState.SKIPPED,
            mon.plusDays(3) to DayState.DONE, mon.plusDays(5) to DayState.DONE)
        val paused = HabitRules.streaks(h, e, mon.plusDays(5))
        assertThat(paused.current).isEqualTo(4) // day 4 missed once: paused, not reset
        assertThat(paused.best).isEqualTo(4)
        val failedOnce = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.FAILED)
        assertThat(HabitRules.streaks(h, failedOnce, mon.plusDays(1)).current).isEqualTo(1)
        val twice = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.DONE, mon.plusDays(4) to DayState.DONE)
        assertThat(HabitRules.streaks(h, twice, mon.plusDays(4)).current).isEqualTo(1) // days 2 and 3 missed
        val fromStart = entries(h, mon.plusDays(1) to DayState.DONE)
        assertThat(HabitRules.streaks(h, fromStart, mon.plusDays(1)).current).isEqualTo(1) // nothing to pause yet
        val week = w.positive("w", ScheduleType.PER_WEEK, target = 1)
        val we = entries(week, mon to DayState.DONE, mon.plusDays(14) to DayState.DONE)
        assertThat(HabitRules.streaks(week, we, mon.plusDays(15)).current).isEqualTo(2) // week 2 missed once
    }

    @Test fun `weekday streak ignores unscheduled days, weekly streak counts weeks`() {
        val wd = w.positive("wd", ScheduleType.WEEKDAYS, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val e = entries(wd, mon to DayState.DONE, mon.plusDays(2) to DayState.DONE, mon.plusDays(7) to DayState.DONE)
        assertThat(HabitRules.streaks(wd, e, mon.plusDays(8)).current).isEqualTo(3)
        val week = w.positive("w", ScheduleType.PER_WEEK, target = 2)
        val we = entries(week, mon to DayState.DONE, mon.plusDays(1) to DayState.DONE, mon.plusDays(7) to DayState.DONE,
            mon.plusDays(9) to DayState.SKIPPED, mon.plusDays(15) to DayState.DONE)
        val s = HabitRules.streaks(week, we, mon.plusDays(16))
        assertThat(s.unit).isEqualTo(StreakUnit.WEEKS)
        assertThat(s.current).isEqualTo(2) // weeks 1 and 2 met (rest day counts), week 3 still open
    }

    @Test fun `completion rate ignores skips and the open day`() {
        val h = w.positive("d")
        val e = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.SKIPPED, mon.plusDays(2) to DayState.FAILED, mon.plusDays(3) to DayState.DONE)
        // judged: day0 done, day2 failed, day3 done, day4 missing (past) → 2/4 ; day 5 = today open
        assertThat(HabitRules.completionRate(h, e, mon.plusDays(5))).isWithin(0.001f).of(0.5f)
        assertThat(HabitRules.completionRate(w.positive("o", ScheduleType.OPTIONAL), e, mon.plusDays(5))).isNull()
    }

    @Test fun `heatmap cells`() {
        val h = w.positive("d")
        val e = entries(h, mon to DayState.DONE, mon.plusDays(1) to DayState.SKIPPED)
        val today = mon.plusDays(3)
        assertThat(HabitRules.cell(h, mon, e, today)).isEqualTo(Cell.DONE)
        assertThat(HabitRules.cell(h, mon.plusDays(1), e, today)).isEqualTo(Cell.SKIPPED)
        assertThat(HabitRules.cell(h, mon.plusDays(2), e, today)).isEqualTo(Cell.MISSED)
        assertThat(HabitRules.cell(h, today, e, today)).isEqualTo(Cell.OPEN)
        assertThat(HabitRules.cell(h, today.plusDays(1), e, today)).isEqualTo(Cell.OFF)
        val flex = w.positive("w", ScheduleType.PER_WEEK, target = 3)
        assertThat(HabitRules.cell(flex, mon.plusDays(2), emptyMap(), today)).isEqualTo(Cell.OFF) // never "missed" on a single day
    }

    @Test fun `quit counter splits into d h min s`() {
        assertThat(CleanDuration.of(((3 * 24 + 4) * 60 + 15) * 60_000L + 7_000)).isEqualTo(CleanDuration(3, 4, 15, 7))
        assertThat(CleanDuration.of(-5)).isEqualTo(CleanDuration(0, 0, 0, 0))
    }
}
