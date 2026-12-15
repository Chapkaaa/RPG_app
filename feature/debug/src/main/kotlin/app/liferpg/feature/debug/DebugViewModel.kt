package app.liferpg.feature.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.common.DebugClock
import app.liferpg.core.data.game.EventStamp
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.HeroSnapshot
import app.liferpg.game.AchievementUnlocked
import app.liferpg.game.BudgetKept
import app.liferpg.game.CleanDayElapsed
import app.liferpg.game.DailyNoteWritten
import app.liferpg.game.Difficulty
import app.liferpg.game.GameEvent
import app.liferpg.game.HabitCompleted
import app.liferpg.game.HabitMissed
import app.liferpg.game.HabitSkipped
import app.liferpg.game.ItemPurchased
import app.liferpg.game.LegendSigned
import app.liferpg.game.Origin
import app.liferpg.game.NoteCreated
import app.liferpg.game.Relapse
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.RestTokenApplied
import app.liferpg.game.SavingsGoalReached
import app.liferpg.game.Stat
import app.liferpg.game.SubtaskCompleted
import app.liferpg.game.TaskCompleted
import app.liferpg.game.TransactionLogged
import app.liferpg.game.VacationScheduled
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class DebugParams(
    val stat: Stat = Stat.STR,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val streak: Int = 1,
    val cleanDays: Int = 1,
    val allHabitsDone: Boolean = false,
    val autoMiss: Boolean = false,
    val lastAction: String? = null,
    val busy: Boolean = false,
)

