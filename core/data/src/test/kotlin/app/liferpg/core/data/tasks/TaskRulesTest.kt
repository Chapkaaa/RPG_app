package app.liferpg.core.data.tasks

import app.liferpg.game.EffectKind
import app.liferpg.game.GameClock
import app.liferpg.game.GameEngine
import app.liferpg.game.Stat
import app.liferpg.game.SubtaskCompleted
import app.liferpg.game.TaskCompleted
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class TaskRulesTest {
    private val clock = GameClock(ZoneOffset.UTC, 4)
    private val day = LocalDate.parse("2026-03-10")
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun t(id: String, parent: String? = null, p: Priority = Priority.NORMAL, due: LocalDate? = null, mins: Int? = null, done: Boolean = false) =
        Task(id, "inbox", parent, "T$id", dueDay = due, dueMinutes = mins, priority = p, status = if (done) TaskStatus.DONE else TaskStatus.TODO, createdAt = id.hashCode().toLong())

    @Test fun `priority maps to difficulty and base xp`() {
        val engine = GameEngine(app.liferpg.game.EconomyConfig(achievementRewards = false), installDay = day.minusDays(30))
        val xp = Priority.entries.map { p ->
            val e = TaskRules.completionEvent(t("a", p = p), emptyList(), "e$p", at(day, 12), clock)
            engine.apply(engine.initialState(), e).effects.filter { it.kind == EffectKind.XP }.sumOf { it.amount }
        }
        assertThat(xp).containsExactly(5L, 10L, 20L, 40L).inOrder()
    }

    @Test fun `overdue - date only uses the game day, date+time uses the instant`() {
        val dateOnly = t("a", due = day)
        assertThat(TaskRules.isOverdue(dateOnly, at(day, 23), clock)).isFalse()
        assertThat(TaskRules.isOverdue(dateOnly, at(day.plusDays(1), 2), clock)).isFalse() // 02:00 still counts for the due day
        assertThat(TaskRules.isOverdue(dateOnly, at(day.plusDays(1), 5), clock)).isTrue()
        val timed = t("b", due = day, mins = 18 * 60)
        assertThat(TaskRules.isOverdue(timed, at(day, 17, 59), clock)).isFalse()
        assertThat(TaskRules.isOverdue(timed, at(day, 18, 1), clock)).isTrue()
        assertThat(TaskRules.isOverdue(t("c"), at(day.plusDays(9), 12), clock)).isFalse()
    }

    @Test fun `parent bonus needs every descendant done, at depth 3 too`() {
        val all = listOf(t("p"), t("c1", "p", done = true), t("c2", "p", done = true), t("g1", "c2", done = true), t("gg", "g1", done = false))
        assertThat(TaskRules.allSubtasksDone(all[0], all)).isFalse()
        val done = all.map { if (it.id == "gg") it.copy(status = TaskStatus.DONE) else it }
        assertThat(TaskRules.allSubtasksDone(done[0], done)).isTrue()
        assertThat(TaskRules.allSubtasksDone(t("leaf"), done)).isFalse() // no subtasks → no bonus
        assertThat(TaskRules.depthOf(done.single { it.id == "gg" }, done)).isEqualTo(3)
    }

    @Test fun `completion events carry overdue and bonus, nested tasks are subtasks`() {
        val all = listOf(t("p", p = Priority.URGENT, due = day), t("c", "p", done = true), t("g", "c", p = Priority.HIGH, done = false))
        val top = TaskRules.completionEvent(all[0], all, "x", at(day.plusDays(2), 12), clock) as TaskCompleted
        assertThat(top.overdue).isTrue()
        assertThat(top.allSubtasksDone).isFalse() // grandchild open
        val sub = TaskRules.completionEvent(all[2], all, "y", at(day, 12), clock)
        assertThat(sub).isInstanceOf(SubtaskCompleted::class.java)
        // engine: +20 % parent bonus and 50 % late, both on the same parent
        val engine = GameEngine(app.liferpg.game.EconomyConfig(achievementRewards = false), installDay = day.minusDays(30))
        val doneAll = all.map { it.copy(status = TaskStatus.DONE) }
        val ev = TaskRules.completionEvent(all[0], doneAll, "z", at(day.plusDays(2), 12), clock)
        val xp = engine.apply(engine.initialState(), ev).effects.filter { it.kind == EffectKind.XP }.sumOf { it.amount }
        assertThat(xp).isEqualTo(24) // 40 × 1.2 × 0.5
    }

    @Test fun `views, filters, search and sorting`() {
        val all = listOf(
            t("a", due = day.minusDays(1)), t("b", due = day, p = Priority.URGENT), t("c", due = day.plusDays(3)),
            t("d"), t("e", done = true).copy(completedAt = 5), t("f", "d", due = day).copy(title = "Buy milk"),
            t("g", due = day).copy(stat = Stat.INT, tagIds = listOf("tag1")),
        )
        val now = at(day, 12)
        fun ids(f: TaskFilter) = TaskRules.tree(all, f, day, now, clock).map { it.task.id }
        assertThat(ids(TaskFilter(TaskView.TODAY))).containsExactly("a", "b", "d", "g") // d via its due subtask
        // today first (b, d via subtask, g), then overdue (a); All adds later (c)
        assertThat(ids(TaskFilter(TaskView.TODAY))).containsExactly("b", "d", "g", "a").inOrder()
        assertThat(ids(TaskFilter(TaskView.ALL))).containsExactly("b", "d", "g", "a", "c").inOrder()
        assertThat(TaskView.entries.first()).isEqualTo(TaskView.ALL)
        assertThat(ids(TaskFilter(TaskView.UPCOMING))).containsExactly("c")
        assertThat(ids(TaskFilter(TaskView.DONE))).containsExactly("e")
        assertThat(ids(TaskFilter(TaskView.ALL, stat = Stat.INT))).containsExactly("g")
        assertThat(ids(TaskFilter(TaskView.ALL, tagId = "tag1"))).containsExactly("g")
        assertThat(ids(TaskFilter(TaskView.ALL, query = "milk"))).containsExactly("d")
        assertThat(ids(TaskFilter(TaskView.TODAY, sort = TaskSort.PRIORITY)).first()).isEqualTo("b")
        assertThat(TaskRules.tree(all, TaskFilter(TaskView.TODAY), day, now, clock).single { it.task.id == "a" }.overdue).isTrue()
        assertThat(TaskRules.openToday(all, day)).isEqualTo(4) // a, b, f, g
    }
}
