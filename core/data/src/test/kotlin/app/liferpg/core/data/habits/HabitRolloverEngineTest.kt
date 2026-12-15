package app.liferpg.core.data.habits

import app.liferpg.game.Buff
import app.liferpg.game.Difficulty
import app.liferpg.game.EffectKind
import app.liferpg.game.Reason
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat
import app.liferpg.game.VacationScheduled
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Habits module + real engine: the rollover edge cases from the Phase 2 brief. */
class HabitRolloverEngineTest {
    private val w = HabitWorld()

    /** Spends this week's token so penalties are visible. */
    private fun burnToken(day: java.time.LocalDate) {
        val trash = w.positive("trash", diff = Difficulty.HARD, startDay = day.minusDays(1)) // not its (free) first day
        w.closeThrough(day) // HARD miss eats the token
        w.habits.remove(trash)
    }

    @Test fun `grace period - the first three days never cost HP`() {
        w.positive("Gym", diff = Difficulty.HARD)
        val fx = w.closeThrough(w.day(2))
        assertThat(fx.missHp()).isEqualTo(0)
        assertThat(fx.count(Reason.PENALTY_GRACE)).isEqualTo(2) // day 0 is the habit's free first day, days 1–2 grace
        assertThat(w.state.hp).isEqualTo(100)
    }

    @Test fun `strict daily habit - missed day costs HP at rollover, done and skipped days do not`() {
        val h = w.positive("Floss", diff = Difficulty.EASY)
        w.closeThrough(w.day(2)) // grace
        burnToken(w.day(3))      // token gone for this week (day 3 = Thursday)
        w.log(h, w.day(4), DayState.DONE)
        w.log(h, w.day(5), DayState.SKIPPED)
        val fx = w.closeThrough(w.day(6)) // day 6 missed
        assertThat(fx.missHp()).isEqualTo(-1) // first miss after a done day: crack, 25 % of 4 (0.7, don't miss twice)
        assertThat(fx.any { it.reason == Reason.MISS_CRACK }).isTrue()
        assertThat(fx.filter { it.reason == Reason.HABIT_MISSED && it.kind == EffectKind.HP }.single().day).isEqualTo(w.day(6).toString())
    }

    @Test fun `a habit is never missed on the day it was created`() {
        w.closeThrough(w.day(5))
        w.state = w.state.copy(restTokens = 0)
        w.positive("Late-night idea", diff = Difficulty.HARD, startDay = w.day(6))
        assertThat(w.closeThrough(w.day(6)).missHp()).isEqualTo(0)
        assertThat(w.closeThrough(w.day(7)).filter { it.reason == Reason.HABIT_MISSED || it.reason == Reason.REST_TOKEN_USED }).isNotEmpty()
    }

    @Test fun `explicit I messed up is charged once, never again at rollover`() {
        val h = w.positive("Brush teeth", diff = Difficulty.MEDIUM)
        w.closeThrough(w.day(3))
        burnToken(w.day(4))
        w.log(h, w.day(5), DayState.FAILED)
        val fx = w.closeThrough(w.day(5))
        assertThat(fx.filter { it.reason == Reason.HABIT_FAILED && it.kind == EffectKind.HP }.sumOf { it.amount }).isEqualTo(-8)
        assertThat(fx.none { it.reason == Reason.HABIT_MISSED }).isTrue()
    }

    @Test fun `non-strict and optional habits are never penalised`() {
        w.positive("Read", strict = false)
        w.positive("Sauna", ScheduleType.OPTIONAL)
        val fx = w.closeThrough(w.day(20))
        assertThat(fx.missHp()).isEqualTo(0)
        assertThat(fx.none { it.reason == Reason.HABIT_MISSED || it.reason == Reason.REST_TOKEN_USED }).isTrue()
    }

    @Test fun `weekly target - judged once when the week closes, never per day`() {
        val h = w.positive("Run", ScheduleType.PER_WEEK, target = 3, diff = Difficulty.HARD)
        // week 2 (days 7..13): only 2 runs
        w.closeThrough(w.day(6))
        w.log(h, w.day(7), DayState.DONE); w.log(h, w.day(9), DayState.DONE)
        val midWeek = w.closeThrough(w.day(12))
        assertThat(midWeek.none { it.reason == Reason.HABIT_MISSED || it.reason == Reason.REST_TOKEN_USED }).isTrue()
        val sunday = w.closeThrough(w.day(13))
        // the week's single miss is absorbed by the weekly rest token
        assertThat(sunday.single { it.kind == EffectKind.REST_TOKEN }.reason).isEqualTo(Reason.REST_TOKEN_USED)
        // week 3: target met with a rest day → nothing
        listOf(14, 16).forEach { w.log(h, w.day(it), DayState.DONE) }
        w.log(h, w.day(18), DayState.SKIPPED)
        assertThat(w.closeThrough(w.day(20)).none { it.reason == Reason.HABIT_MISSED }).isTrue()
    }

