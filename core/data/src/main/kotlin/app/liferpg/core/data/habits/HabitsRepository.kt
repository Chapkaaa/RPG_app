package app.liferpg.core.data.habits

import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.HabitDao
import app.liferpg.core.data.db.HabitEntryEntity
import app.liferpg.core.data.db.RelapseEntity
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.RolloverContributor
import app.liferpg.game.CleanDayElapsed
import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import app.liferpg.game.HabitCompleted
import app.liferpg.game.HabitMissed
import app.liferpg.game.HabitSkipped
import app.liferpg.game.Relapse
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.typeTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

/** One row of the habits list. */
data class HabitCard(
    val habit: Habit,
    val todayState: DayState?,
    /** Daily/weekday habit due today (counts for "3/5 today"). */
    val dueToday: Boolean,
    val streak: StreakInfo,
    /** Last 7 days ending today, oldest first. */
    val week: List<Cell>,
    /** Flexible habits: done (incl. rest days) / required in the current week or month. */
    val periodProgress: Pair<Int, Int>?,
    val completionRate: Float?,
    /** Negative habits: when the clean counter last reset + stats. */
    val quitResetAt: Long?,
    val quit: QuitStats?,
)

data class HabitsOverview(
    val today: LocalDate,
    val cards: List<HabitCard>,
    val doneToday: Int,
    val dueToday: Int,
    /** Longest current streak in days (daily-style habits) or clean days (quit habits). */
    val bestStreakDays: Int,
)

data class HabitDetail(
    val card: HabitCard,
    val entries: Map<LocalDate, HabitEntry>,
    val relapses: List<RelapseRecord>,
    val today: LocalDate,
)

interface HabitsRepository {
    val overview: Flow<HabitsOverview>
    fun detail(id: String): Flow<HabitDetail?>
    suspend fun habit(id: String): Habit?
    /** Every live habit, day entry and slip (Stats screen). */
    suspend fun history(): Triple<List<Habit>, List<HabitEntry>, List<RelapseRecord>>

    /** A new habit with start = now / today; not stored until [save]. */
    suspend fun draft(kind: HabitKind): Habit
    suspend fun save(habit: Habit): String
    suspend fun setArchived(id: String, archived: Boolean)
    suspend fun delete(id: String)

    suspend fun markDone(id: String)
    suspend fun skipToday(id: String)
    suspend fun failToday(id: String)
    suspend fun clearToday(id: String)

    /** Slip / use on a negative habit at [atMillis] (custom time allowed, never in the future). */
    suspend fun logSlip(id: String, atMillis: Long, severity: RelapseSeverity, note: String?)
    suspend fun deleteSlip(relapseId: String)
}

