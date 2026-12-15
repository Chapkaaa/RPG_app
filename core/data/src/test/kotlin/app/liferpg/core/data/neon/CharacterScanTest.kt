package app.liferpg.core.data.neon

import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.HabitWorld
import app.liferpg.core.data.tasks.Task
import app.liferpg.core.data.tasks.TaskStatus
import app.liferpg.game.CharacterConfig
import app.liferpg.game.Origin
import app.liferpg.game.Stat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CharacterScanTest {
    private val w = HabitWorld()
    private val cfg = CharacterConfig()

    private fun scan(todayN: Int, statXp: Map<Stat, Long> = emptyMap(), tasks: List<Task> = emptyList()) = CharacterScanner.scan(
        today = w.day(todayN), installDay = w.install, statXp = statXp, habits = w.habits,
        entries = w.entries.values.flatMap { it.values }, tasks = tasks, notes = 3, effects = w.effects, cfg = cfg,
    )

    @Test fun `a new user gets a clean slate, harmony and no vows`() {
        val s = scan(0)
        assertThat(s.isNewUser).isTrue()
        assertThat(s.recommendedOrigin).isEqualTo(Origin.CLEAN_SLATE)
        assertThat(s.recommendedClass).isNull()
        assertThat(s.vowCandidates).isEmpty()
    }

    @Test fun `long history, many habits or many tasks recommend the veteran origin`() {
        assertThat(scan(61).recommendedOrigin).isEqualTo(Origin.VETERAN)
        repeat(31) { w.positive("h$it") }
        assertThat(scan(1).recommendedOrigin).isEqualTo(Origin.VETERAN)
    }

    @Test fun `veteran by closed tasks`() {
        val done = List(501) { Task("t$it", "l", title = "T", status = TaskStatus.DONE) }
        assertThat(scan(1, tasks = done).recommendedOrigin).isEqualTo(Origin.VETERAN)
        assertThat(scan(1, tasks = done).tasksDone).isEqualTo(501)
    }

    @Test fun `class follows the clearly strongest stat, harmony when two are close`() {
        assertThat(scan(1, mapOf(Stat.DIS to 500L, Stat.STR to 100L)).recommendedClass).isEqualTo(Stat.DIS)
        assertThat(scan(1, mapOf(Stat.DIS to 500L, Stat.STR to 450L)).recommendedClass).isNull()
    }

    @Test fun `vow candidates are the most-done live habits, with endowed votes from the last 30 days`() {
        val a = w.positive("Sleep"); val b = w.positive("Gym"); val c = w.positive("Archived"); w.positive("Never")
        (0..9).forEach { w.log(a, w.day(20 + it), DayState.DONE) }
        (0..2).forEach { w.log(b, w.day(25 + it), DayState.DONE) }
        w.log(c, w.day(29), DayState.DONE)
        w.habits[w.habits.indexOf(c)] = c.copy(archived = true)
        val s = scan(30)
        assertThat(s.vowCandidates.map { it.habit.name }).containsExactly("Sleep", "Gym").inOrder()
        assertThat(s.vowCandidates.first().startingVotes).isEqualTo(10)
        assertThat(s.allHabits.map { it.habit.name }).containsExactly("Gym", "Never", "Sleep").inOrder()
    }

    @Test fun `quit trackers named like a shadow are suggested`() {
        w.quit("Нічний скрол"); w.quit("Smoking")
        val s = scan(1)
        assertThat(s.suggestedShadows).containsExactly(Shadow.SCROLL, Shadow.SUBSTANCE)
        assertThat(s.quitTrackers).isEqualTo(2)
    }

    @Test fun `quick draft takes every recommendation`() {
        val a = w.positive("Sleep"); w.log(a, w.day(1), DayState.DONE)
        val s = scan(2, mapOf(Stat.STR to 100L))
        val vows = s.vowCandidates.take(cfg.vowsMax).map { listOf(it.habit.id) }
        assertThat(vows).containsExactly(listOf(a.id))
    }
}
