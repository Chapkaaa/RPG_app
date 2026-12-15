package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** Neon City phase A: don't miss twice, Static, comeback quest, critical hits, determinism. */
class NeonPhaseATest {
    private val w = TestWorld()
    private val d = w.dayN(5) // after the grace period

    private fun sign(day: LocalDate = d, origin: Origin = Origin.CLEAN_SLATE, seed: Long = 42L, hour: Int = 8) =
        w.fire(LegendSigned(w.id(), w.at(day, hour), day.toString(), origin, Stat.DIS, listOf("scroll"), emptyList(), 6, Address.NEUTRAL, "Hero", seed))

    // ---------------------------------------------------------------- RNG

    @Test fun `splitmix64 matches the reference sequence`() {
        val r = SplitMix64(0)
        assertThat(r.nextLong()).isEqualTo(-0x1ddf57c684e23251L) // 0xe220a8397b1dcdaf
        assertThat(r.nextLong()).isEqualTo(0x6e789e6aa1b965f4L)
    }

    @Test fun `fnv1a hash is stable`() {
        assertThat(GameRng.hash("")).isEqualTo(-0x340d631b7bdddcdbL) // offset basis
        assertThat(GameRng.hash("a")).isEqualTo(-0x509c23b379fe1374L) // 0xaf63dc4c8601ec8c
    }

    // ---------------------------------------------------------------- don't miss twice (everyone)