@Singleton
class HabitsRepositoryImpl @Inject constructor(
    private val dao: HabitDao,
    private val game: GameRepository,
    private val time: TimeProvider,
) : HabitsRepository {

    override val overview: Flow<HabitsOverview> = combine(
        dao.observeHabits(), dao.observeEntriesFrom("0000-01-01"), dao.observeRelapses(), game.hero.filterNotNull(),
    ) { habits, entries, relapses, hero ->
        val clock = game.clock()
        val today = hero.today
        val now = time.nowMillis()
        val byHabit = entries.groupBy { it.habitId }.mapValues { (_, l) -> l.map { it.toModel() }.associateBy { it.day } }
        val occ = relapses.groupBy { it.habitId }.mapValues { (_, l) -> l.map { it.toModel() } }
        val cards = habits.map { it.toModel() }.filter { !it.archived }.map { h ->
            card(h, byHabit[h.id].orEmpty(), occ[h.id].orEmpty(), today, now, clock)
        }
        val due = cards.filter { it.dueToday }
        HabitsOverview(
            today = today,
            cards = cards,
            doneToday = due.count { it.todayState == DayState.DONE || it.todayState == DayState.SKIPPED },
            dueToday = due.size,
            bestStreakDays = cards.maxOfOrNull { c ->
                when {
                    c.quit != null -> (c.quit.currentMillis / DAY_MS).toInt()
                    c.streak.unit == StreakUnit.DAYS -> c.streak.current
                    else -> 0
                }
            } ?: 0,
        )
    }

    override fun detail(id: String): Flow<HabitDetail?> = combine(
        dao.observeHabits(), dao.observeEntries(id), dao.observeRelapses(), game.hero.filterNotNull(),
    ) { habits, entries, relapses, hero ->
        val h = habits.firstOrNull { it.id == id }?.toModel() ?: return@combine null
        val map = entries.map { it.toModel() }.associateBy { it.day }
        val occ = relapses.filter { it.habitId == id }.map { it.toModel() }
        HabitDetail(card(h, map, occ, hero.today, time.nowMillis(), game.clock()), map, occ.sortedByDescending { it.occurredAt }, hero.today)
    }

    private fun card(h: Habit, entries: Map<LocalDate, HabitEntry>, occ: List<RelapseRecord>, today: LocalDate, now: Long, clock: GameClock): HabitCard {
        if (h.kind == HabitKind.NEGATIVE) {
            return HabitCard(
                habit = h, todayState = null, dueToday = false, streak = StreakInfo(0, 0, StreakUnit.DAYS),
                week = emptyList(), periodProgress = null, completionRate = null,
                quitResetAt = QuitRules.lastResetAt(h, occ, now), quit = QuitRules.stats(h, occ, now, clock),
            )
        }
        val progress = if (h.isFlexible) {
            val p = HabitRules.periodOf(h, today)
            HabitRules.countIn(h, p, entries) to HabitRules.requiredIn(h, p)
        } else null
        return HabitCard(
            habit = h,
            todayState = entries[today]?.state,
            dueToday = !today.isBefore(h.startDay) && HabitRules.isScheduled(h, today),
            streak = HabitRules.streaks(h, entries, today),
            week = (6 downTo 0).map { HabitRules.cell(h, today.minusDays(it.toLong()), entries, today) },
            periodProgress = progress,
            completionRate = HabitRules.completionRate(h, entries, today),
            quitResetAt = null,
            quit = null,
        )
    }

    override suspend fun history(): Triple<List<Habit>, List<HabitEntry>, List<RelapseRecord>> =
        Triple(dao.liveHabits().map { it.toModel() }, dao.entriesBetween("0000-01-01", "9999-12-31").map { it.toModel() }, dao.observeRelapses().first().map { it.toModel() })

    override suspend fun habit(id: String): Habit? = dao.habit(id)?.takeIf { it.deletedAt == null }?.toModel()

    override suspend fun draft(kind: HabitKind): Habit {
        val now = time.nowMillis()
        val today = game.clock().dayOf(now)
        return Habit(
            id = Ids.newId(now), name = "", kind = kind,
            stat = if (kind == HabitKind.NEGATIVE) app.liferpg.game.Stat.WIL else app.liferpg.game.Stat.STR,
            difficulty = if (kind == HabitKind.NEGATIVE) app.liferpg.game.Difficulty.MEDIUM else app.liferpg.game.Difficulty.EASY,
            icon = if (kind == HabitKind.NEGATIVE) "stat_wil" else "habits",
            color = if (kind == HabitKind.NEGATIVE) "violet" else "primary",
            startedAt = now, startDay = today, createdAt = now, updatedAt = now,
        )
    }

    override suspend fun save(habit: Habit): String {
        val now = time.nowMillis()
        val old = dao.habit(habit.id)
        val entity = if (old == null) {
            habit.toEntity(createdAt = now, updatedAt = now)
        } else {
            // Kind and start are fixed after creation (history depends on them).
            habit.copy(kind = enumOrKind(old.kind), startedAt = old.startedAt, startDay = LocalDate.parse(old.startDay))
                .toEntity(createdAt = old.createdAt, updatedAt = now, deletedAt = old.deletedAt)
        }
        dao.upsertHabit(entity)
        return habit.id
    }

    private fun enumOrKind(k: String) = runCatching { HabitKind.valueOf(k) }.getOrDefault(HabitKind.POSITIVE)

    override suspend fun setArchived(id: String, archived: Boolean) {
        val old = dao.habit(id) ?: return
        dao.upsertHabit(old.copy(archived = archived, updatedAt = time.nowMillis()))
    }

    /** Soft delete. XP already earned stays in the ledger (history is never rewritten). */
    override suspend fun delete(id: String) {
        val old = dao.habit(id) ?: return
        val now = time.nowMillis()
        dao.upsertHabit(old.copy(deletedAt = now, updatedAt = now))
    }

    // ------------------------------------------------------------------ day actions (today only)

    private suspend fun today(): Pair<LocalDate, Long> {
        val now = time.nowMillis()
        return game.clock().dayOf(now) to now
    }

    /** Replaces today's entry with [state]; old entry's ledger event is retracted. */
    private suspend fun setToday(id: String, state: DayState?) {
        val h = habit(id) ?: return
        if (h.kind != HabitKind.POSITIVE) return
        val (today, now) = today()
        if (today.isBefore(h.startDay)) return
        val old = dao.entry(id, today.toString())
        if (old != null && old.state == state?.name) return
        val retract = listOfNotNull(old?.gameEventId)
        old?.let { dao.upsertEntry(it.copy(deletedAt = now, updatedAt = now)) }
        if (state == null) {
            if (retract.isNotEmpty()) game.replace(retract, emptyList())
            return
        }
        val entryId = Ids.newId(now)
        val stamp = game.stamp(now)
        val event: GameEvent? = when (state) {
            DayState.DONE -> {
                val map = dao.entries(id).map { it.toModel() }.associateBy { it.day } + (today to HabitEntry(entryId, id, today, DayState.DONE, now))
                HabitCompleted(stamp.id, now, stamp.day, h.id, h.name, h.stat, h.difficulty, HabitRules.streakForCompletion(h, map, today), stats = app.liferpg.game.eventStats(h.stat, h.stats))
            }
            DayState.SKIPPED -> HabitSkipped(stamp.id, now, stamp.day, h.id, h.name)
            DayState.FAILED -> if (h.strict && HabitRules.canFail(h)) HabitMissed(stamp.id, now, stamp.day, h.id, h.name, h.stat, h.difficulty, explicit = true, stats = app.liferpg.game.eventStats(h.stat, h.stats)) else null
        }
        dao.upsertEntry(HabitEntryEntity(entryId, id, today.toString(), state.name, now, event?.id, now, now))
        if (retract.isEmpty()) event?.let { game.record(it) } else game.replace(retract, listOfNotNull(event))
    }

    override suspend fun markDone(id: String) = setToday(id, DayState.DONE)
    override suspend fun skipToday(id: String) = setToday(id, DayState.SKIPPED)
    override suspend fun failToday(id: String) = setToday(id, DayState.FAILED)
    override suspend fun clearToday(id: String) = setToday(id, null)

    // ------------------------------------------------------------------ slips

    override suspend fun logSlip(id: String, atMillis: Long, severity: RelapseSeverity, note: String?) {
        val h = habit(id) ?: return
        if (h.kind != HabitKind.NEGATIVE) return
        val now = time.nowMillis()
        val clock = game.clock()
        val at = atMillis.coerceIn(h.startedAt, now)
        val existing = dao.relapses(id).map { it.toModel() }
        val counts = QuitRules.isOverAllowance(h, existing, at, clock)
        val day = clock.dayOf(at)
        val relapse = if (counts) {
            val s = game.stamp(at)
            Relapse(s.id, at, s.day, h.id, h.name, h.stat, h.difficulty, severity, note?.takeIf { it.isNotBlank() }, stats = app.liferpg.game.eventStats(h.stat, h.stats))
        } else null
        val record = RelapseRecord(Ids.newId(now), id, at, day, severity, note?.takeIf { it.isNotBlank() }, !counts, relapse?.id)
        dao.upsertRelapse(record.toEntity(now))
        val (retract, add) = reconcileCleanDays(h, existing + record, day, clock)
        game.replace(retract, add + listOfNotNull(relapse))
    }

    override suspend fun deleteSlip(relapseId: String) {
        val r = dao.relapse(relapseId) ?: return
        val h = habit(r.habitId) ?: return
        val now = time.nowMillis()
        dao.upsertRelapse(r.copy(deletedAt = now, updatedAt = now))
        val remaining = dao.relapses(h.id).map { it.toModel() }
        val (retract, add) = reconcileCleanDays(h, remaining, LocalDate.parse(r.day), game.clock())
        game.replace(retract + listOfNotNull(r.gameEventId), add)
    }

    /**
     * A slip in an already-closed day invalidates the clean-day rewards from that day on:
     * retract them and emit the ones that are still correct (counts restart after the slip).
     */
    private suspend fun reconcileCleanDays(h: Habit, occurrences: List<RelapseRecord>, from: LocalDate, clock: GameClock): Pair<List<String>, List<CleanDayElapsed>> {
        val lastClosed = game.hero.value?.state?.lastRolloverDay?.let(LocalDate::parse) ?: return emptyList<String>() to emptyList()
        if (from.isAfter(lastClosed)) return emptyList<String>() to emptyList()
        val existing = game.liveEvents(CLEAN_DAY_TAG, from.toString())
        val retract = QuitRules.cleanDayEventIds(existing, h.id)
        val add = QuitRules.expectedCleanDays(h, occurrences, from, lastClosed, clock) { Ids.newId(it) }
        return retract to add
    }

    private fun RelapseRecord.toEntity(now: Long) = RelapseEntity(
        id, habitId, occurredAt, day.toString(), severity.name, note, withinAllowance, gameEventId, now, now,
    )

    companion object {
        private const val DAY_MS = 86_400_000L
        private val CLEAN_DAY_TAG = CleanDayElapsed("", 0, "", "", "", difficulty = app.liferpg.game.Difficulty.EASY, cleanDays = 0).typeTag
    }
}

