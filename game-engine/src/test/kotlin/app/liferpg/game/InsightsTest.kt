package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class InsightsTest {
    @Test fun `top source per stat with streak and level delta`() {
        val w = TestWorld()
        val start = w.dayN(3)
        for (i in 0 until 14) {
            val day = start.plusDays(i.toLong())
            w.habit(day, Stat.STR, Difficulty.HARD, streak = i + 1, name = "Push-ups")
            if (i % 2 == 0) w.task(day, Stat.STR, Difficulty.EASY)
        }
        val today = start.plusDays(13)
        val ins = Insights.compute(w.effects, today, 14, w.state.statXp, w.engine.levels)
        val str = ins.single { it.stat == Stat.STR }
        assertThat(str.topSourceName).isEqualTo("Push-ups")
        assertThat(str.topSourceCount).isEqualTo(14)
        assertThat(str.topSourceStreak).isEqualTo(14)
        assertThat(str.levelDelta).isGreaterThan(0)
        assertThat(str.netXp).isEqualTo(w.stat(Stat.STR))
        assertThat(ins.single { it.stat == Stat.WLT }.topSourceName).isNull()
    }

    @Test fun `roadmap months and reached steps`() {
        val w = TestWorld()
        val p = Roadmap.progress(EconomyConfig(), w.installDay, w.installDay.plusDays(65), heroLevel = 12)
        assertThat(p.currentMonth).isEqualTo(3)
        assertThat(p.steps.filter { it.reached }.map { it.step.month }).containsExactly(1, 2)
        assertThat(p.steps.single { it.isCurrent }.step.month).isEqualTo(3)
        assertThat(Roadmap.progress(EconomyConfig(), w.installDay, w.installDay.plusDays(400), 30).currentMonth).isEqualTo(6)
    }
}
