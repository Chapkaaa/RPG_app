package app.liferpg.core.data.neon

import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.tasks.Task
import app.liferpg.core.data.tasks.TaskStatus
import app.liferpg.game.Difficulty
import app.liferpg.game.HeroState
import app.liferpg.game.Legend
import app.liferpg.game.Origin
import app.liferpg.game.Stat
import app.liferpg.game.Vow
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class BoardInputsTest {
    private val today = LocalDate.parse("2026-12-16")
    private val legend = Legend(Origin.VETERAN, Stat.DIS, listOf("scroll"), listOf(Vow("v1", listOf("gym"))), 6, app.liferpg.game.Address.NEUTRAL, "", 1L, "2026-12-01", 0L)

    @Test fun `no legend, no board`() {
        assertThat(BoardInputs.from(HeroState(hp = 100), today, emptyList(), emptyList())).isNull()
    }

    @Test fun `vow habits, shadow trackers, oldest open task and used stats come from live data`() {
        val habits = listOf(
            Habit("gym", "Gym", kind = HabitKind.POSITIVE, stat = Stat.STR, difficulty = Difficulty.MEDIUM, startedAt = 0, startDay = today),
            Habit("tt", "Тікток до ночі", kind = HabitKind.NEGATIVE, stat = Stat.WIL, difficulty = Difficulty.MEDIUM, startedAt = 0, startDay = today),
            Habit("old", "Read", kind = HabitKind.POSITIVE, stat = Stat.INT, difficulty = Difficulty.EASY, startedAt = 0, startDay = today, archived = true),
        )
        val tasks = listOf(
            Task("t2", "l", title = "New", createdAt = 20, stat = Stat.WLT),
            Task("t1", "l", title = "Taxes", createdAt = 10, stat = Stat.WLT),
            Task("t0", "l", title = "Done", createdAt = 1, status = TaskStatus.DONE),
        )
        val input = BoardInputs.from(HeroState(hp = 100, legend = legend), today, habits, tasks)!!
        assertThat(input.weekId).isEqualTo("2026-W51")
        assertThat(input.vowHabits.map { it.id }).containsExactly("gym")
        assertThat(input.shadowTrackers.map { it.id }).containsExactly("tt")
        assertThat(input.oldestTask!!.id).isEqualTo("t1")
        assertThat(input.usedStats).containsExactly(Stat.STR, Stat.WIL, Stat.WLT)
    }
}