/** Habits close their periods at each game-day rollover (catch-up included). */
class HabitsRolloverContributor @Inject constructor(private val dao: HabitDao) : RolloverContributor {
    private suspend fun load(day: LocalDate): Triple<List<Habit>, Map<String, Map<LocalDate, HabitEntry>>, List<app.liferpg.core.data.db.RelapseEntity>> {
        val habits = dao.liveHabits().map { it.toModel() }
        val from = minOf(day.with(java.time.DayOfWeek.MONDAY), day.with(TemporalAdjusters.firstDayOfMonth()))
        val entries = dao.entriesBetween(from.toString(), day.toString()).map { it.toModel() }
            .groupBy { it.habitId }.mapValues { (_, l) -> l.associateBy { it.day } }
        return Triple(habits, entries, emptyList())
    }

    override suspend fun eventsForClosedDay(day: LocalDate, clock: GameClock, newId: (Long) -> String): List<GameEvent> {
        val (habits, entries) = load(day)
        val occ = habits.filter { it.kind == HabitKind.NEGATIVE }.associate { h -> h.id to dao.relapses(h.id).map { it.toModel() } }
        return HabitsRollover.eventsFor(day, habits, { entries[it].orEmpty() }, { occ[it].orEmpty() }, clock, newId)
    }

    override suspend fun allHabitsDone(day: LocalDate): Boolean? {
        val (habits, entries) = load(day)
        return HabitsRollover.allDone(day, habits) { entries[it].orEmpty() }
    }
}
