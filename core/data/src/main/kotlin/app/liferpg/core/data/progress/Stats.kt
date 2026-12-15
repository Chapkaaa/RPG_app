package app.liferpg.core.data.progress

import app.liferpg.core.data.db.NoteEntity
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.finance.DateRange
import app.liferpg.core.data.finance.TxType
import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.HabitEntry
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitRules
import app.liferpg.core.data.habits.HabitsOverview
import app.liferpg.core.data.habits.RelapseRecord
import app.liferpg.core.data.tasks.Task
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.Levels
import app.liferpg.game.Stat
import java.time.LocalDate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.time.ZoneId

/** Stats period selector (spec §9). */
enum class StatsPeriod(val days: Int?) { D7(7), D30(30), D90(90), ALL(null) }

/** Everything the Stats screen shows, for one period. All numbers are plain counts or minor units. */
data class StatsSnapshot(
    val period: StatsPeriod,
    val from: LocalDate,
    val to: LocalDate,
    // notes
    val notesCreated: Int,
    val wordsWritten: Long,
    // tasks
    val tasksCompleted: Int,
    // habits
    val habitDue: Int,
    val habitDone: Int,
    val goodHabits: Int,
    val badHabits: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val relapses: Int,
    val longestCleanMillis: Long,
    // money (base currency)
    val currency: String,
    val moneyIn: Long,
    val moneyOut: Long,
    val expensesByCategory: List<Pair<String, Long>>,
    // XP and levels
    val xpPerDay: List<Pair<LocalDate, Long>>,
    val totalXpInPeriod: Long,
    val statLevels: Map<Stat, Int>,
    /** (day, level) at the end of each day the level changed, plus the period start. */
    val levelHistory: List<Pair<LocalDate, Int>>,
) {
    /** Completion rate in permille (0..1000), or null if nothing was due. */
    val completionPermille: Int? get() = if (habitDue == 0) null else (habitDone * 1000 / habitDue)
    val moneyNet: Long get() = moneyIn - moneyOut
}

/** Inputs, already loaded from the ledger and the module tables. */
data class StatsInput(
    val today: LocalDate,
    val installDay: LocalDate,
    val zone: ZoneId,
    val effects: List<Effect>,
    val totalXpNow: Long,
    val statXpNow: Map<Stat, Long>,
    val habits: List<Habit>,
    val entries: List<HabitEntry>,
    val relapses: List<RelapseRecord>,
    val overview: HabitsOverview,
    val tasks: List<Task>,
    val notes: List<NoteEntity>,
    val finance: FinanceData?,
)

/** Stats across all modules (spec §9), computed from the ledger and module tables. Pure. */
object StatsCalculator {

    fun range(period: StatsPeriod, today: LocalDate, installDay: LocalDate): DateRange {
        val from = period.days?.let { today.minusDays(it - 1L) } ?: installDay
        return DateRange(minOf(from, today), today)
    }

