package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class XpRulesTest {
    private val w = TestWorld()
    private val day = w.dayN(5)

    @Test fun `base xp per difficulty goes to total and linked stat, credits at half`() {
        val expected = mapOf(Difficulty.TRIVIAL to 5L, Difficulty.EASY to 10L, Difficulty.MEDIUM to 20L, Difficulty.HARD to 40L)
        expected.forEach { (d, xp) ->
            val fx = w.task(day, Stat.INT, d)
            assertThat(fx.xp()).isEqualTo(xp)
            assertThat(fx.statXp(Stat.INT)).isEqualTo(xp)
            assertThat(fx.credits()).isEqualTo(Math.round(xp * 0.5))
        }
        assertThat(w.state.totalXp).isEqualTo(75)
        assertThat(w.stat(Stat.INT)).isEqualTo(75)
        assertThat(w.state.credits).isEqualTo(3 + 5 + 10 + 20)
    }

    @Test fun `habit streak adds 2 percent per previous period capped at 50`() {
        assertThat(w.habit(day, streak = 1).xp()).isEqualTo(20)       // no bonus
        assertThat(w.habit(day, streak = 2).xp()).isEqualTo(20)       // 20.4 → 20
        assertThat(w.habit(day, streak = 6).xp()).isEqualTo(22)       // +10 %
        assertThat(w.habit(day, streak = 26).xp()).isEqualTo(30)      // +50 %
        val capped = w.habit(day, streak = 400)
        assertThat(capped.xp()).isEqualTo(30)                         // still +50 %
        assertThat(capped.first { it.kind == EffectKind.XP }.modifiers).containsExactly(Modifier(ModifierCode.STREAK, 150))
    }

    @Test fun `overdue tasks give half, parent with all subtasks done gives 20 percent more`() {
        assertThat(w.task(day, diff = Difficulty.HARD, overdue = true).xp()).isEqualTo(20)
        assertThat(w.task(day, diff = Difficulty.HARD, parent = true).xp()).isEqualTo(48)
        assertThat(w.task(day, diff = Difficulty.HARD, parent = true, overdue = true).xp()).isEqualTo(24)
        val sub = w.fire(SubtaskCompleted(w.id(), w.at(day), day.toString(), "s1", "Sub", Stat.DIS, Difficulty.EASY))
        assertThat(sub.xp()).isEqualTo(10)
        // a subtask that is itself a parent gets the bonus too; late + bonus = 10 × 1.2 × 0.5
        val nested = w.fire(SubtaskCompleted(w.id(), w.at(day), day.toString(), "s2", "Sub", Stat.DIS, Difficulty.EASY, overdue = true, allSubtasksDone = true))
        assertThat(nested.xp()).isEqualTo(6)
    }

    @Test fun `xp is split equally between several stats, remainder to the first`() {
        val fx = w.fire(TaskCompleted(w.id(), w.at(day), day.toString(), "t", "Two", Stat.DIS, Difficulty.MEDIUM, stats = listOf(Stat.DIS, Stat.WLT)))
        assertThat(fx.xp()).isEqualTo(20)
        assertThat(fx.statXp(Stat.DIS)).isEqualTo(10)
        assertThat(fx.statXp(Stat.WLT)).isEqualTo(10)
        val three = w.fire(HabitCompleted(w.id(), w.at(day), day.toString(), "h", "Three", Stat.STR, Difficulty.MEDIUM, 1, stats = listOf(Stat.STR, Stat.INT, Stat.WIL)))
        assertThat(three.xp()).isEqualTo(20)
        assertThat(three.statXp(Stat.STR)).isEqualTo(7)
        assertThat(three.statXp(Stat.INT)).isEqualTo(7)
        assertThat(three.statXp(Stat.WIL)).isEqualTo(6)
        // total XP counted once, not per stat
        assertThat(w.state.totalXp).isEqualTo(40)
    }

    @Test fun `an event without the stats list counts for its single stat (older ledgers)`() {
        val fx = w.fire(TaskCompleted(w.id(), w.at(day), day.toString(), "t", "Old", Stat.INT, Difficulty.EASY))
        assertThat(fx.statXp(Stat.INT)).isEqualTo(10)
        assertThat(splitEvenly(10, 3)).containsExactly(4L, 3L, 3L).inOrder()
        assertThat(statsOf(Stat.DIS, listOf(Stat.WLT, Stat.WLT))).containsExactly(Stat.WLT)
    }

    @Test fun `hard completion restores 3 hp immediately`() {
        val d = w.dayN(10)
        w.relapse(d) // −10
        assertThat(w.hp()).isEqualTo(90)
        val fx = w.habit(d.plusDays(2), diff = Difficulty.HARD)
        assertThat(fx.hp()).isEqualTo(3)
        assertThat(w.hp()).isEqualTo(93)
        assertThat(w.habit(d.plusDays(2), diff = Difficulty.MEDIUM).hp()).isEqualTo(0)
    }

    @Test fun `daily soft cap quarters xp above 400`() {
        repeat(10) { w.task(day, diff = Difficulty.HARD) } // 400 at full rate
        val over = w.task(day, diff = Difficulty.HARD)
        assertThat(over.xp()).isEqualTo(10)
        assertThat(over.first { it.kind == EffectKind.XP }.modifiers.map { it.code }).contains(ModifierCode.SOFT_CAP)
        // a new game day starts fresh
        assertThat(w.task(day.plusDays(1), diff = Difficulty.HARD).xp()).isEqualTo(40)
    }

    @Test fun `soft cap splits a gain that crosses the line`() {
        repeat(9) { w.task(day, diff = Difficulty.HARD) } // 360
        w.task(day, diff = Difficulty.MEDIUM)                // 380
        assertThat(w.task(day, diff = Difficulty.HARD).xp()).isEqualTo(25) // 20 full + 20×0.25
    }

    @Test fun `notes give INT, daily note needs 50 words once a day, notes capped at 30 per day`() {
        assertThat(w.noteCreated(day).statXp(Stat.INT)).isEqualTo(5)
        assertThat(w.dailyNote(day, words = 49).xp()).isEqualTo(0)
        assertThat(w.dailyNote(day, words = 50).statXp(Stat.INT)).isEqualTo(10)
        assertThat(w.dailyNote(day, words = 500).xp()).isEqualTo(0) // once per day
        repeat(3) { w.noteCreated(day) }                          // 5+10+15 = 30
        val capped = w.noteCreated(day)
        assertThat(capped.xp()).isEqualTo(0)
        assertThat(capped.single().reason).isEqualTo(Reason.NOTES_CAP_REACHED)
        assertThat(w.noteCreated(day.plusDays(1)).xp()).isEqualTo(5)
    }

    @Test fun `finance rewards`() {
        assertThat(w.tx(day).statXp(Stat.WLT)).isEqualTo(5)
        assertThat(w.tx(day).xp()).isEqualTo(0) // only the first of the day
        assertThat(w.tx(day.plusDays(1)).xp()).isEqualTo(5)
        val budget = w.fire(BudgetKept(w.id(), w.at(day), day.toString(), "c1", "Food", "2026-01"))
        assertThat(budget.statXp(Stat.WLT)).isEqualTo(30)
        val goal = w.fire(SavingsGoalReached(w.id(), w.at(day.plusDays(1)), day.plusDays(1).toString(), "g1", "Laptop"))
        assertThat(goal.statXp(Stat.WLT)).isEqualTo(100)
    }

    @Test fun `achievements and purchases move credits`() {
        val a = w.fire(AchievementUnlocked(w.id(), w.at(day), day.toString(), "first_step", 50, 100))
        assertThat(a.xp()).isEqualTo(50)
        assertThat(w.state.credits).isEqualTo(100)
        val buy = w.fire(ItemPurchased(w.id(), w.at(day), day.toString(), "jacket", 60))
        assertThat(buy.credits()).isEqualTo(-60)
        val tooMuch = w.fire(ItemPurchased(w.id(), w.at(day), day.toString(), "katana", 1_000))
        assertThat(tooMuch.single().reason).isEqualTo(Reason.NOT_ENOUGH_CREDITS)
        assertThat(w.state.credits).isEqualTo(40)
    }

    @Test fun `level up is reported once`() {
        repeat(7) { w.task(day.plusDays(it.toLong()), diff = Difficulty.HARD) } // 280 → level 2 at 160
        val ups = w.effects.filter { it.kind == EffectKind.LEVEL_UP }
        assertThat(ups).hasSize(1)
        assertThat(ups.single().amount).isEqualTo(2)
    }
}