    @Test fun `monthly target closes on the last day of the month`() {
        val h = w.positive("Call parents", ScheduleType.PER_MONTH, target = 4)
        w.closeThrough(w.day(20))
        burnToken(w.day(21))
        repeat(2) { w.log(h, w.day(22 + it), DayState.DONE) } // prorated target for Jan 5–31 = ceil(4 × 27/31) = 4
        val fx = w.closeThrough(java.time.LocalDate.parse("2026-01-31"))
        assertThat(fx.filter { it.reason == Reason.HABIT_MISSED }.map { it.day }.distinct()).containsExactly("2026-01-31")
    }

    @Test fun `catch-up after days without opening the app closes each day once`() {
        val a = w.positive("Gym", diff = Difficulty.HARD)
        w.positive("Floss", diff = Difficulty.EASY)
        w.closeThrough(w.day(2))
        // phone off from day 3 (Thursday) to day 9: seven days closed in one catch-up
        val fx = w.closeThrough(w.day(9))
        val missDays = fx.filter { it.reason == Reason.HABIT_MISSED && it.kind == EffectKind.HP }.map { it.day to it.sourceName }
        // 7 days × 2 habits = 14 misses; one token per ISO week (week of day 3 and week of day 7) → 12 charged
        assertThat(missDays).hasSize(12)
        assertThat(fx.filter { it.reason == Reason.REST_TOKEN_USED }.map { it.sourceName }).containsExactly("Gym", "Gym")
        assertThat(w.state.lastRolloverDay).isEqualTo(w.day(9).toString())
        assertThat(w.state.hp).isEqualTo(100 - 5 * 12 - 7 * 4) // 5 Gym + 7 Floss charged, no active day to recover
        assertThat(a.id).isNotEmpty()
    }

    @Test fun `rest token auto-applies to the most expensive miss of the day`() {
        w.positive("Floss", diff = Difficulty.TRIVIAL)
        w.positive("Gym", diff = Difficulty.HARD)
        w.positive("Read", diff = Difficulty.MEDIUM)
        w.closeThrough(w.day(2))
        val fx = w.closeThrough(w.day(3))
        assertThat(fx.single { it.kind == EffectKind.REST_TOKEN && it.amount < 0 }.sourceName).isEqualTo("Gym")
        assertThat(fx.missHp()).isEqualTo(-2 - 8)
    }

    @Test fun `vacation mode pauses misses and weekly targets`() {
        w.positive("Gym", diff = Difficulty.HARD)
        val week = w.positive("Run", ScheduleType.PER_WEEK, target = 3)
        w.closeThrough(w.day(4))
        w.fire(VacationScheduled(w.id(), w.at(w.day(4)), w.day(4).toString(), w.day(5).toString(), w.day(13).toString()))
        val fx = w.closeThrough(w.day(13))
        assertThat(fx.filter { it.day >= w.day(5).toString() }.missHp()).isEqualTo(0)
        assertThat(fx.count(Reason.PENALTY_VACATION)).isAtLeast(9)
        // back from vacation (day 14 is a Monday): the new week's token takes the first miss, then penalties resume
        val back = w.closeThrough(w.day(15))
        assertThat(back.single { it.kind == EffectKind.REST_TOKEN && it.amount < 0 }.day).isEqualTo(w.day(14).toString())
        assertThat(back.missHp()).isEqualTo(-12)
        assertThat(week.target).isEqualTo(3)
    }

