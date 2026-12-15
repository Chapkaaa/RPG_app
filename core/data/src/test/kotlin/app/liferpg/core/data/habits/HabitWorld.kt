package app.liferpg.core.data.habits

import app.liferpg.game.DayRollover
import app.liferpg.game.Difficulty
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.GameClock
import app.liferpg.game.GameEngine
import app.liferpg.game.GameEvent
import app.liferpg.game.HabitCompleted
import app.liferpg.game.HabitMissed
import app.liferpg.game.HeroState
import app.liferpg.game.Relapse
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat
import app.liferpg.game.key
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Habits + engine wired like the app: user actions create entries/events, closing days runs
 * [HabitsRollover] then `DayRollover` — the same order as `GameRepositoryImpl.catchUp`.
 */
class HabitWorld(val install: LocalDate = LocalDate.parse("2026-01-05") /* Monday */) {
    val clock = GameClock(ZoneOffset.UTC, 4)
    val engine = GameEngine(installDay = install)
    var state: HeroState = engine.initialState()
    val effects = mutableListOf<Effect>()
    val habits = mutableListOf<Habit>()
    val entries = mutableMapOf<String, MutableMap<LocalDate, HabitEntry>>()
    val occurrences = mutableMapOf<String, MutableList<RelapseRecord>>()
    var lastClosed: LocalDate = install.minusDays(1)
    private var seq = 0
    fun id(@Suppress("UNUSED_PARAMETER") t: Long = 0) = "x%07d".format(seq++)

    fun at(day: LocalDate, hour: Int = 12) = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    fun day(n: Int): LocalDate = install.plusDays(n.toLong())

    fun fire(e: GameEvent): List<Effect> {
        val s = engine.apply(state, e); state = s.state; effects += s.effects; return s.effects
    }

    fun positive(
        name: String, schedule: ScheduleType = ScheduleType.DAILY, target: Int = 1, strict: Boolean = true,
        diff: Difficulty = Difficulty.MEDIUM, startDay: LocalDate = install, weekdays: Set<java.time.DayOfWeek> = java.time.DayOfWeek.entries.toSet(),
    ) = Habit(id(), name, kind = HabitKind.POSITIVE, stat = Stat.STR, difficulty = diff, schedule = schedule, target = target,
        strict = strict, weekdays = weekdays, startedAt = at(startDay, 5), startDay = startDay).also { habits += it }

    fun quit(name: String, mode: QuitMode = QuitMode.QUIT, allowed: Int = 0, startedAt: Long = at(install, 9)) =
        Habit(id(), name, kind = HabitKind.NEGATIVE, stat = Stat.WIL, difficulty = Difficulty.MEDIUM, quitMode = mode,
            allowedPerWeek = allowed, startedAt = startedAt, startDay = clock.dayOf(startedAt)).also { habits += it }

    fun log(h: Habit, day: LocalDate, state: DayState) {
        val map = entries.getOrPut(h.id) { mutableMapOf() }
        val entry = HabitEntry(id(), h.id, day, state, at(day))
        map[day] = entry
        when (state) {
            DayState.DONE -> fire(HabitCompleted(entry.id, at(day), day.toString(), h.id, h.name, h.stat, h.difficulty, HabitRules.streakForCompletion(h, map, day)))
            DayState.FAILED -> if (h.strict) fire(HabitMissed(entry.id, at(day, 22), day.toString(), h.id, h.name, h.stat, h.difficulty, explicit = true))
            DayState.SKIPPED -> Unit
        }
    }

    /** Logs a slip/use; returns true if it was a relapse for the engine. */
    fun slip(h: Habit, atMillis: Long, sev: RelapseSeverity = RelapseSeverity.MINOR): Boolean {
        val list = occurrences.getOrPut(h.id) { mutableListOf() }
        val counts = QuitRules.isOverAllowance(h, list, atMillis, clock)
        val d = clock.dayOf(atMillis)
        list += RelapseRecord(id(), h.id, atMillis, d, sev, withinAllowance = !counts)
        if (counts) fire(Relapse(id(), atMillis, d.toString(), h.id, h.name, h.stat, h.difficulty, sev))
        return counts
    }

    /** Closes every day up to [through] (catch-up), exactly like the repository. */
    fun closeThrough(through: LocalDate): List<Effect> {
        val out = mutableListOf<Effect>()
        var d = lastClosed.plusDays(1)
        while (!d.isAfter(through)) {
            val generated = HabitsRollover.eventsFor(d, habits, { entries[it].orEmpty() }, { occurrences[it].orEmpty() }, clock, ::id)
            val allDone = HabitsRollover.allDone(d, habits) { entries[it].orEmpty() }
            val stamp = clock.closingStamp(d)
            (generated + DayRollover(id(), stamp, d.toString(), allDone)).sortedBy { it.key }.forEach { out += fire(it) }
            lastClosed = d
            d = d.plusDays(1)
        }
        return out
    }
}

fun List<Effect>.hp() = filter { it.kind == EffectKind.HP }.sumOf { it.amount }
fun List<Effect>.missHp() = filter { it.kind == EffectKind.HP && (it.reason == app.liferpg.game.Reason.HABIT_MISSED || it.reason == app.liferpg.game.Reason.HABIT_FAILED) }.sumOf { it.amount }
fun List<Effect>.count(r: app.liferpg.game.Reason) = filter { it.reason == r && (it.kind == EffectKind.XP || it.kind == EffectKind.NOTE || it.kind == EffectKind.REST_TOKEN || it.kind == EffectKind.HP) }.map { it.eventId to it.sourceName }.distinct().size
