package app.liferpg.core.data.progress

import app.liferpg.core.data.db.NoteEntity
import app.liferpg.core.data.db.NoteLinkEntity
import app.liferpg.core.data.db.NoteTagEntity
import app.liferpg.core.data.db.NotesDao
import app.liferpg.core.data.di.ApplicationScope
import app.liferpg.core.data.finance.Budget
import app.liferpg.core.data.finance.Category
import app.liferpg.core.data.finance.CategoryKind
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitsOverview
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.notify.AppStartHook
import app.liferpg.core.data.tasks.Task
import app.liferpg.core.data.tasks.TasksRepository
import app.liferpg.core.data.wardrobe.WardrobeRepository
import app.liferpg.game.Keys
import app.liferpg.game.MetricsObserved
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/**
 * Module facts the achievement conditions need (spec §11), computed from the module data.
 * Pure functions, unit-tested; [MetricsReporter] reports them to the engine as [MetricsObserved].
 */
object Metrics {

    fun habits(o: HabitsOverview): Map<String, Long> {
        val active = o.cards.filter { !it.habit.archived }
        return mapOf(Keys.M_HABITS_ACTIVE to active.size.toLong(), Keys.M_HABITS_STATS to active.flatMap { it.habit.allStats }.distinct().size.toLong())
    }

    fun tasks(all: List<Task>, today: LocalDate): Map<String, Long> {
        val children = all.groupBy { it.parentId }
        val overdue = all.count { !it.done && it.dueDay != null && it.dueDay.isBefore(today) }
        val maxSubtasks = all.filter { it.done }.maxOfOrNull { children[it.id]?.size ?: 0 } ?: 0
        val maxInList = all.filter { it.done }.groupBy { it.listId }.maxOfOrNull { it.value.size } ?: 0
        return mapOf(Keys.M_TASKS_OVERDUE to overdue.toLong(), Keys.M_TASKS_MAX_SUBTASKS to maxSubtasks.toLong(), Keys.M_TASKS_MAX_IN_LIST to maxInList.toLong())
    }

    fun notes(notes: List<NoteEntity>, links: List<NoteLinkEntity>, tags: List<NoteTagEntity>): Map<String, Long> {
        val live = notes.filter { it.deletedAt == null }
        val ids = live.map { it.id }.toSet()
        return mapOf(
            Keys.M_NOTES to live.size.toLong(),
            Keys.M_LINKS to links.count { it.sourceId in ids }.toLong(),
            Keys.M_WORDS to live.sumOf { it.words.toLong() },
            Keys.M_TAGS to tags.filter { it.noteId in ids }.map { it.tagLower }.distinct().size.toLong(),
        )
    }

    fun finance(d: FinanceData, epochDay: LocalDate, dayOf: (Long) -> LocalDate): Map<String, Long> = mapOf(
        Keys.M_ACCOUNTS to d.accounts.size.toLong(),
        Keys.M_CURRENCIES to d.accounts.map { it.currency }.distinct().size.toLong(),
        Keys.M_BUDGET_MONTHS to monthsAllBudgetsKept(d.categories, d.budgets, d.transactions, d, epochDay, dayOf).toLong(),
    )

    /**
     * Closed months in which every category that had an eligible budget stayed within it
     * ("On Budget"). Same eligibility as the BudgetKept bonus: budget set before the month began.
     */
    fun monthsAllBudgetsKept(
        categories: List<Category>, budgets: List<Budget>, txs: List<app.liferpg.core.data.finance.Transaction>,
        d: FinanceData, epochDay: LocalDate, dayOf: (Long) -> LocalDate,
    ): Int {
        val current = YearMonth.from(d.today)
        val kept = FinanceRules.budgetsKept(categories, budgets, txs, d.rates, current, epochDay, dayOf).groupBy { it.month }
        val firstSet = budgets.groupBy { it.categoryId }.mapValues { (_, l) -> l.minOf { dayOf(it.createdAt) } }
        val tops = categories.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null }
        return kept.count { (month, facts) ->
            val first = month.atDay(1)
            val eligible = tops.filter { c ->
                val set = firstSet[c.id] ?: return@filter false
                !set.isAfter(first) && !first.isBefore(epochDay) && FinanceRules.budgetFor(c.id, month, budgets) != null
            }.map { it.id }.toSet()
            eligible.isNotEmpty() && facts.map { it.categoryId }.toSet().containsAll(eligible)
        }
    }
}

/**
 * Keeps the engine's metrics current: whenever a module fact changes (debounced), records one
 * [MetricsObserved] event with the new values. Nothing is recorded if the engine already has
 * them, so it never floods the ledger.
 */
@OptIn(FlowPreview::class)
class MetricsReporter @Inject constructor(
    private val game: GameRepository,
    private val habits: HabitsRepository,
    private val tasks: TasksRepository,
    private val notes: NotesDao,
    private val finance: FinanceRepository,
    private val wardrobe: WardrobeRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AppStartHook {
    override fun onAppStart() {
        scope.launch {
            runCatching { wardrobe.ensureSeeded() }
            val clock = game.clock()
            val epoch = game.epochMillis()
            val noteFacts = combine(notes.observeNotes(), notes.observeAllLinks(), notes.observeAllTags()) { n, l, t -> Metrics.notes(n, l, t) }
            val taskFacts = combine(tasks.tasks, game.hero.filterNotNull()) { t, h -> Metrics.tasks(t, h.today) }
            val financeFacts = combine(finance.data, game.hero.filterNotNull()) { d, _ -> Metrics.finance(d, clock.dayOf(epoch)) { clock.dayOf(it) } }
            combine(
                habits.overview, taskFacts, noteFacts, financeFacts, wardrobe.state,
            ) { h, t, n, f, w -> Metrics.habits(h) + t + n + f + mapOf(Keys.M_SLOTS_FILLED to w.slotsFilled.toLong()) }
                .distinctUntilChanged()
                .debounce(1_500)
                .collect { m -> runCatching { report(m) } }
        }
    }

    private suspend fun report(m: Map<String, Long>) {
        val known = game.hero.value?.state?.metrics.orEmpty()
        val changed = m.filter { (k, v) -> known[k] != v }
        if (changed.isEmpty()) return
        val st = game.stamp()
        game.record(MetricsObserved(st.id, st.occurredAt, st.day, changed))
    }
}