    fun compute(input: StatsInput, period: StatsPeriod, levels: Levels): StatsSnapshot {
        val r = range(period, input.today, input.installDay)
        fun dayOfMillis(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(input.zone).toLocalDate()

        // ---- notes: notes that appeared in the index during the period (made in the app or in
        // Obsidian; the same count the hub shows for all time) and words in notes edited in the period
        val live = input.notes.filter { it.deletedAt == null }
        val notesCreated = if (period == StatsPeriod.ALL) live.size else live.count { dayOfMillis(it.createdAt) in r }
        val words = if (period == StatsPeriod.ALL) live.sumOf { it.words.toLong() }
        else live.filter { dayOfMillis(it.fileModified) in r }.sumOf { it.words.toLong() }

        // ---- tasks
        val tasksDone = input.tasks.count { it.done && it.completedDay != null && it.completedDay in r }

        // ---- habits: day-scheduled positive habits, days up to yesterday (today is still open)
        val byHabit = input.entries.groupBy { it.habitId }.mapValues { (_, l) -> l.associateBy { it.day } }
        var due = 0
        var done = 0
        val lastClosed = input.today.minusDays(1)
        for (h in input.habits.filter { it.kind == HabitKind.POSITIVE && !it.archived }) {
            var d = maxOf(r.start, h.startDay)
            while (!d.isAfter(minOf(r.end, lastClosed))) {
                if (HabitRules.isScheduled(h, d)) {
                    when (byHabit[h.id]?.get(d)?.state) {
                        DayState.DONE -> { due++; done++ }
                        DayState.SKIPPED -> Unit // rest day: neither due nor missed
                        else -> due++
                    }
                }
                d = d.plusDays(1)
            }
        }
        val cards = input.overview.cards.filter { !it.habit.archived }
        val relapses = input.relapses.count { it.counts && it.day in r }
        val longestClean = cards.mapNotNull { it.quit?.bestMillis }.maxOrNull() ?: 0L

        // ---- money
        val fin = input.finance
        val moneyIn = fin?.let { FinanceRules.categoryTotals(it.transactions, TxType.INCOME, r, it.rates).values.sum() } ?: 0L
        val moneyOut = fin?.let { FinanceRules.categoryTotals(it.transactions, TxType.EXPENSE, r, it.rates).values.sum() } ?: 0L
        val byCategory = fin?.let { d ->
            FinanceRules.rollUp(FinanceRules.categoryTotals(d.transactions, TxType.EXPENSE, r, d.rates), d.categories)
                .entries.sortedByDescending { it.value }.map { (id, v) -> (d.category(id)?.name ?: id) to v }
        }.orEmpty()

        // ---- XP per day and level history (from the ledger's effects)
        val xpEffects = input.effects.filter { it.kind == EffectKind.XP }
        val xpByDay = xpEffects.groupBy { LocalDate.parse(it.day) }.mapValues { (_, l) -> l.sumOf { it.amount } }
        val days = generateSequence(r.start) { it.plusDays(1) }.takeWhile { !it.isAfter(r.end) }.toList()
        val xpPerDay = days.map { it to (xpByDay[it] ?: 0L) }
        val xpBefore = xpByDay.filterKeys { it.isBefore(r.start) }.values.sum()
        var running = xpBefore
        val history = mutableListOf(r.start to levels.levelFor(xpBefore))
        for (d in days) {
            running += xpByDay[d] ?: 0
            val l = levels.levelFor(running)
            if (l != history.last().second) history += d to l
        }

        return StatsSnapshot(
            period = period, from = r.start, to = r.end,
            notesCreated = notesCreated, wordsWritten = words,
            tasksCompleted = tasksDone,
            habitDue = due, habitDone = done,
            goodHabits = cards.count { it.habit.kind == HabitKind.POSITIVE },
            badHabits = cards.count { it.habit.kind == HabitKind.NEGATIVE },
            currentStreak = cards.maxOfOrNull { it.streak.current } ?: 0,
            bestStreak = cards.maxOfOrNull { it.streak.best } ?: 0,
            relapses = relapses, longestCleanMillis = longestClean,
            currency = fin?.rates?.base ?: "UAH", moneyIn = moneyIn, moneyOut = moneyOut, expensesByCategory = byCategory,
            xpPerDay = xpPerDay, totalXpInPeriod = xpPerDay.sumOf { it.second },
            statLevels = Stat.entries.associateWith { levels.levelFor(input.statXpNow[it] ?: 0) },
            levelHistory = history,
        )
    }
}

/** Loads the inputs and computes [StatsSnapshot]s (Stats and Season recap screens). */
class StatsRepository @javax.inject.Inject constructor(
    private val game: app.liferpg.core.data.game.GameRepository,
    private val habits: app.liferpg.core.data.habits.HabitsRepository,
    private val tasks: app.liferpg.core.data.tasks.TasksRepository,
    private val notes: app.liferpg.core.data.db.NotesDao,
    private val finance: app.liferpg.core.data.finance.FinanceRepository,
    private val time: app.liferpg.core.data.common.TimeProvider,
) {
    suspend fun input(): StatsInput {
        val hero = game.hero.filterNotNull().first()
        val (h, e, r) = habits.history()
        return StatsInput(
            today = hero.today, installDay = hero.installDay, zone = time.zone(),
            effects = game.effectsSince(hero.installDay.toString()),
            totalXpNow = hero.state.totalXp, statXpNow = hero.state.statXp,
            habits = h, entries = e, relapses = r,
            overview = habits.overview.first(),
            tasks = tasks.tasks.first(),
            notes = notes.liveNotes(),
            finance = kotlinx.coroutines.withTimeoutOrNull(3_000) { finance.data.first() },
        )
    }

    suspend fun compute(period: StatsPeriod): StatsSnapshot = StatsCalculator.compute(input(), period, game.levels)
}
