package app.liferpg.core.data.progress

import app.liferpg.core.data.db.NoteEntity
import app.liferpg.core.data.db.NoteLinkEntity
import app.liferpg.core.data.db.NoteTagEntity
import app.liferpg.core.data.habits.Cell
import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.HabitCard
import app.liferpg.core.data.habits.HabitEntry
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsOverview
import app.liferpg.core.data.habits.RelapseRecord
import app.liferpg.core.data.habits.StreakInfo
import app.liferpg.core.data.habits.StreakUnit
import app.liferpg.core.data.tasks.Task
import app.liferpg.core.data.tasks.TaskStatus
import app.liferpg.core.data.wardrobe.ItemState
import app.liferpg.core.data.wardrobe.WardrobeItem
import app.liferpg.core.data.wardrobe.WardrobeRules
import app.liferpg.game.Difficulty
import app.liferpg.game.EconomyConfig
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.GameEngine
import app.liferpg.game.Keys
import app.liferpg.game.Levels
import app.liferpg.game.MetricsObserved
import app.liferpg.game.Rarity
import app.liferpg.game.Reason
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat
import app.liferpg.game.WardrobeSlot
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class StatsCalculatorTest {
    private val today = LocalDate.of(2026, 11, 18)
    private val install = today.minusDays(60)
    private val levels = Levels(EconomyConfig().levelXpFactor)
    private fun ms(d: LocalDate) = d.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val run = Habit("run", "Run", kind = HabitKind.POSITIVE, stat = Stat.STR, difficulty = Difficulty.EASY, startedAt = ms(install), startDay = install)
    private val smoke = Habit("smoke", "Smoking", kind = HabitKind.NEGATIVE, stat = Stat.WIL, difficulty = Difficulty.MEDIUM, startedAt = ms(install), startDay = install)

    private fun card(h: Habit, cur: Int = 0, best: Int = 0) = HabitCard(h, null, h.kind == HabitKind.POSITIVE, StreakInfo(cur, best, StreakUnit.DAYS), List(7) { Cell.OPEN }, null, null, null, null)

    private fun xp(day: LocalDate, amount: Long, reason: Reason = Reason.HABIT_COMPLETED) = Effect("e", 0, day.toString(), ms(day), EffectKind.XP, reason, amount)

    private fun input(effects: List<Effect> = emptyList(), entries: List<HabitEntry> = emptyList(), relapses: List<RelapseRecord> = emptyList(), tasks: List<Task> = emptyList(), notes: List<NoteEntity> = emptyList()) =
        StatsInput(
            today, install, ZoneOffset.UTC, effects, 0, Stat.entries.associateWith { 0L }, listOf(run, smoke), entries, relapses,
            HabitsOverview(today, listOf(card(run, 4, 9), card(smoke)), 0, 1, 9), tasks, notes, null,
        )

    @Test fun `period ranges`() {
        assertThat(StatsCalculator.range(StatsPeriod.D7, today, install).start).isEqualTo(today.minusDays(6))
        assertThat(StatsCalculator.range(StatsPeriod.ALL, today, install).start).isEqualTo(install)
    }

    @Test fun `habit completion counts scheduled closed days, rest days are neither due nor missed`() {
        // last 7 days: today is open; 6 closed days → 4 done, 1 rest day, 1 missed
        val e = listOf(1L, 2, 3, 5).map { HabitEntry("x$it", "run", today.minusDays(it), DayState.DONE, 0) } +
            HabitEntry("r", "run", today.minusDays(4), DayState.SKIPPED, 0)
        val s = StatsCalculator.compute(input(entries = e), StatsPeriod.D7, levels)
        assertThat(s.habitDue).isEqualTo(5)
        assertThat(s.habitDone).isEqualTo(4)
        assertThat(s.completionPermille).isEqualTo(800)
        assertThat(s.goodHabits).isEqualTo(1)
        assertThat(s.badHabits).isEqualTo(1)
        assertThat(s.currentStreak).isEqualTo(4)
        assertThat(s.bestStreak).isEqualTo(9)
    }

    @Test fun `tasks, relapses and notes are counted inside the period only`() {
        val tasks = listOf(
            Task("a", "inbox", title = "A", status = TaskStatus.DONE, completedDay = today),
            Task("b", "inbox", title = "B", status = TaskStatus.DONE, completedDay = today.minusDays(20)),
            Task("c", "inbox", title = "C"),
        )
        val relapses = listOf(
            RelapseRecord("1", "smoke", ms(today), today, RelapseSeverity.MINOR),
            RelapseRecord("2", "smoke", ms(today), today.minusDays(2), RelapseSeverity.MINOR, withinAllowance = true), // reduce mode allowance
            RelapseRecord("3", "smoke", ms(today), today.minusDays(40), RelapseSeverity.MAJOR),
        )
        val effects = listOf(xp(today, 5, Reason.NOTE_CREATED), xp(today.minusDays(10), 5, Reason.NOTE_CREATED))
        val notes = listOf(
            NoteEntity("n1", "a.md", "", "a", "a", words = 120, fileModified = ms(today), createdAt = ms(today), updatedAt = 0),
            NoteEntity("n2", "b.md", "", "b", "b", words = 80, fileModified = ms(today.minusDays(50)), createdAt = ms(today.minusDays(50)), updatedAt = 0),
            NoteEntity("n3", "c.md", "", "c", "c", words = 999, fileModified = ms(today), createdAt = ms(today), updatedAt = 0, deletedAt = 1),
        )
        val week = StatsCalculator.compute(input(effects, tasks = tasks, relapses = relapses, notes = notes), StatsPeriod.D7, levels)
        assertThat(week.tasksCompleted).isEqualTo(1)
        assertThat(week.relapses).isEqualTo(1)
        assertThat(week.notesCreated).isEqualTo(1)
        assertThat(week.wordsWritten).isEqualTo(120)
        val all = StatsCalculator.compute(input(effects, tasks = tasks, relapses = relapses, notes = notes), StatsPeriod.ALL, levels)
        assertThat(all.tasksCompleted).isEqualTo(2)
        assertThat(all.relapses).isEqualTo(2)
        assertThat(all.notesCreated).isEqualTo(2)
        assertThat(all.wordsWritten).isEqualTo(200)
    }

    @Test fun `xp per day and level history from the ledger`() {
        val effects = listOf(xp(today.minusDays(40), 150), xp(today.minusDays(3), 20), xp(today.minusDays(1), 900), xp(today, 30))
        val s = StatsCalculator.compute(input(effects), StatsPeriod.D7, levels)
        assertThat(s.xpPerDay).hasSize(7)
        assertThat(s.xpPerDay.last()).isEqualTo(today to 30L)
        assertThat(s.totalXpInPeriod).isEqualTo(950)
        // 150 before the period → level 1; 170 → level 2 (160); 1070 → level 5 (1000)
        assertThat(s.levelHistory).containsExactly(today.minusDays(6) to 1, today.minusDays(3) to 2, today.minusDays(1) to 5).inOrder()
    }
}