    @Test fun `quit habit - clean days from the first full day, milestones, slip resets`() {
        val q = w.quit("Smoking", startedAt = w.at(w.install, 9)) // started mid-day 0 → day 0 not full
        val fx = w.closeThrough(w.day(7))
        val clean = fx.filter { it.reason == Reason.CLEAN_DAY && it.kind == EffectKind.STAT_XP }
        assertThat(clean.map { it.value }).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L).inOrder()
        assertThat(fx.filter { it.reason == Reason.CLEAN_MILESTONE && it.kind == EffectKind.XP }.map { it.value }).containsExactly(1L, 3L, 7L)
        assertThat(w.slip(q, w.at(w.day(8), 20))).isTrue()
        val after = w.closeThrough(w.day(10))
        assertThat(after.filter { it.reason == Reason.CLEAN_DAY && it.kind == EffectKind.STAT_XP }.map { it.value }).containsExactly(1L, 2L).inOrder()
        assertThat(w.state.statXp.getValue(Stat.WIL)).isGreaterThan(0)
    }

    @Test fun `reduce mode - uses within the weekly allowance are free, the next one is a relapse`() {
        val q = w.quit("Coffee", QuitMode.REDUCE, allowed = 2)
        w.closeThrough(w.day(6)) // past grace, into week 2
        val d = w.day(7) // Monday
        assertThat(w.slip(q, w.at(d, 9))).isFalse()
        assertThat(w.slip(q, w.at(d.plusDays(1), 9))).isFalse()
        assertThat(w.state.hp).isEqualTo(100)
        assertThat(w.slip(q, w.at(d.plusDays(2), 9), RelapseSeverity.MAJOR)).isTrue()
        assertThat(w.state.hp).isEqualTo(75)
        assertThat(w.engine.activeBuffs(w.state, w.at(d.plusDays(2), 12))).contains(Buff.SHAKEN)
        // a new ISO week resets the allowance
        assertThat(w.slip(q, w.at(d.plusDays(7), 9))).isFalse()
        // every use resets the clean counter: no clean day on a day with a use
        val fx = w.closeThrough(d.plusDays(7))
        assertThat(fx.filter { it.reason == Reason.CLEAN_DAY && it.kind == EffectKind.STAT_XP }.map { it.day })
            .containsNoneOf(d.toString(), d.plusDays(1).toString(), d.plusDays(2).toString(), d.plusDays(7).toString())
    }

    @Test fun `backdated slip - expected clean days are recomputed from the slip`() {
        val q = w.quit("Alcohol", startedAt = w.at(w.install, 3)) // 03:00 = before rollover → day −1; day 0 is full
        w.closeThrough(w.day(6))
        val before = QuitRules.expectedCleanDays(q, emptyList(), w.day(0), w.day(6), w.clock) { "id$it" }.map { it.cleanDays }
        assertThat(before).containsExactly(1, 2, 3, 4, 5, 6, 7).inOrder()
        val slip = RelapseRecord("r", q.id, w.at(w.day(3), 21), w.day(3), RelapseSeverity.MINOR)
        val after = QuitRules.expectedCleanDays(q, listOf(slip), w.day(3), w.day(6), w.clock) { "id$it" }
        assertThat(after.map { it.day to it.cleanDays }).containsExactly(
            w.day(4).toString() to 1, w.day(5).toString() to 2, w.day(6).toString() to 3,
        ).inOrder()
    }

    @Test fun `quit stats - best and average clean periods, money saved`() {
        val q = w.quit("Smoking", startedAt = w.at(w.install, 3)).copy(costPerDayMinor = 12_000)
        val slips = listOf(
            RelapseRecord("a", q.id, w.at(w.day(2), 3), w.day(1), RelapseSeverity.MINOR),
            RelapseRecord("b", q.id, w.at(w.day(9), 3), w.day(8), RelapseSeverity.MINOR),
        )
        val s = QuitRules.stats(q, slips, w.at(w.day(10), 3), w.clock)
        val day = 86_400_000L
        assertThat(s.periods).containsExactly(2 * day, 7 * day).inOrder()
        assertThat(s.bestMillis).isEqualTo(7 * day)
        assertThat(s.averageMillis).isEqualTo(9 * day / 2)
        assertThat(s.relapseCount).isEqualTo(2)
        // clean full days before today (day 9): days 0,2..7 → 7 days × 120.00
        assertThat(s.moneySavedMinor).isEqualTo(7 * 12_000L)
        // a tracker created today with a start 3 days ago has already saved 3 full days
        val backdated = w.quit("Sugar", startedAt = w.at(w.day(7), 3)).copy(startDay = w.day(10), costPerDayMinor = 1_000)
        assertThat(QuitRules.stats(backdated, emptyList(), w.at(w.day(10), 12), w.clock).moneySavedMinor).isEqualTo(3 * 1_000L)
    }

    @Test fun `all scheduled habits done for 7 days lights On fire`() {
        val a = w.positive("A"); val b = w.positive("B", ScheduleType.WEEKDAYS, weekdays = setOf(java.time.DayOfWeek.MONDAY))
        for (i in 0 until 7) {
            w.log(a, w.day(i), DayState.DONE)
            if (w.day(i).dayOfWeek == java.time.DayOfWeek.MONDAY) w.log(b, w.day(i), DayState.DONE)
            w.closeThrough(w.day(i))
        }
        assertThat(w.engine.activeBuffs(w.state, w.at(w.day(7)))).contains(Buff.ON_FIRE)
    }
}
