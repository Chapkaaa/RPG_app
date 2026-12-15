package app.liferpg.core.data.game

import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.AppMetaEntity
import app.liferpg.core.data.db.GameEffectEntity
import app.liferpg.core.data.db.GameEventEntity
import app.liferpg.core.data.db.GameLedgerDao
import app.liferpg.core.data.settings.AppSettings
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.data.settings.ThemePreference
import app.liferpg.game.Difficulty
import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import app.liferpg.game.HabitCompleted
import app.liferpg.game.HabitMissed
import app.liferpg.game.Relapse
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class GameRepositoryTest {
    private val install = LocalDate.parse("2026-01-05").atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val day = 24L * 3600 * 1000

    private class Env(val time: FakeTime, val ledger: FakeLedger = FakeLedger(), val meta: FakeMeta = FakeMeta())

    private fun TestScope.repo(env: Env, installedAt: Long, contributors: Set<RolloverContributor> = emptySet()) =
        GameRepositoryImpl(env.ledger, env.meta, FakeSettings(installedAt), env.time, contributors, { emptySet() }, CoroutineScope(StandardTestDispatcher(testScheduler)))

    private suspend fun GameRepository.habit(diff: Difficulty = Difficulty.HARD, at: Long? = null) {
        val s = stamp(at)
        record(HabitCompleted(s.id, s.occurredAt, s.day, "h", "Push-ups", Stat.STR, diff, 1))
    }

    @Test fun `records, derives hero state and survives a restart from the snapshot`() = runTest {
        val env = Env(FakeTime(install + 5 * day))
        val r = repo(env, install)
        repeat(5) { r.habit() }
        assertThat(r.hero.value!!.state.totalXp).isEqualTo(200 + FIRST_STEP_XP)
        assertThat(r.hero.value!!.view.level).isEqualTo(2)
        // "restart": new repository over the same storage
        val r2 = repo(env, install)
        r2.refresh()
        assertThat(r2.hero.value!!.state).isEqualTo(r.hero.value!!.state)
    }

    @Test fun `late event triggers a full replay with the right order`() = runTest {
        val env = Env(FakeTime(install + 5 * day))
        val r = repo(env, install)
        r.habit(at = install + 5 * day)                     // 40 XP
        val s = r.stamp(install + 5 * day - 3600_000)        // one hour earlier
        r.record(Relapse(s.id, s.occurredAt, s.day, "q", "Smoking", Stat.WIL, Difficulty.EASY, RelapseSeverity.MINOR))
        // the habit was after the relapse → shaken ×0.75 → 30
        assertThat(r.hero.value!!.state.totalXp).isEqualTo(30 + FIRST_STEP_XP)
        assertThat(env.ledger.effects.values.count { it.reason == "LEVEL_UP" }).isEqualTo(0)
    }

    @Test fun `undo retracts an event and replays`() = runTest {
        val env = Env(FakeTime(install + 5 * day))
        val r = repo(env, install)
        r.habit(); r.habit()
        val lastId = env.ledger.events.keys.last()
        r.retract(lastId)
        assertThat(r.hero.value!!.state.totalXp).isEqualTo(40 + FIRST_STEP_XP)
        assertThat(env.ledger.events.getValue(lastId).deletedAt).isNotNull()
    }

    @Test fun `catch-up closes every missed day once, with contributor events`() = runTest {
        val env = Env(FakeTime(install))
        val closed = mutableListOf<LocalDate>()
        val habits = object : RolloverContributor {
            override suspend fun eventsForClosedDay(day: LocalDate, clock: GameClock, newId: (Long) -> String): List<GameEvent> {
                closed += day
                val t = clock.closingStamp(day)
                return listOf(HabitMissed(newId(t), t, day.toString(), "h", "Floss", Stat.DIS, Difficulty.EASY))
            }
            override suspend fun allHabitsDone(day: LocalDate) = false
        }
        val r = repo(env, install, setOf(habits))
        assertThat(r.catchUp()).isEqualTo(0)                 // install day still running
        env.time.now = install + 10 * day                    // phone was off for 10 days
        assertThat(r.catchUp()).isEqualTo(10)
        assertThat(r.catchUp()).isEqualTo(0)                 // idempotent
        assertThat(closed).hasSize(10)
        assertThat(r.hero.value!!.state.lastRolloverDay).isEqualTo(LocalDate.parse("2026-01-14").toString())
        // grace days 0–2 free; each week's token cancels one miss; the rest cost 4 HP each
        assertThat(r.hero.value!!.view.hp).isLessThan(100)
    }

    @Test fun `level up celebrates once, never on replays`() = runTest {
        val env = Env(FakeTime(install + 5 * day))
        val r = repo(env, install)
        val seen = mutableListOf<Celebration>()
        val job = backgroundScope.launchCollect(r) { seen += it }
        repeat(4) { r.habit() }   // 160 → level 2
        r.rebuild()
        repeat(1) { r.habit() }
        testScheduler.advanceUntilIdle()
        assertThat(seen.map { it.level }).containsExactly(2)
        job.cancel()
    }
}

private fun CoroutineScope.launchCollect(r: GameRepository, block: (Celebration) -> Unit) =
    launch(kotlinx.coroutines.Dispatchers.Unconfined) { r.celebrations.collect { block(it) } }

/** The first habit completion also unlocks "First Step" (common achievement). */
private val FIRST_STEP_XP = app.liferpg.game.EconomyConfig().achievementXpCommon
