package app.liferpg.core.data.notify

import app.liferpg.core.data.db.HabitDao
import app.liferpg.core.data.db.HabitEntity
import app.liferpg.core.data.db.HabitEntryEntity
import app.liferpg.core.data.db.RelapseEntity
import app.liferpg.core.data.game.FakeLedger
import app.liferpg.core.data.game.FakeMeta
import app.liferpg.core.data.game.FakeSettings
import app.liferpg.core.data.game.FakeTime
import app.liferpg.core.data.game.GameRepositoryImpl
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsRepositoryImpl
import app.liferpg.core.data.settings.NotificationPrefs
import app.liferpg.game.Difficulty
import app.liferpg.game.EconomyConfig
import app.liferpg.game.HabitCompleted
import app.liferpg.game.Stat
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ReminderRulesTest {
    private val p = NotificationPrefs(quietStartMinutes = 23 * 60, quietEndMinutes = 8 * 60)

    @Test fun `quiet hours wrap past midnight and can be switched off`() {
        assertThat(ReminderRules.inQuiet(23 * 60 + 30, p)).isTrue()
        assertThat(ReminderRules.inQuiet(7 * 60 + 59, p)).isTrue()
        assertThat(ReminderRules.inQuiet(8 * 60, p)).isFalse()
        assertThat(ReminderRules.inQuiet(12 * 60, p)).isFalse()
        val day = p.copy(quietStartMinutes = 13 * 60, quietEndMinutes = 15 * 60)
        assertThat(ReminderRules.inQuiet(14 * 60, day)).isTrue()
        assertThat(ReminderRules.inQuiet(23 * 60 + 30, p.copy(quietHours = false))).isFalse()
    }

    @Test fun `next daily and weekly times are strictly in the future`() {
        val now = ZonedDateTime.of(2026, 11, 18, 21, 0, 0, 0, ZoneOffset.UTC) // Wednesday
        assertThat(ReminderRules.next(21 * 60, now)).isEqualTo(now.plusDays(1))
        assertThat(ReminderRules.next(21 * 60 + 5, now)).isEqualTo(now.plusMinutes(5))
        assertThat(ReminderRules.nextWeekly(7, 19 * 60, now)).isEqualTo(ZonedDateTime.of(2026, 11, 22, 19, 0, 0, 0, ZoneOffset.UTC))
        assertThat(ReminderRules.nextWeekly(3, 21 * 60, now)).isEqualTo(now.plusWeeks(1))
    }

    @Test fun `quit milestones and low hp crossing`() {
        val day = 24L * 3600 * 1000
        assertThat(ReminderRules.nextMilestone(0, day / 2)).isEqualTo(1 to day)
        assertThat(ReminderRules.nextMilestone(0, 3 * day)).isEqualTo(7 to 7 * day)
        assertThat(ReminderRules.milestoneBetween(0, 2 * day, 3 * day + 5)).isEqualTo(3)
        assertThat(ReminderRules.milestoneBetween(0, 3 * day + 5, 4 * day)).isNull()
        // the worker asks "largest milestone reached since the start": a job running on day 7 says 7, not 3
        assertThat(ReminderRules.milestoneBetween(0, 0, 7 * day + 1)).isEqualTo(7)
        assertThat(ReminderRules.milestoneBetween(0, 0, 6 * day)).isEqualTo(3)
        assertThat(ReminderRules.lowHpCrossed(35, 28)).isTrue()
        assertThat(ReminderRules.lowHpCrossed(28, 20)).isFalse() // already low: no repeat
        assertThat(ReminderRules.lowHpCrossed(null, 10)).isTrue()
        assertThat(ReminderRules.lowHpCrossed(29, 30)).isFalse()
    }
}