class MetricsTest {
    @Test fun `task metrics`() {
        val today = LocalDate.of(2026, 11, 18)
        val parent = Task("p", "work", title = "P", status = TaskStatus.DONE)
        val subs = (1..5).map { Task("s$it", "work", parentId = "p", title = "S$it", status = TaskStatus.DONE) }
        val late = Task("l", "inbox", title = "Late", dueDay = today.minusDays(1))
        val dueToday = Task("t", "inbox", title = "Today", dueDay = today)
        val m = Metrics.tasks(listOf(parent, late, dueToday) + subs, today)
        assertThat(m[Keys.M_TASKS_OVERDUE]).isEqualTo(1)
        assertThat(m[Keys.M_TASKS_MAX_SUBTASKS]).isEqualTo(5)
        assertThat(m[Keys.M_TASKS_MAX_IN_LIST]).isEqualTo(6)
    }

    @Test fun `notes metrics count live notes only`() {
        val n = listOf(
            NoteEntity("a", "a.md", "", "a", "a", words = 10, createdAt = 0, updatedAt = 0),
            NoteEntity("b", "b.md", "", "b", "b", words = 5, createdAt = 0, updatedAt = 0, deletedAt = 1),
        )
        val links = listOf(NoteLinkEntity("1", "a", "B", "b", null, 0, 0), NoteLinkEntity("2", "b", "A", "a", null, 0, 0))
        val tags = listOf(NoteTagEntity("1", "a", "Work", "work", 0, 0), NoteTagEntity("2", "a", "work", "work", 0, 0), NoteTagEntity("3", "b", "x", "x", 0, 0))
        val m = Metrics.notes(n, links, tags)
        assertThat(m).containsExactly(Keys.M_NOTES, 1L, Keys.M_LINKS, 1L, Keys.M_WORDS, 10L, Keys.M_TAGS, 1L)
    }
}

