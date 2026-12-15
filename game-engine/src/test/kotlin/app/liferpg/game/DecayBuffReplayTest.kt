package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DecayBuffReplayTest {
    private val w = TestWorld()

    @Test fun `no decay during 7 idle days, then 2 percent per day`() {
        val start = w.dayN(5)
        repeat(20) { w.task(start, Stat.STR, Difficulty.HARD) } // big STR pile (soft cap applies, fine)
        val xp0 = w.stat(Stat.STR)
        for (i in 1..7) w.rollover(start.plusDays(i.toLong()))
        assertThat(w.stat(Stat.STR)).isEqualTo(xp0)
        val fx = w.rollover(start.plusDays(8))
        val lost = -fx.statXp(Stat.STR)
        assertThat(lost).isEqualTo((xp0 * 2 + 99) / 100)
        assertThat(fx.first { it.reason == Reason.DECAY }.value).isEqualTo(8)
        assertThat(w.state.totalXp).isAtLeast(xp0) // hero total untouched
    }

    @Test fun `decay loses at most one level per 7 days and stops at level 1`() {
        val start = w.dayN(5)
        // STR to exactly level 5 (1000 XP) via clean days with no soft cap interference
        w.state = w.state.copy(statXp = w.state.statXp + (Stat.STR to 1000L), statLastGainDay = mapOf(Stat.STR to start.toString()))
        val levels = w.engine.levels
        // 7 decay days (days 8..14): from level 5 it may drop only to the start of level 4 (640)
        for (i in 8..14) w.rollover(start.plusDays(i.toLong()))
        assertThat(levels.levelFor(w.stat(Stat.STR))).isEqualTo(4)
        assertThat(w.stat(Stat.STR)).isAtLeast(640)
        // a long absence: never below 0 / level 1, never more than one level per window
        var prevLevel = 4
        for (i in 15..200) {
            w.rollover(start.plusDays(i.toLong()))
            val l = levels.levelFor(w.stat(Stat.STR))
            assertThat(prevLevel - l).isAtMost(1)
            prevLevel = l
        }
        assertThat(levels.levelFor(w.stat(Stat.STR))).isEqualTo(1)
        assertThat(w.stat(Stat.STR)).isAtLeast(0)
    }

    @Test fun `any gain resets the idle counter`() {
        val start = w.dayN(5)
        w.task(start, Stat.INT, Difficulty.HARD)
        for (i in 1..7) w.rollover(start.plusDays(i.toLong()))
        w.task(start.plusDays(7), Stat.INT, Difficulty.TRIVIAL)
        val fx = w.rollover(start.plusDays(8))
        assertThat(fx.none { it.reason == Reason.DECAY }).isTrue()
    }

    @Test fun `vacation freezes decay`() {
        val start = w.dayN(5)
        w.task(start, Stat.INT, Difficulty.HARD)
        w.fire(VacationScheduled(w.id(), w.at(start), start.toString(), start.plusDays(1).toString(), start.plusDays(20).toString()))
        for (i in 1..27) w.rollover(start.plusDays(i.toLong()))
        assertThat(w.effects.none { it.reason == Reason.DECAY }).isTrue() // idle counter restarted after vacation
        w.rollover(start.plusDays(29))
        assertThat(w.effects.any { it.reason == Reason.DECAY }).isTrue()
    }

    @Test fun `on fire after 7 all-habits days gives 10 percent, resets on a broken day`() {
        val start = w.dayN(5)
        for (i in 0 until 7) w.rollover(start.plusDays(i.toLong()), allHabitsDone = true)
        assertThat(w.engine.activeBuffs(w.state, w.at(start.plusDays(7)))).contains(Buff.ON_FIRE)
        assertThat(w.task(start.plusDays(7), diff = Difficulty.HARD).xp()).isEqualTo(44)
        w.rollover(start.plusDays(7), allHabitsDone = false)
        assertThat(w.task(start.plusDays(8), diff = Difficulty.HARD).xp()).isEqualTo(40)
    }

    @Test fun `clean days credit base xp automatically with milestone bonuses`() {
        val start = w.dayN(5)
        val milestones = mapOf(1 to 10L, 3 to 20L, 7 to 40L, 14 to 60L, 30 to 100L)
        for (n in 1..30) {
            val fx = w.cleanDay(start.plusDays(n.toLong()), n)
            val bonus = fx.filter { it.reason == Reason.CLEAN_MILESTONE && it.kind == EffectKind.XP }.sumOf { it.amount }
            assertThat(fx.filter { it.reason == Reason.CLEAN_DAY && it.kind == EffectKind.XP }.sumOf { it.amount }).isEqualTo(20)
            assertThat(bonus).isEqualTo(milestones[n] ?: 0L)
        }
        assertThat(w.stat(Stat.WIL)).isEqualTo(30 * 20L + 230)
    }

    @Test fun `replay is deterministic and order-independent`() {
        val start = w.dayN(0)
        for (i in 0 until 40) {
            val day = start.plusDays(i.toLong())
            w.habit(day, streak = i + 1)
            if (i % 5 == 0) w.relapse(day)
            if (i % 3 == 0) w.miss(day, diff = Difficulty.EASY, name = "Floss")
            w.noteCreated(day); w.dailyNote(day); w.tx(day)
            w.rollover(day, allHabitsDone = i % 4 != 0)
        }
        val reference = w.engine.replay(w.events)
        val shuffled = w.engine.replay(w.events.shuffled(java.util.Random(7)))
        assertThat(shuffled.state).isEqualTo(reference.state)
        assertThat(shuffled.effects).isEqualTo(reference.effects)
        // incremental replay from a mid snapshot gives the same result
        val sorted = w.events.sortedBy { it.key }
        val mid = w.engine.replay(sorted.take(100))
        val rest = w.engine.replay(sorted.drop(100), from = mid.state)
        assertThat(rest.state).isEqualTo(reference.state)
        assertThat(mid.effects + rest.effects).isEqualTo(reference.effects)
    }

    @Test fun `misses arriving after their rollover settle immediately`() {
        val day = w.dayN(5)
        w.rollover(day)
        w.state = w.state.copy(restTokens = 0)
        val fx = w.miss(day, diff = Difficulty.MEDIUM)
        assertThat(fx.hp()).isEqualTo(-8)
    }

    @Test fun `hero view exposes levels, tiers and buffs`() {
        val day = w.dayN(5)
        w.state = w.state.copy(totalXp = 4_100, statXp = w.state.statXp + (Stat.STR to 9_000L) + (Stat.INT to 1_000L))
        val v = w.engine.view(w.state, w.at(day), day.toString())
        assertThat(v.level).isEqualTo(10)
        assertThat(v.title).isEqualTo(HeroTitle.OPERATIVE)
        assertThat(v.xpIntoLevel).isEqualTo(100)
        assertThat(v.xpForNextLevel).isEqualTo(840)
        assertThat(v.stats.getValue(Stat.STR).visualTier).isEqualTo(3) // level 15
        assertThat(v.stats.getValue(Stat.INT).visualTier).isEqualTo(1) // level 5
        assertThat(v.stats.getValue(Stat.WIL).visualTier).isEqualTo(0)
        assertThat(v.mood).isEqualTo(Mood.ENERGETIC)
    }
}
