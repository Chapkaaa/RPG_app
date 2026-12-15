package app.liferpg.core.data.habits

import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import java.time.LocalDate

/**
 * Everything the habits module contributes when game day [day] closes: misses for positive
 * habits whose period ended unmet, clean-day rewards for negative habits, and the "all habits
 * done" opinion for the On fire buff. Pure: the Room-backed contributor only loads the data.
 */
object HabitsRollover {
    fun eventsFor(
        day: LocalDate,
        habits: List<Habit>,
        entriesOf: (String) -> Map<LocalDate, HabitEntry>,
        occurrencesOf: (String) -> List<RelapseRecord>,
        clock: GameClock,
        newId: (Long) -> String,
    ): List<GameEvent> = habits.filter { !it.archived }.flatMap { h ->
        when (h.kind) {
            HabitKind.POSITIVE -> HabitRules.closeDay(h, day, entriesOf(h.id), clock, newId)
            HabitKind.NEGATIVE -> QuitRules.expectedCleanDays(h, occurrencesOf(h.id), day, day, clock, newId)
        }
    }

    fun allDone(day: LocalDate, habits: List<Habit>, entriesOf: (String) -> Map<LocalDate, HabitEntry>): Boolean? =
        HabitRules.allDone(habits, day, entriesOf)
}