/** In-memory [HabitDao] (only what the habits repository uses). */
private class FakeHabitDao : HabitDao {
    val habits = linkedMapOf<String, HabitEntity>()
    val entries = linkedMapOf<String, HabitEntryEntity>()
    val relapses = linkedMapOf<String, RelapseEntity>()
    private val tick = MutableStateFlow(0)
    private fun bump() { tick.value++ }
    override fun observeHabits(): Flow<List<HabitEntity>> = tick.map { habits.values.filter { it.deletedAt == null } }
    override suspend fun liveHabits() = habits.values.filter { it.deletedAt == null }
    override suspend fun habit(id: String) = habits[id]
    override fun observeEntriesFrom(fromDay: String) = tick.map { entries.values.filter { it.deletedAt == null && it.day >= fromDay } }
    override fun observeEntries(habitId: String) = tick.map { entries.values.filter { it.deletedAt == null && it.habitId == habitId } }
    override suspend fun entries(habitId: String) = entries.values.filter { it.deletedAt == null && it.habitId == habitId }.sortedBy { it.day }
    override suspend fun entriesBetween(fromDay: String, toDay: String) = entries.values.filter { it.deletedAt == null && it.day in fromDay..toDay }
    override suspend fun entry(habitId: String, day: String) = entries.values.firstOrNull { it.deletedAt == null && it.habitId == habitId && it.day == day }
    override fun observeRelapses() = tick.map { relapses.values.filter { it.deletedAt == null } }
    override suspend fun relapses(habitId: String) = relapses.values.filter { it.deletedAt == null && it.habitId == habitId }
    override suspend fun relapse(id: String) = relapses[id]
    override suspend fun upsertHabit(e: HabitEntity) { habits[e.id] = e; bump() }
    override suspend fun upsertEntry(e: HabitEntryEntity) { entries[e.id] = e; bump() }
    override suspend fun upsertRelapse(e: RelapseEntity) { relapses[e.id] = e; bump() }
    override suspend fun allHabitsIncludingDeleted() = habits.values.toList()
    override suspend fun allEntriesIncludingDeleted() = entries.values.toList()
    override suspend fun allRelapsesIncludingDeleted() = relapses.values.toList()
    override suspend fun upsertHabits(e: List<HabitEntity>) = e.forEach { upsertHabit(it) }
    override suspend fun upsertEntries(e: List<HabitEntryEntity>) = e.forEach { upsertEntry(it) }
    override suspend fun upsertRelapses(e: List<RelapseEntity>) = e.forEach { upsertRelapse(it) }
    override suspend fun clearHabits() = habits.clear()
    override suspend fun clearEntries() = entries.clear()
    override suspend fun clearRelapses() = relapses.clear()
}

/**
 * Widget taps and "Mark done" notification actions go through the same path as the in-app button
 * ([HabitActions] → `HabitsRepository.markDone` → `HabitCompleted` in the ledger), so they give
 * exactly the same XP. Runs the real habits and game repositories on in-memory storage.
 */
class SameEventPathTest {
    private val install = LocalDate.parse("2026-01-05").atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private data class Outcome(val totalXp: Long, val statXp: Map<Stat, Long>, val credits: Long, val event: HabitCompleted)

    private var lastOutcome: Outcome? = null

    private fun outcome(source: HabitActions.Source): Outcome {
        lastOutcome = null
        runTest {
            val time = FakeTime(install)
            val ledger = FakeLedger()
            val game = GameRepositoryImpl(ledger, FakeMeta(), FakeSettings(install), time, emptySet(), { emptySet() }, CoroutineScope(StandardTestDispatcher(testScheduler)))
            val habits = HabitsRepositoryImpl(FakeHabitDao(), game, time)
            val refreshed = mutableListOf<Int>()
            val actions = HabitActions(habits, setOf(WidgetRefresher { refreshed += 1 }))
            val h = habits.draft(HabitKind.POSITIVE).copy(id = "habit-1", name = "Push-ups", stat = Stat.STR, difficulty = Difficulty.HARD)
            habits.save(h)
            time.now += 2 * 3600 * 1000
            actions.complete(h.id, source)
            testScheduler.advanceUntilIdle()
            assertThat(refreshed).hasSize(1) // widgets redraw after any completion
            val hero = game.hero.first { it != null }!!.state
            val event = ledger.events.values.mapNotNull { app.liferpg.game.GameJson.decodeOrNull(it.payload) }.filterIsInstance<HabitCompleted>().single()
            lastOutcome = Outcome(hero.totalXp, hero.statXp, hero.credits, event)
        }
        return lastOutcome!!
    }

    @Test fun `widget and notification completions give the same event and XP as the app`() {
        val app = outcome(HabitActions.Source.APP)
        val widget = outcome(HabitActions.Source.WIDGET)
        val notification = outcome(HabitActions.Source.NOTIFICATION)
        assertThat(app.totalXp).isEqualTo(40 + EconomyConfig().achievementXpCommon) // Hard habit + "First Step" unlock
        assertThat(app.statXp[Stat.STR]).isEqualTo(40)
        for (o in listOf(widget, notification)) {
            assertThat(o.totalXp).isEqualTo(app.totalXp)
            assertThat(o.statXp).isEqualTo(app.statXp)
            assertThat(o.credits).isEqualTo(app.credits)
            // same event apart from its id
            assertThat(o.event.copy(id = "x")).isEqualTo(app.event.copy(id = "x"))
        }
    }
}
