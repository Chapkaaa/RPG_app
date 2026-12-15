package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GameJsonTest {
    @Test fun `every event round-trips through json with a stable type tag`() {
        val w = TestWorld()
        val d = w.dayN(4)
        val ds = d.toString()
        val events = listOf(
            HabitCompleted("a", 1, ds, "h", "Push-ups", Stat.STR, Difficulty.EASY, 3),
            HabitMissed("b", 2, ds, "h", "Push-ups", Stat.STR, Difficulty.EASY, explicit = true),
            HabitSkipped("c", 3, ds, "h", "Push-ups"),
            Relapse("d", 4, ds, "q", "Smoking", Stat.WIL, Difficulty.MEDIUM, RelapseSeverity.MAJOR, "stress"),
            CleanDayElapsed("e", 5, ds, "q", "Smoking", Stat.WIL, Difficulty.MEDIUM, 7),
            TaskCompleted("f", 6, ds, "t", "Tax", Stat.DIS, Difficulty.HARD, overdue = true, allSubtasksDone = true),
            SubtaskCompleted("g", 7, ds, "s", "Sub", Stat.DIS, Difficulty.TRIVIAL),
            NoteCreated("h", 8, ds, "n", "Idea"),
            DailyNoteWritten("i", 9, ds, "dn", 120),
            TransactionLogged("j", 10, ds, "tx"),
            BudgetKept("k", 11, ds, "c", "Food", "2026-01"),
            SavingsGoalReached("l", 12, ds, "g", "Laptop"),
            DayRollover("m", 13, ds, true),
            AchievementUnlocked("n", 14, ds, "first", 50, 100),
            ItemPurchased("o", 15, ds, "jacket", 400),
            VacationScheduled("p", 16, ds, ds, ds),
            RestTokenApplied("q", 17, ds, "b"),
            VacationCancelled("r", 18, ds, ds, ds),
            SubtaskCompleted("s", 19, ds, "s2", "Sub", Stat.DIS, Difficulty.EASY, allSubtasksDone = true),
        )
        events.forEach { e ->
            val text = GameJson.encode(e)
            assertThat(GameJson.decodeOrNull(text)).isEqualTo(e)
            assertThat(text).contains("\"type\":\"${e.typeTag}\"")
        }
        assertThat(events.map { it.typeTag }.toSet()).hasSize(events.map { it::class }.toSet().size)
        assertThat(DayRollover("m", 1, ds).typeTag).isEqualTo("day_rollover")
    }

    @Test fun `unknown future event types are skipped, state round-trips`() {
        assertThat(GameJson.decodeOrNull("""{"type":"from_the_future","id":"x","occurredAt":1,"day":"2026-01-01"}""")).isNull()
        val w = TestWorld()
        w.habit(w.dayN(4)); w.relapse(w.dayN(4)); w.miss(w.dayN(5))
        assertThat(GameJson.decodeState(GameJson.encodeState(w.state))).isEqualTo(w.state)
    }
}