    @Test fun `first miss after a completion is a crack at 25 percent, the second in a row is full`() {
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d))
        w.habit(d, Stat.STR, Difficulty.HARD, name = "Gym")
        w.habit(d, Stat.STR, Difficulty.HARD, name = "Other") // STR XP to lose
        w.rollover(d)
        val d1 = d.plusDays(1)
        w.miss(d1, Stat.STR, Difficulty.HARD, name = "Gym")
        val first = w.rollover(d1)
        assertThat(first.any { it.reason == Reason.MISS_CRACK }).isTrue()
        assertThat(first.filter { it.reason == Reason.HABIT_MISSED }.hp()).isEqualTo(-3) // 12 × 25 %
        assertThat(first.filter { it.reason == Reason.HABIT_MISSED }.statXp(Stat.STR)).isEqualTo(-5) // 20 × 25 %
        val d2 = d.plusDays(2)
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d2)) // no token on the new week
        w.miss(d2, Stat.STR, Difficulty.HARD, name = "Gym")
        val second = w.rollover(d2)
        assertThat(second.any { it.reason == Reason.MISS_CRACK }).isFalse()
        assertThat(second.filter { it.reason == Reason.HABIT_MISSED }.hp()).isEqualTo(-12)
        assertThat(w.state.missStreaks["Gym".let { "h-$it" }]).isEqualTo(2)
    }

    @Test fun `a completion resets the miss streak`() {
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d))
        w.habit(d, name = "Gym"); w.rollover(d)
        w.miss(d.plusDays(1), name = "Gym"); w.rollover(d.plusDays(1))
        w.habit(d.plusDays(2), name = "Gym"); w.rollover(d.plusDays(2))
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d.plusDays(3)))
        w.miss(d.plusDays(3), name = "Gym")
        assertThat(w.rollover(d.plusDays(3)).any { it.reason == Reason.MISS_CRACK }).isTrue()
    }

    @Test fun `rest token still cancels the costliest miss, judged after the crack`() {
        w.habit(d, Stat.STR, Difficulty.HARD, name = "Gym"); w.rollover(d)
        val d1 = d.plusDays(7) // new week → token
        w.miss(d1, diff = Difficulty.HARD, name = "Gym")   // crack: 3 HP
        w.miss(d1, diff = Difficulty.MEDIUM, name = "Read") // never done: 8 HP
        val fx = w.rollover(d1)
        assertThat(fx.single { it.kind == EffectKind.REST_TOKEN && it.reason == Reason.REST_TOKEN_USED }.sourceName).isEqualTo("Read")
        assertThat(fx.filter { it.reason == Reason.HABIT_MISSED }.hp()).isEqualTo(-3)
    }

    @Test fun `a crack refunded by a manual token gives back exactly what it took`() {
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d))
        w.habit(d, Stat.STR, Difficulty.HARD, name = "Gym"); w.rollover(d)
        val miss = HabitMissed(w.id(), w.clock.closingStamp(d.plusDays(1)), d.plusDays(1).toString(), "h-Gym", "Gym", Stat.STR, Difficulty.HARD)
        w.fire(miss); w.rollover(d.plusDays(1))
        val monday = GameClock.mondayOf(d).plusWeeks(1)
        val fx = w.fire(RestTokenApplied(w.id(), w.at(monday), monday.toString(), miss.id))
        assertThat(fx.hp()).isEqualTo(3)
        assertThat(fx.statXp(Stat.STR)).isEqualTo(5)
    }

    // ---------------------------------------------------------------- gating (N4)

    @Test fun `without a character there is no Static, no comeback and no crits`() {
        repeat(40) { w.habit(d, name = "h$it", hour = 9) }
        w.relapse(d, RelapseSeverity.MAJOR)
        w.rollover(d)
        assertThat(w.state.staticCharge).isEqualTo(0)
        assertThat(w.state.comeback).isNull()
        assertThat(w.effects.any { it.reason == Reason.CRITICAL_HIT || it.kind == EffectKind.STATIC }).isFalse()
    }

    // ---------------------------------------------------------------- Static

    @Test fun `static starts by origin and moves with the day`() {
        sign(origin = Origin.AFTER_FALL)
        assertThat(w.state.staticCharge).isEqualTo(60)
        w.habit(d); w.rollover(d)
        assertThat(w.state.staticCharge).isEqualTo(56) // active day −4
        w.rollover(d.plusDays(1))
        assertThat(w.state.staticCharge).isEqualTo(61) // idle day +5
        w.relapse(d.plusDays(2), RelapseSeverity.MAJOR)
        assertThat(w.state.staticCharge).isEqualTo(86)
    }

    @Test fun `static never changes xp and is frozen on vacation`() {
        sign()
        val v = d.plusDays(1)
        w.fire(VacationScheduled(w.id(), w.at(d, 9), d.toString(), v.toString(), v.plusDays(3).toString()))
        val before = w.state.staticCharge
        w.rollover(v); w.rollover(v.plusDays(1))
        assertThat(w.state.staticCharge).isEqualTo(before)
        assertThat(w.state.comeback).isNull()
    }

    // ---------------------------------------------------------------- comeback quest

    @Test fun `relapse offers a comeback, one action the same day completes it`() {
        sign()
        w.drainHpTo(60, d) // a few minor relapses: also offers, the first one stays open
        assertThat(w.state.comeback?.trigger).isEqualTo(ComebackTrigger.RELAPSE)
        assertThat(w.engine.activeBuffs(w.state, w.at(d, 21))).contains(Buff.SHAKEN)
        val hpBefore = w.hp()
        val staticBefore = w.state.staticCharge
        val fx = w.habit(d, Stat.DIS, Difficulty.EASY, hour = 21)
        assertThat(fx.any { it.reason == Reason.COMEBACK_COMPLETED }).isTrue()
        assertThat(w.state.comeback).isNull()
        assertThat(w.hp()).isEqualTo(hpBefore + 15)
        assertThat(w.state.staticCharge).isEqualTo(staticBefore - 15)
        assertThat(fx.filter { it.reason == Reason.COMEBACK_COMPLETED }.xp()).isEqualTo(20)
        assertThat(w.engine.activeBuffs(w.state, w.at(d, 21, 1))).doesNotContain(Buff.SHAKEN)
        // no normal +8 at this day's rollover
        assertThat(w.rollover(d).any { it.reason == Reason.HP_RECOVERY }).isFalse()
    }

    @Test fun `two idle days offer a comeback for the next day and it expires without a penalty`() {
        sign()
        w.rollover(d); w.rollover(d.plusDays(1))
        val cb = w.state.comeback
        assertThat(cb?.trigger).isEqualTo(ComebackTrigger.INACTIVE_DAYS)
        assertThat(cb?.expiresAfterDay).isEqualTo(d.plusDays(2).toString())
        val hp = w.hp()
        val fx = w.rollover(d.plusDays(2))
        assertThat(fx.any { it.reason == Reason.COMEBACK_EXPIRED }).isTrue()
        assertThat(fx.filter { it.kind == EffectKind.HP }.none { it.reason == Reason.COMEBACK_EXPIRED }).isTrue()
        assertThat(w.hp()).isEqualTo(hp)
    }

    @Test fun `second miss in a row offers a comeback`() {
        sign()
        w.state = w.state.copy(restTokens = 0, restTokenWeek = GameClock.weekId(d.plusDays(2)))
        w.habit(d, name = "Gym"); w.rollover(d)
        w.miss(d.plusDays(1), name = "Gym"); w.habit(d.plusDays(1), name = "Other"); w.rollover(d.plusDays(1))
        assertThat(w.state.comeback).isNull()
        w.miss(d.plusDays(2), name = "Gym"); w.habit(d.plusDays(2), name = "Other"); w.rollover(d.plusDays(2))
        assertThat(w.state.comeback?.trigger).isEqualTo(ComebackTrigger.MISSED_TWICE)
    }

    // ---------------------------------------------------------------- crits

    @Test fun `crits are deterministic, capped per day and only after the legend`() {
        w.habit(d, name = "before", hour = 7)
        sign(seed = 7L)
        repeat(200) { i -> w.task(d.plusDays((i / 20).toLong()), hour = 9 + (i % 20) / 2) }
        val crits = w.effects.filter { it.reason == Reason.CRITICAL_HIT }
        assertThat(crits).isNotEmpty()
        crits.groupBy { it.day }.values.forEach { assertThat(it.size).isAtMost(3) }
        assertThat(w.effects.filter { it.day == d.toString() && it.reason == Reason.CRITICAL_HIT }.none { it.occurredAt < w.state.legend!!.signedAt }).isTrue()
        val critXp = w.effects.filter { it.kind == EffectKind.XP && it.modifiers.any { m -> m.code == ModifierCode.CRIT } }
        assertThat(critXp.size).isEqualTo(crits.size)
    }

    @Test fun `replay in any order and from a snapshot gives the same hero`() {
        sign(seed = 99L)
        repeat(30) { i ->
            val day = d.plusDays(i.toLong())
            if (i % 4 != 0) w.habit(day, name = "Gym")
            if (i % 4 == 0) w.miss(day, name = "Gym")
            if (i % 9 == 0) w.relapse(day)
            w.task(day)
            w.rollover(day)
        }
        // TestWorld fires some events out of order (misses before same-day tasks); the app replays then.
        val sorted = w.events.sortedBy { it.key }
        val reference = w.engine.replay(sorted)
        assertThat(reference.effects.any { it.reason == Reason.CRITICAL_HIT }).isTrue()
        val full = w.engine.replay(w.events.shuffled(java.util.Random(1)))
        assertThat(full.state).isEqualTo(reference.state)
        assertThat(full.effects).isEqualTo(reference.effects)
        val snap = w.engine.replay(sorted.take(60)).state
        val tail = w.engine.replay(sorted.drop(60), from = snap)
        assertThat(tail.state).isEqualTo(reference.state)
    }

    @Test fun `legend survives json`() {
        sign()
        val back = GameJson.decodeState(GameJson.encodeState(w.state))
        assertThat(back).isEqualTo(w.state)
        val ev = w.events.last()
        assertThat(GameJson.decodeOrNull(GameJson.encode(ev))).isEqualTo(ev)
    }
}
