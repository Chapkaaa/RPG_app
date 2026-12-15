package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PenaltyRulesTest {
    private val w = TestWorld()

    /** First day after the 3-day grace period. */
    private val d = w.dayN(3)

    @Test fun `missed strict habit costs hp by difficulty and half the base xp on the stat, at rollover`() {
        w.habit(d, Stat.STR, Difficulty.HARD, name = "Warm-up") // give STR some XP to lose (40); another habit, so the miss is not a crack
        w.state = w.state.copy(restTokens = 0) // token already spent this week
        val pending = w.miss(d, Stat.STR, Difficulty.HARD)
        assertThat(pending).isEmpty() // waits for the rollover
        val fx = w.rollover(d).filter { it.reason == Reason.HABIT_MISSED }
        assertThat(fx.hp()).isEqualTo(-12)
        assertThat(fx.statXp(Stat.STR)).isEqualTo(-20)
        assertThat(w.state.totalXp).isEqualTo(40) // total XP never decreases
    }

    @Test fun `penalty table for every difficulty`() {
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d))
        val hp = mapOf(Difficulty.TRIVIAL to -2L, Difficulty.EASY to -4L, Difficulty.MEDIUM to -8L, Difficulty.HARD to -12L)
        var day = d
        hp.forEach { (diff, expected) ->
            w.state = w.state.copy(restTokens = 0)
            w.miss(day, diff = diff)
            assertThat(w.rollover(day).filter { it.reason == Reason.HABIT_MISSED }.hp()).isEqualTo(expected)
            day = day.plusDays(1)
        }
    }

    @Test fun `weekly rest token cancels the most expensive miss of the day`() {
        w.habit(d, Stat.DIS, Difficulty.EASY)
        w.miss(d, diff = Difficulty.EASY, name = "Floss")
        w.miss(d, diff = Difficulty.HARD, name = "Gym")
        val fx = w.rollover(d)
        assertThat(fx.single { it.kind == EffectKind.REST_TOKEN }.sourceName).isEqualTo("Gym")
        assertThat(fx.filter { it.reason == Reason.HABIT_MISSED }.hp()).isEqualTo(-4) // only Floss was charged
        assertThat(w.state.restTokens).isEqualTo(0)
        // next miss in the same week is charged in full
        w.miss(d.plusDays(1), diff = Difficulty.HARD, name = "Gym") // never completed → full penalty, no crack
        assertThat(w.rollover(d.plusDays(1)).filter { it.reason == Reason.HABIT_MISSED }.hp()).isEqualTo(-12)
        // new ISO week → new token
        val monday = GameClock.mondayOf(d).plusWeeks(1)
        w.miss(monday, diff = Difficulty.HARD)
        assertThat(w.rollover(monday).any { it.reason == Reason.REST_TOKEN_USED }).isTrue()
    }

    @Test fun `manual rest token refunds an applied miss`() {
        w.habit(w.dayN(2), Stat.STR, Difficulty.HARD) // earlier day: no HP recovery on d
        w.state = w.state.copy(restTokens = 0)
        val miss = HabitMissed(w.id(), w.clock.closingStamp(d), d.toString(), "h", "Gym", Stat.STR, Difficulty.MEDIUM)
        w.fire(miss); w.rollover(d)
        assertThat(w.hp()).isEqualTo(92)
        val monday = GameClock.mondayOf(d).plusWeeks(1) // new token
        val fx = w.fire(RestTokenApplied(w.id(), w.at(monday), monday.toString(), miss.id))
        assertThat(fx.hp()).isEqualTo(8)
        assertThat(fx.statXp(Stat.STR)).isEqualTo(10)
        assertThat(w.state.restTokens).isEqualTo(0)
    }

    @Test fun `grace period - no penalties in the first 3 days`() {
        val first = w.dayN(0)
        w.miss(first, diff = Difficulty.HARD)
        val fx = w.rollover(first)
        assertThat(fx.hp()).isEqualTo(0)
        assertThat(fx.single { it.kind == EffectKind.NOTE }.reason).isEqualTo(Reason.PENALTY_GRACE)
        assertThat(w.relapse(w.dayN(2), RelapseSeverity.MAJOR).hp()).isEqualTo(0)
        assertThat(w.relapse(w.dayN(3), RelapseSeverity.MAJOR).hp()).isEqualTo(-25)
    }

    @Test fun `vacation pauses penalties`() {
        w.fire(VacationScheduled(w.id(), w.at(d), d.toString(), d.plusDays(1).toString(), d.plusDays(5).toString()))
        w.miss(d.plusDays(2), diff = Difficulty.HARD)
        assertThat(w.rollover(d.plusDays(2)).hp()).isEqualTo(0)
        assertThat(w.relapse(d.plusDays(3)).hp()).isEqualTo(0)
        assertThat(w.engine.view(w.state, w.at(d.plusDays(3)), d.plusDays(3).toString()).onVacation).isTrue()
        assertThat(w.relapse(d.plusDays(6)).hp()).isEqualTo(-10)
    }

    @Test fun `cancelled vacation applies penalties again for the remaining days`() {
        val from = d.plusDays(1).toString(); val to = d.plusDays(9).toString()
        w.fire(VacationScheduled(w.id(), w.at(d), d.toString(), from, to))
        assertThat(w.relapse(d.plusDays(2)).hp()).isEqualTo(0)
        val fx = w.fire(VacationCancelled(w.id(), w.at(d.plusDays(2), 21), d.plusDays(2).toString(), from, to))
        assertThat(fx.single().reason).isEqualTo(Reason.VACATION_CANCELLED)
        assertThat(w.relapse(d.plusDays(3)).hp()).isEqualTo(-10)
        assertThat(w.state.vacations).isEmpty()
    }

    @Test fun `relapse costs hp by severity, 5x base on the stat and shakes the hero for 24h`() {
        w.fire(CleanDayElapsed(w.id(), w.clock.closingStamp(d), d.toString(), "q", "Smoking", Stat.WIL, Difficulty.HARD, 30))
        val wilBefore = w.stat(Stat.WIL)
        val fx = w.relapse(d.plusDays(1), RelapseSeverity.MAJOR, Difficulty.EASY, hour = 20)
        assertThat(fx.hp()).isEqualTo(-25)
        assertThat(fx.statXp(Stat.WIL)).isEqualTo(-50)
        assertThat(w.stat(Stat.WIL)).isEqualTo(wilBefore - 50)
        assertThat(fx.any { it.kind == EffectKind.BUFF_ON && it.buff == Buff.SHAKEN }).isTrue()
        // gains within 24 h are ×0.75
        val shaken = w.habit(d.plusDays(2), diff = Difficulty.HARD, hour = 10) // 14 h later
        assertThat(shaken.xp()).isEqualTo(30)
        // after 24 h, normal again
        assertThat(w.habit(d.plusDays(2), diff = Difficulty.HARD, hour = 21).xp()).isEqualTo(40)
        assertThat(w.relapse(d.plusDays(3), RelapseSeverity.MINOR).hp()).isEqualTo(-10)
    }

    @Test fun `relapse logged in the past is applied at its own time in a replay`() {
        w.habit(d.plusDays(1), diff = Difficulty.HARD, hour = 22)
        val late = Relapse("zz-late", w.at(d.plusDays(1), 20), d.plusDays(1).toString(), "q", "Smoking", Stat.WIL, Difficulty.EASY, RelapseSeverity.MINOR)
        assertThat(w.engine.canAppend(w.state, late)).isFalse()
        val replay = w.engine.replay(w.events + late)
        // the habit at 22:00 came after the relapse at 20:00 → shaken
        assertThat(replay.effects.first { it.reason == Reason.HABIT_COMPLETED && it.kind == EffectKind.XP }.amount).isEqualTo(30)
    }

    @Test fun `tired below 30 hp, exhausted at 0 until 30, no credits while exhausted`() {
        val day = w.dayN(4)
        w.drainHpTo(25, day)
        assertThat(w.hp()).isEqualTo(25)
        assertThat(w.engine.mood(w.state)).isEqualTo(Mood.TIRED)
        val tiredDay = day.plusDays(2) // shaken has expired
        val fx = w.task(tiredDay, diff = Difficulty.HARD)
        assertThat(fx.xp()).isEqualTo(34)                    // 40 × 0.85
        assertThat(fx.first { it.kind == EffectKind.XP }.modifiers).containsExactly(Modifier(ModifierCode.TIRED, 85))
        assertThat(w.hp()).isEqualTo(28)                     // +3 for a Hard task
    }

    @Test fun `exhausted state math`() {
        val day = w.dayN(4)
        w.drainHpTo(0, day)
        assertThat(w.hp()).isEqualTo(0)
        assertThat(w.state.exhausted).isTrue()
        assertThat(w.engine.mood(w.state)).isEqualTo(Mood.EXHAUSTED)
        val later = day.plusDays(2)
        val fx = w.task(later, diff = Difficulty.MEDIUM)
        assertThat(fx.xp()).isEqualTo(10)           // ×0.5
        assertThat(fx.credits()).isEqualTo(0)       // no credits
        // recovering to 24 HP keeps exhaustion, reaching 30 clears it
        repeat(3) { i -> w.task(later.plusDays(i.toLong() + 1)); w.rollover(later.plusDays(i.toLong() + 1)) } // +8 ×3 = 24
        assertThat(w.state.exhausted).isTrue()
        w.task(later.plusDays(4)); val clear = w.rollover(later.plusDays(4)) // 32
        assertThat(w.hp()).isEqualTo(32)
        assertThat(w.state.exhausted).isFalse()
        assertThat(clear.any { it.kind == EffectKind.BUFF_OFF && it.buff == Buff.EXHAUSTED }).isTrue()
    }

    @Test fun `hp recovers 8 only on days with a positive action and never above 100`() {
        val day = w.dayN(4)
        w.relapse(day) // 90
        w.rollover(day) // no positive action that day
        assertThat(w.hp()).isEqualTo(90)
        w.tx(day.plusDays(1)); w.rollover(day.plusDays(1))
        assertThat(w.hp()).isEqualTo(98)
        w.tx(day.plusDays(2)); w.rollover(day.plusDays(2))
        assertThat(w.hp()).isEqualTo(100)
        // automatic clean days are not "actions"
        w.cleanDay(day.plusDays(3), 1); w.relapse(day.plusDays(3)); w.rollover(day.plusDays(3))
        assertThat(w.hp()).isEqualTo(90)
    }

    @Test fun `total xp and hero level never decrease`() {
        val day = w.dayN(4)
        repeat(30) { w.task(day.plusDays(it.toLong()), diff = Difficulty.HARD) }
        val total = w.state.totalXp
        val level = w.level()
        repeat(10) { i -> val dd = day.plusDays(40L + i); w.relapse(dd, RelapseSeverity.MAJOR); w.miss(dd, diff = Difficulty.HARD); w.rollover(dd) }
        assertThat(w.state.totalXp).isEqualTo(total)
        assertThat(w.level()).isEqualTo(level)
        assertThat(w.effects.none { it.kind == EffectKind.XP && it.amount < 0 }).isTrue()
    }
}