/** Fires real ledger events through the repository — the same path feature modules will use. */
@HiltViewModel
class DebugViewModel @Inject constructor(
    private val game: GameRepository,
    private val clock: DebugClock,
    private val flags: DebugFlags,
    private val habits: app.liferpg.core.data.habits.HabitsRepository,
    private val tasks: app.liferpg.core.data.tasks.TasksRepository,
    private val finance: app.liferpg.core.data.finance.FinanceRepository,
) : ViewModel() {

    /**
     * Finance demo on top of the default board: a USD account, a 5 000 budget on the first expense
     * category, salary → card, one expense and a UAH → USD transfer (all today).
     */
    fun sampleFinance(): Unit = launchUnit {
        val d = finance.data.first()
        val card = d.accounts.firstOrNull { it.type == app.liferpg.core.data.finance.AccountType.CARD && !it.archived }
            ?: run { _params.update { it.copy(lastAction = "Open Finance once first (creates the default board)") }; return@launchUnit }
        val usdId = d.accounts.firstOrNull { it.currency == "USD" && !it.archived }?.id
            ?: finance.saveAccount(app.liferpg.core.data.finance.AccountDraft(null, "Dollars", app.liferpg.core.data.finance.AccountType.CASH, "USD", 50_00, "f_cash", "success"))
        val salary = d.categories.firstOrNull { it.kind == app.liferpg.core.data.finance.CategoryKind.INCOME } ?: return@launchUnit
        val food = d.categories.firstOrNull { it.kind == app.liferpg.core.data.finance.CategoryKind.EXPENSE && it.parentId == null } ?: return@launchUnit
        finance.setBudget(food.id, 5_000_00)
        val now = finance.nowMillis()
        val today = finance.today()
        fun tx(type: app.liferpg.core.data.finance.TxType, amount: Long, cat: String?, to: String? = null, toAmount: Long? = null) =
            app.liferpg.core.data.finance.Transaction(finance.newId(), type, card.id, to, cat, amount, card.currency, amount, toAmount, date = today, occurredAt = now, createdAt = now)
        finance.saveTransaction(tx(app.liferpg.core.data.finance.TxType.INCOME, 30_000_00, salary.id))
        finance.saveTransaction(tx(app.liferpg.core.data.finance.TxType.EXPENSE, 1_250_00, food.id))
        finance.saveTransaction(tx(app.liferpg.core.data.finance.TxType.TRANSFER, 4_150_00, null, usdId, 100_00))
        _params.update { it.copy(lastAction = "Finance demo: USD account, budget 5 000 on ${food.name}, 3 transactions") }
    }

    /** Fast-forward to the first day of the next game month (closes the month → BudgetKept). */
    fun nextMonth(): Unit = launchUnit {
        val today = finance.today()
        fastForward(today.lengthOfMonth() - today.dayOfMonth + 1)
    }

    /** Three sample habits: strict daily (Medium STR), 3×/week (Easy INT), quit tracker started 3 days ago. */
    fun sampleHabits(): Unit = launchUnit {
        val daily = habits.draft(app.liferpg.core.data.habits.HabitKind.POSITIVE)
        habits.save(daily.copy(name = "Push-ups", stat = Stat.STR, difficulty = Difficulty.MEDIUM))
        val weekly = habits.draft(app.liferpg.core.data.habits.HabitKind.POSITIVE)
        habits.save(weekly.copy(id = weekly.id + "", name = "Read 30 min", stat = Stat.INT, icon = "hbook", color = "secondary",
            schedule = app.liferpg.core.data.habits.ScheduleType.PER_WEEK, target = 3))
        val quit = habits.draft(app.liferpg.core.data.habits.HabitKind.NEGATIVE)
        habits.save(quit.copy(name = "Smoking", icon = "hcigarette", startedAt = quit.startedAt - 3 * DAY - 2 * 3_600_000L, costPerDayMinor = 12_000))
        _params.update { it.copy(lastAction = "3 sample habits created") }
    }

    fun completeAllHabits(): Unit = launchUnit {
        val o = habits.overview.first()
        o.cards.filter { it.habit.kind == app.liferpg.core.data.habits.HabitKind.POSITIVE && it.todayState == null && (it.dueToday || it.habit.isFlexible) }
            .forEach { habits.markDone(it.habit.id) }
        _params.update { it.copy(lastAction = "Today's habits marked done") }
    }

    /** Parent (High, due today) → 2 subtasks → one sub-subtask: depth 3. */
    fun sampleTasks(): Unit = launchUnit {
        val today = game.hero.value?.today
        val p = tasks.draft(null, null).copy(title = "Plan the trip", priority = app.liferpg.core.data.tasks.Priority.HIGH, dueDay = today)
        tasks.save(p)
        val a = tasks.draft(null, p.id).copy(title = "Book tickets")
        tasks.save(a)
        val b = tasks.draft(null, p.id).copy(title = "Find a hotel")
        tasks.save(b)
        tasks.save(tasks.draft(null, b.id).copy(title = "Compare 3 options"))
        _params.update { it.copy(lastAction = "Nested task demo created") }
    }
    val hero: StateFlow<HeroSnapshot?> = game.hero
    private val _params = MutableStateFlow(DebugParams(allHabitsDone = flags.allHabitsDone, autoMiss = flags.autoMiss))
    val params: StateFlow<DebugParams> = _params.asStateFlow()
    val offsetMillis: Long get() = clock.offsetMillis

    fun setStat(s: Stat) = _params.update { it.copy(stat = s) }
    fun setDifficulty(d: Difficulty) = _params.update { it.copy(difficulty = d) }
    fun streak(delta: Int) = _params.update { it.copy(streak = (it.streak + delta).coerceIn(1, 400)) }
    fun cleanDays(delta: Int) = _params.update { it.copy(cleanDays = (it.cleanDays + delta).coerceIn(1, 400)) }
    fun setAllDone(v: Boolean) { flags.allHabitsDone = v; _params.update { it.copy(allHabitsDone = v) } }
    fun setAutoMiss(v: Boolean) { flags.autoMiss = v; _params.update { it.copy(autoMiss = v) } }

    private fun fire(label: String, build: (EventStamp, DebugParams) -> GameEvent) {
        viewModelScope.launch {
            val s = game.stamp()
            game.record(build(s, _params.value))
            _params.update { it.copy(lastAction = label) }
        }
    }

    /** Test helper (wardrobe gates, "Fully Dressed"): XP + credits through the legacy reward event. */
    fun grant(xp: Long, credits: Long) = fire("Grant $xp XP / $credits CR") { s, _ ->
        app.liferpg.game.AchievementUnlocked(s.id, s.occurredAt, s.day, "debug_grant", xp, credits)
    }

    private val habit = "debug-habit"
    private val habitName = "Debug habit"

    fun habitCompleted() = fire("HabitCompleted") { s, p -> HabitCompleted(s.id, s.occurredAt, s.day, habit, habitName, p.stat, p.difficulty, p.streak) }
    fun habitMissed() = fire("HabitMissed") { s, p -> HabitMissed(s.id, s.occurredAt, s.day, habit, habitName, p.stat, p.difficulty) }
    fun habitFailed() = fire("HabitMissed (I messed up)") { s, p -> HabitMissed(s.id, s.occurredAt, s.day, habit, habitName, p.stat, p.difficulty, explicit = true) }
    fun habitSkipped() = fire("HabitSkipped") { s, _ -> HabitSkipped(s.id, s.occurredAt, s.day, habit, habitName) }
    fun relapse(sev: RelapseSeverity) = fire("Relapse $sev") { s, p -> Relapse(s.id, s.occurredAt, s.day, "debug-quit", "Debug quit habit", Stat.WIL, p.difficulty, sev) }
    fun cleanDay() = fire("CleanDayElapsed") { s, p -> CleanDayElapsed(s.id, s.occurredAt, s.day, "debug-quit", "Debug quit habit", Stat.WIL, p.difficulty, p.cleanDays) }
    fun task(overdue: Boolean = false, parent: Boolean = false) = fire("TaskCompleted") { s, p -> TaskCompleted(s.id, s.occurredAt, s.day, "task-${s.id}", "Debug task", p.stat, p.difficulty, overdue, parent) }
    fun subtask() = fire("SubtaskCompleted") { s, p -> SubtaskCompleted(s.id, s.occurredAt, s.day, "sub-${s.id}", "Debug subtask", p.stat, p.difficulty) }
    fun noteCreated() = fire("NoteCreated") { s, _ -> NoteCreated(s.id, s.occurredAt, s.day, "note-${s.id}", "Debug note") }
    fun dailyNote(words: Int) = fire("DailyNoteWritten ($words words)") { s, _ -> DailyNoteWritten(s.id, s.occurredAt, s.day, "daily-${s.day}", words) }
    fun transaction() = fire("TransactionLogged") { s, _ -> TransactionLogged(s.id, s.occurredAt, s.day, "tx-${s.id}") }
    fun budgetKept() = fire("BudgetKept") { s, _ -> BudgetKept(s.id, s.occurredAt, s.day, "cat-food", "Food", s.day.take(7)) }
    fun savingsGoal() = fire("SavingsGoalReached") { s, _ -> SavingsGoalReached(s.id, s.occurredAt, s.day, "goal-${s.id}", "Debug goal") }
    fun achievement() = fire("AchievementUnlocked") { s, _ -> AchievementUnlocked(s.id, s.occurredAt, s.day, "debug", 50, 100) }
    /** Neon City phase A has no character screen yet: signs a test character so Static, comeback and crits switch on. */
    fun testLegend() = fire("LegendSigned (test, Clean slate)") { s, _ ->
        LegendSigned(s.id, s.occurredAt, s.day, Origin.CLEAN_SLATE, Stat.DIS, horizonMonths = 6, heroName = "Test", legendSeed = s.occurredAt)
    }
    fun buyItem() = fire("ItemPurchased (150 CR)") { s, _ -> ItemPurchased(s.id, s.occurredAt, s.day, "debug-item", 150) }
    fun vacationWeek() = fire("VacationScheduled (next 7 days)") { s, _ ->
        val d = LocalDate.parse(s.day)
        VacationScheduled(s.id, s.occurredAt, s.day, d.plusDays(1).toString(), d.plusDays(7).toString())
    }
    fun restTokenOnLastMiss() = fire("RestTokenApplied") { s, _ ->
        val target = hero.value?.state?.refundableMisses?.lastOrNull()?.eventId ?: "none"
        RestTokenApplied(s.id, s.occurredAt, s.day, target)
    }

    fun fastForward(days: Int): Unit = launchUnit {
        _params.update { it.copy(busy = true) }
        clock.setOffset(clock.offsetMillis + days * DAY)
        val closed = game.catchUp()
        _params.update { it.copy(busy = false, lastAction = "Fast-forward $days d → closed $closed day(s)") }
    }

    fun resetOffset(): Unit = launchUnit {
        clock.setOffset(0)
        game.refresh()
        _params.update { it.copy(lastAction = "Time offset reset") }
    }

    fun rebuild(): Unit = launchUnit { game.rebuild(); _params.update { it.copy(lastAction = "Rebuilt from ledger") } }

    fun wipe(): Unit = launchUnit {
        clock.setOffset(0)
        game.resetHero()
        _params.update { it.copy(lastAction = "Hero wiped") }
    }

    private fun launchUnit(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    private companion object { const val DAY = 24L * 60 * 60 * 1000 }
}
