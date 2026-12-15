package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/**
 * Spec §4.2 calibration: consistent play → ~L9 after 1 month, 12 / 15 / 18 / 20 / 22 after
 * 2–6 months at ~110 XP/day; ~80 XP/day → ~L18 at 6 months. Runs the real engine on a
 * realistic day plan (streak bonuses, rollovers, On fire …) and checks the curve ±1 level,
 * the average XP/day and the credit income (≈ 7–10k CR in 6 months, spec §4.5).
 */
class SixMonthSimulationTest {

    private data class Run(val levelsByMonth: List<Int>, val avgXpPerDay: Double, val credits: Long, val minHp: Int)

    private fun simulate(days: Int, plan: TestWorld.(day: LocalDate, index: Int) -> Boolean?): Run {
        val w = TestWorld()
        val months = mutableListOf<Int>()
        var minHp = 100
        for (i in 0 until days) {
            val day = w.dayN(i)
            val allDone = w.plan(day, i)
            w.rollover(day, allDone)
            minHp = minOf(minHp, w.hp())
            if ((i + 1) % 30 == 0) months += w.level()
        }
        return Run(months, w.state.totalXp.toDouble() / days, w.state.credits, minHp)
    }

    /** A good normal day: 3 habits, 1 task, notes and money logged. */
    private val goodDay: TestWorld.(LocalDate, Int) -> Boolean? = { day, i ->
        habit(day, Stat.STR, Difficulty.EASY, streak = i + 1, name = "Push-ups", hour = 8)
        habit(day, Stat.DIS, Difficulty.MEDIUM, streak = i + 1, name = "Plan the day", hour = 9)
        habit(day, Stat.WIL, Difficulty.EASY, streak = i + 1, name = "No sugar", hour = 21)
        task(day, Stat.DIS, Difficulty.MEDIUM, hour = 13)
        dailyNote(day, words = 150)
        noteCreated(day)
        tx(day)
        true
    }

    /** A lighter, realistic day (~80 XP): 2 habits, 1 task, journal, money. */
    private val lighterDay: TestWorld.(LocalDate, Int) -> Boolean? = { day, i ->
        habit(day, Stat.STR, Difficulty.EASY, streak = i + 1, name = "Walk", hour = 8)
        habit(day, Stat.WIL, Difficulty.MEDIUM, streak = i + 1, name = "No sugar", hour = 21)
        task(day, Stat.DIS, Difficulty.MEDIUM, hour = 13)
        dailyNote(day, words = 80)
        tx(day)
        null // habits module not reporting "all done" → no On fire buff
    }

    @Test fun `110 xp per day follows the spec curve`() {
        val run = simulate(180, goodDay)
        println("110/day plan → levels by month ${run.levelsByMonth}, avg ${"%.1f".format(run.avgXpPerDay)} XP/day, ${run.credits} CR")
        assertThat(run.avgXpPerDay).isWithin(10.0).of(110.0)
        val target = listOf(9, 12, 15, 18, 20, 22)
        run.levelsByMonth.zip(target).forEach { (actual, expected) -> assertThat(actual).isIn(expected - 1..expected + 1) }
        assertThat(run.credits).isIn(7_000L..10_500L)
        assertThat(run.minHp).isEqualTo(100)
    }

    @Test fun `80 xp per day reaches about level 18 at six months`() {
        val run = simulate(180, lighterDay)
        println("80/day plan → levels by month ${run.levelsByMonth}, avg ${"%.1f".format(run.avgXpPerDay)} XP/day, ${run.credits} CR")
        assertThat(run.avgXpPerDay).isWithin(8.0).of(80.0)
        assertThat(run.levelsByMonth.last()).isIn(17..19)
    }

    @Test fun `a good normal day is 80 to 120 xp`() {
        val w = TestWorld()
        val day = w.dayN(40)
        w.goodDay(day, 40)
        val dayXp = w.effects.filter { it.kind == EffectKind.XP }.sumOf { it.amount }
        assertThat(dayXp).isIn(80L..120L)
    }

    @Test fun `curve formula alone matches the spec numbers`() {
        val levels = Levels(EconomyConfig().levelXpFactor)
        val at110 = (1..6).map { levels.levelFor(110L * 30 * it) }
        assertThat(at110).containsExactly(9, 12, 15, 18, 20, 22).inOrder()
        assertThat(levels.levelFor(80L * 180)).isEqualTo(18)
    }

    @Test fun `a sloppy month still never loses hero levels`() {
        val run = simulate(120) { day, i ->
            if (i % 3 != 0) goodDay(day, i) else { miss(day, Stat.DIS, Difficulty.MEDIUM, name = "Plan the day"); relapse(day); false }
        }
        assertThat(run.levelsByMonth).isInOrder()
        assertThat(run.minHp).isGreaterThan(0)
    }
}
