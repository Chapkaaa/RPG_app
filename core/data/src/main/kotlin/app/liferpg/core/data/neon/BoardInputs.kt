package app.liferpg.core.data.neon

import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.tasks.Task
import app.liferpg.game.BoardInput
import app.liferpg.game.BoardSource
import app.liferpg.game.GameClock
import app.liferpg.game.HeroState
import java.time.LocalDate

object BoardInputs {
    /** Board input from live app data (pure; JVM-tested). */
    fun from(state: HeroState, today: LocalDate, habits: List<Habit>, tasks: List<Task>): BoardInput? {
        val legend = state.legend ?: return null
        val live = habits.filter { !it.archived }
        val open = tasks.filter { !it.done && it.parentId == null }
        val vowIds = legend.vows.flatMap { it.habitIds }.toSet()
        val shadows = legend.shadows.mapNotNull { Shadow.byId(it) }
        val trackers = live.filter { it.kind == HabitKind.NEGATIVE }.filter { h ->
            val n = h.name.lowercase()
            shadows.any { s -> s.keywords.any { it in n } }
        }
        val oldest = open.minWithOrNull(compareBy<Task> { it.createdAt }.thenBy { it.id })
        return BoardInput(
            weekId = GameClock.weekId(today),
            monday = GameClock.mondayOf(today),
            legend = legend,
            tallies = state.pastTallies,
            lastWeekTemplates = state.lastBoardTemplates,
            usedStats = (live.flatMap { it.allStats } + open.flatMap { it.allStats }).toSet(),
            vowHabits = live.filter { it.id in vowIds && it.kind == HabitKind.POSITIVE }.sortedBy { it.id }.map { BoardSource(it.id, it.name, it.allStats) },
            shadowTrackers = trackers.sortedBy { it.id }.map { BoardSource(it.id, it.name, it.allStats) },
            oldestTask = oldest?.let { BoardSource(it.id, it.title, it.allStats) },
        )
    }
}