class WardrobeRulesTest {
    private val cfg = EconomyConfig()
    private fun item(id: String, slot: WardrobeSlot, rarity: Rarity = Rarity.RARE, price: Long = 800, level: Int = 1, ach: String? = null, starter: Boolean = false) =
        WardrobeItem(id, slot, rarity, price, level, ach, id, id, starter)

    @Test fun `states follow ownership, slot gates, level gates, achievements and credits`() {
        fun st(i: WardrobeItem, level: Int = 12, credits: Long = 1_000, bought: Set<String> = emptySet(), unlocked: Set<String> = emptySet(), worn: Set<String> = emptySet()) =
            WardrobeRules.state(i, bought, unlocked, worn, level, credits, cfg)
        val hat = item("hat", WardrobeSlot.HEAD)
        assertThat(st(hat)).isEqualTo(ItemState.BUYABLE)
        assertThat(st(hat, credits = 799)).isEqualTo(ItemState.NOT_ENOUGH_CREDITS)
        assertThat(st(hat, bought = setOf("hat"))).isEqualTo(ItemState.OWNED)
        assertThat(st(hat, bought = setOf("hat"), worn = setOf("hat"))).isEqualTo(ItemState.EQUIPPED)
        assertThat(st(item("bg", WardrobeSlot.BACKGROUND), level = 18)).isEqualTo(ItemState.SLOT_LOCKED)
        assertThat(st(item("helmet", WardrobeSlot.HEAD, level = 15))).isEqualTo(ItemState.LEVEL_LOCKED)
        val crown = item("crown", WardrobeSlot.HEAD, Rarity.LEGENDARY, 0, ach = "level_20")
        assertThat(st(crown)).isEqualTo(ItemState.ACHIEVEMENT_LOCKED)
        assertThat(st(crown, unlocked = setOf("level_20"))).isEqualTo(ItemState.OWNED)
        assertThat(st(item("jacket", WardrobeSlot.TORSO, price = 0, starter = true))).isEqualTo(ItemState.OWNED)
    }

    @Test fun `equipping needs ownership and an open slot`() {
        val aura = item("aura", WardrobeSlot.AURA)
        assertThat(WardrobeRules.canEquip(aura, owned = true, level = 15, config = cfg)).isFalse()
        assertThat(WardrobeRules.canEquip(aura, owned = true, level = 16, config = cfg)).isTrue()
        assertThat(WardrobeRules.canEquip(aura, owned = false, level = 30, config = cfg)).isFalse()
    }

    @Test fun `fully dressed unlocks only when every one of the nine slots is filled`() {
        val engine = GameEngine(EconomyConfig(), LocalDate.of(2026, 1, 5))
        var state = engine.initialState()
        val equipped = mutableMapOf<WardrobeSlot, String?>()
        var n = 0
        for (slot in WardrobeSlot.entries) {
            equipped[slot] = "item-$slot"
            val filled = WardrobeRules.slotsFilled(equipped)
            state = engine.apply(state, MetricsObserved("m${n++}", 1_000L + n, "2026-01-06", mapOf(Keys.M_SLOTS_FILLED to filled.toLong()))).state
            if (slot != WardrobeSlot.entries.last()) assertThat(state.unlocked).doesNotContainKey("fully_dressed")
        }
        assertThat(state.unlocked).containsKey("fully_dressed")
        // taking one item off later does not take the achievement away (and it never unlocks twice)
        equipped[WardrobeSlot.AURA] = null
        val step = engine.apply(state, MetricsObserved("m-off", 9_999, "2026-01-06", mapOf(Keys.M_SLOTS_FILLED to WardrobeRules.slotsFilled(equipped).toLong())))
        assertThat(step.state.unlocked).containsKey("fully_dressed")
        equipped[WardrobeSlot.AURA] = "again"
        val again = engine.apply(step.state, MetricsObserved("m-on", 10_000, "2026-01-06", mapOf(Keys.M_SLOTS_FILLED to 9L)))
        assertThat(again.effects.none { it.kind == EffectKind.ACHIEVEMENT }).isTrue()
    }
}
