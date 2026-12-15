package app.liferpg.game

import java.time.LocalDate
import java.time.ZoneOffset

/** Builds events on a fixed calendar (UTC, rollover 04:00) and feeds them through the engine. */
class TestWorld(
    val installDay: LocalDate = LocalDate.parse("2026-01-05"), // a Monday
    /** Rule tests run without achievement rewards; AchievementsTest turns them on. */
    config: EconomyConfig = EconomyConfig(achievementRewards = false),
) {
    val clock = GameClock(ZoneOffset.UTC, 4)
    val engine = GameEngine(config, installDay)
    var state: HeroState = engine.initialState()
    val effects = mutableListOf<Effect>()
    val events = mutableListOf<GameEvent>()
    private var seq = 0

    fun id() = "e%06d".format(seq++)

    /** Millis at [hour]:[minute] (local) on calendar date [date]. */
    fun at(date: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        date.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    fun dayN(n: Int): LocalDate = installDay.plusDays(n.toLong())

    /** Apply and return this event's effects. */
    fun fire(e: GameEvent): List<Effect> {
        events += e
        val step = engine.apply(state, e)
        state = step.state
        effects += step.effects
        return step.effects
    }

    fun d(day: LocalDate) = day.toString()

    fun habit(day: LocalDate, stat: Stat = Stat.STR, diff: Difficulty = Difficulty.MEDIUM, streak: Int = 1, name: String = "Push-ups", hour: Int = 12) =
        fire(HabitCompleted(id(), at(day, hour), d(day), "h-$name", name, stat, diff, streak))

    fun miss(day: LocalDate, stat: Stat = Stat.STR, diff: Difficulty = Difficulty.MEDIUM, name: String = "Push-ups", explicit: Boolean = false) =
        fire(HabitMissed(id(), clock.closingStamp(day), d(day), "h-$name", name, stat, diff, explicit))

    fun relapse(day: LocalDate, sev: RelapseSeverity = RelapseSeverity.MINOR, diff: Difficulty = Difficulty.MEDIUM, hour: Int = 20) =
        fire(Relapse(id(), at(day, hour), d(day), "q-smoke", "Smoking", Stat.WIL, diff, sev))

    fun task(day: LocalDate, stat: Stat = Stat.DIS, diff: Difficulty = Difficulty.MEDIUM, overdue: Boolean = false, parent: Boolean = false, hour: Int = 13) =
        fire(TaskCompleted(id(), at(day, hour), d(day), "t-${seq}", "Task", stat, diff, overdue, parent))

    fun noteCreated(day: LocalDate, hour: Int = 14) = fire(NoteCreated(id(), at(day, hour), d(day), "n-$seq", "Note"))
    fun dailyNote(day: LocalDate, words: Int = 120, hour: Int = 22) = fire(DailyNoteWritten(id(), at(day, hour), d(day), "daily-$day", words))
    fun tx(day: LocalDate, hour: Int = 15) = fire(TransactionLogged(id(), at(day, hour), d(day), "tx-$seq"))

    fun cleanDay(day: LocalDate, days: Int, diff: Difficulty = Difficulty.MEDIUM) =
        fire(CleanDayElapsed(id(), clock.closingStamp(day), d(day), "q-smoke", "Smoking", Stat.WIL, diff, days))

    fun rollover(day: LocalDate, allHabitsDone: Boolean? = null) =
        fire(DayRollover(id(), clock.closingStamp(day), d(day), allHabitsDone))

    fun hp() = state.hp
    fun stat(s: Stat) = state.statXp.getValue(s)
    fun level() = engine.levels.levelFor(state.totalXp)

    /** Sets HP directly via relapses after the grace period (helper for low-HP tests). */
    fun drainHpTo(target: Int, day: LocalDate) {
        while (state.hp - 25 >= target) relapse(day, RelapseSeverity.MAJOR)
        while (state.hp - 10 >= target) relapse(day, RelapseSeverity.MINOR)
    }
}

fun List<Effect>.xp(): Long = filter { it.kind == EffectKind.XP }.sumOf { it.amount }
fun List<Effect>.credits(): Long = filter { it.kind == EffectKind.CREDITS }.sumOf { it.amount }
fun List<Effect>.hp(): Long = filter { it.kind == EffectKind.HP }.sumOf { it.amount }
fun List<Effect>.statXp(s: Stat): Long = filter { it.kind == EffectKind.STAT_XP && it.stat == s }.sumOf { it.amount }
