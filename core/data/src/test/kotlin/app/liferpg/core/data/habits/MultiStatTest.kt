package app.liferpg.core.data.habits

import app.liferpg.core.data.tasks.Task
import app.liferpg.core.data.tasks.TaskFilter
import app.liferpg.core.data.tasks.TaskRules
import app.liferpg.core.data.tasks.TaskView
import app.liferpg.game.Stat
import app.liferpg.game.eventStats
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MultiStatTest {
    @Test fun `stats column round-trips, one stat stores nothing extra`() {
        assertThat(encodeStats(listOf(Stat.DIS))).isEmpty()
        assertThat(encodeStats(listOf(Stat.DIS, Stat.WLT))).isEqualTo("DIS,WLT")
        assertThat(decodeStats("DIS,WLT")).containsExactly(Stat.DIS, Stat.WLT).inOrder()
        assertThat(decodeStats("")).isEmpty()
        assertThat(decodeStats("DIS,NOPE")).containsExactly(Stat.DIS)
    }

    @Test fun `old rows without stats count for their single stat`() {
        val t = Task(id = "t", listId = "l", title = "x", stat = Stat.INT)
        assertThat(t.allStats).containsExactly(Stat.INT)
        assertThat(eventStats(t.stat, t.stats)).isEmpty() // event JSON unchanged for single-stat items
        val multi = t.copy(stat = Stat.DIS, stats = listOf(Stat.DIS, Stat.WLT))
        assertThat(eventStats(multi.stat, multi.stats)).containsExactly(Stat.DIS, Stat.WLT)
    }

    @Test fun `stat filter matches any of the task's stats`() {
        val t = Task(id = "t", listId = "l", title = "x", stat = Stat.DIS, stats = listOf(Stat.DIS, Stat.WLT))
        assertThat(TaskRules.matches(t, TaskFilter(view = TaskView.ALL, stat = Stat.WLT))).isTrue()
        assertThat(TaskRules.matches(t, TaskFilter(view = TaskView.ALL, stat = Stat.STR))).isFalse()
    }
}
