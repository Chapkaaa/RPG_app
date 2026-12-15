package app.liferpg.feature.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.finance.BudgetProgress
import app.liferpg.core.data.finance.BudgetStatus
import app.liferpg.core.data.finance.Category
import app.liferpg.core.data.finance.CategoryDraft
import app.liferpg.core.data.finance.CategoryKind
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.finance.RemoveResult
import app.liferpg.core.data.finance.SavingsGoal
import app.liferpg.core.data.finance.Transaction
import app.liferpg.core.data.finance.TxType
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrBarChart
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrColorPicker
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrIconPicker
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrProgressRing
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

// ====================================================================== category detail

data class CategoryDetailState(
    val data: FinanceData,
    val category: Category,
    val monthMinor: Long,
    val budget: BudgetProgress?,
    /** Last six months, oldest first (base currency). */
    val months: List<Pair<YearMonth, Long>>,
    val subs: List<Pair<Category, Long>>,
    val recent: List<Transaction>,
    val goals: List<GoalUi>,
)

@HiltViewModel
class CategoryDetailViewModel @Inject constructor(private val finance: FinanceRepository, handle: SavedStateHandle) : ViewModel() {
    val id: String = handle.toRoute<FinanceCategoryRoute>().id

    val state: StateFlow<CategoryDetailState?> = finance.data.map { d ->
        val cat = d.category(id) ?: return@map null
        val type = if (cat.kind == CategoryKind.INCOME) TxType.INCOME else TxType.EXPENSE
        val now = YearMonth.from(d.today)
        fun monthTotal(m: YearMonth): Map<String, Long> = FinanceRules.categoryTotals(d.transactions, type, FinanceRules.month(m), d.rates)
        val thisMonth = monthTotal(now)
        val fam = FinanceRules.family(id, d.categories)
        CategoryDetailState(
            data = d,
            category = cat,
            monthMinor = thisMonth.filterKeys { it in fam }.values.sum(),
            budget = if (cat.kind == CategoryKind.EXPENSE && cat.parentId == null) FinanceRules.budgetProgress(id, now, d.budgets, d.categories, d.transactions, d.rates) else null,
            months = (5 downTo 0).map { k -> now.minusMonths(k.toLong()).let { m -> m to monthTotal(m).filterKeys { it in fam }.values.sum() } },
            subs = d.categories.filter { it.parentId == id && !it.archived }.map { it to (thisMonth[it.id] ?: 0L) },
            recent = FinanceRules.filter(d.transactions, FinanceRules.TxFilter(categoryId = id), d.categories).take(30),
            goals = goalsFor(d, null, id),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _sheet = MutableStateFlow<TxRequest?>(null)
    val sheet: StateFlow<TxRequest?> = _sheet.asStateFlow()
    private val _deleted = MutableStateFlow<String?>(null)
    val deleted: StateFlow<String?> = _deleted.asStateFlow()

    fun edit(tx: Transaction) { _sheet.value = TxRequest(tx.type, editId = tx.id) }
    fun closeSheet() { _sheet.value = null }
    fun onDeleted(tx: String) { _deleted.value = tx }
    fun clearDeleted() { _deleted.value = null }
    fun undo() { val tx = _deleted.value ?: return; _deleted.value = null; viewModelScope.launch { finance.restoreTransaction(tx) } }

    fun setBudget(minor: Long?) = viewModelScope.launch { finance.setBudget(id, minor) }
    fun saveGoal(existing: SavingsGoal?, currency: String, minor: Long, name: String) = viewModelScope.launch {
        finance.saveGoal(existing?.copy(name = name, targetMinor = minor) ?: SavingsGoal(finance.newId(), name, null, id, minor, currency, finance.nowMillis(), finance.today(), false))
    }
    fun deleteGoal(goalId: String) = viewModelScope.launch { finance.deleteGoal(goalId) }
}

@Composable
fun CategoryDetailScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: CategoryDetailViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    var budgetSheet by rememberSaveable { mutableStateOf(false) }
    var goalSheet by rememberSaveable { mutableStateOf<String?>(null) }
    val cat = st?.category
    // Leave if the category was deleted from its edit screen.
    var seen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(st) { if (st != null) seen = true else if (seen) onBack() }
    LrScaffold(
        title = cat?.name.orEmpty(), onBack = onBack,
        actions = { LrIconButton(LrIcon.Edit, stringResource(R.string.fin_edit_category), { navigate(FinanceCategoryEditRoute(viewModel.id, cat?.kind?.name ?: "EXPENSE")) }) },
    ) { pad ->
        val s = st ?: return@LrScaffold
        val base = s.data.rates.base
        val isExpense = s.category.kind == CategoryKind.EXPENSE
        Box(Modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
                LrCardColumn(spacing = LrSpacing.s8) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
                        val b = s.budget
                        if (b != null) {
                            LrProgressRing(b.fraction, "${b.percent}%", color = c.forBudget(b))
                        } else {
                            app.liferpg.core.design.icon.LrIcon(LrIcon.byKey(s.category.icon, LrIcon.Finance), null, tint = c.named(s.category.color), size = 40.dp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(if (isExpense) R.string.fin_spent_this_month else R.string.fin_earned_this_month), style = t.bodySmall, color = c.textMuted)
                            Text(
                                if (isExpense) money.of(s.monthMinor, base) else money.signed(s.monthMinor, base),
                                style = t.counter, color = if (isExpense) c.text else c.success,
                            )
                            if (b != null) {
                                Text(
                                    when (b.status) {
                                        BudgetStatus.OVER -> stringResource(R.string.fin_budget_over_by, money.of(-b.leftMinor, base), money.of(b.budgetMinor, base))
                                        else -> stringResource(R.string.fin_budget_left, money.of(b.leftMinor, base), money.of(b.budgetMinor, base))
                                    },
                                    style = t.bodySmall, color = if (b.status == BudgetStatus.UNDER) c.textMuted else c.warning,
                                )
                            }
                        }
                    }
                    if (isExpense && s.category.parentId == null) {
                        LrSecondaryButton(stringResource(if (s.budget == null) R.string.fin_budget_set else R.string.fin_budget_change), { budgetSheet = true }, icon = LrIcon.Goal)
                        Text(stringResource(R.string.fin_budget_hint), style = t.bodySmall, color = c.textMuted)
                    }
                }
                Section(stringResource(R.string.fin_last_months)) {
                    LrBarChart(
                        s.months.map { it.second.toFloat() }, s.months.map { money.monthShort(it.first) },
                        accessibilityText = s.months.joinToString(", ") { money.month(it.first) + " " + money.of(it.second, base) },
                    )
                }
                if (s.category.parentId == null) {
                    Section(stringResource(R.string.fin_subcategories)) {
                        s.subs.forEach { (sub, v) ->
                            LrListRow(sub.name, subtitle = money.of(v, base), leading = LrIcon.byKey(sub.icon, LrIcon.Finance), onClick = { navigate(FinanceCategoryRoute(sub.id)) })
                        }
                        LrTertiaryButton(stringResource(R.string.fin_add_subcategory), { navigate(FinanceCategoryEditRoute(kind = s.category.kind.name, parentId = s.category.id)) })
                    }
                }
                Section(stringResource(R.string.fin_goal)) {
                    s.goals.forEach { g -> GoalCard(g) { goalSheet = g.goal.id } }
                    if (s.goals.isEmpty()) {
                        Text(stringResource(R.string.fin_goal_category_hint), style = t.bodySmall, color = c.textMuted)
                        LrSecondaryButton(stringResource(R.string.fin_goal_new), { goalSheet = "new" }, icon = LrIcon.Goal)
                    }
                }
                Section(stringResource(R.string.fin_recent)) {
                    if (s.recent.isEmpty()) EmptyText(stringResource(R.string.fin_history_empty))
                    s.recent.forEach { tx -> TransactionRow(tx, s.data, null, onClick = { viewModel.edit(tx) }) }
                    LrTertiaryButton(stringResource(R.string.fin_show_all), { navigate(FinanceHistoryRoute(categoryId = s.category.id)) })
                }
            }
            deleted?.let {
                LaunchedEffect(it) { delay(UNDO_WINDOW_MS); viewModel.clearDeleted() }
                LrToast(stringResource(R.string.fin_deleted), LrToastKind.Info, Modifier.align(Alignment.BottomCenter).padding(bottom = LrSpacing.s16),
                    actionLabel = stringResource(R.string.fin_undo), onAction = viewModel::undo)
            }
        }
        if (budgetSheet) {
            AmountPadSheet(
                title = stringResource(R.string.fin_budget_monthly), initialMinor = s.budget?.budgetMinor, currency = base,
                onDismiss = { budgetSheet = false }, onSave = { v, _ -> viewModel.setBudget(v) },
                caption = stringResource(R.string.fin_budget_caption),
                removeLabel = if (s.budget != null) stringResource(R.string.fin_budget_remove) else null,
                onRemove = if (s.budget != null) ({ viewModel.setBudget(null) }) else null,
                validate = { if (it <= 0) R.string.fin_err_amount else null },
            )
        }
        goalSheet?.let { gid ->
            val existing = s.goals.firstOrNull { it.goal.id == gid }?.goal
            GoalSheet(
                existing, existing?.currency ?: base, 0, isAccountGoal = false,
                onDismiss = { goalSheet = null },
                onSave = { v, name -> viewModel.saveGoal(existing, base, v, name) },
                onDelete = existing?.let { e -> { viewModel.deleteGoal(e.id) } },
            )
        }
    }
    sheet?.let { TransactionSheet(it, onDismiss = viewModel::closeSheet, onDeleted = viewModel::onDeleted) }
}

// ====================================================================== category edit

data class CategoryForm(
    val loaded: Boolean = false,
    val id: String? = null,
    val name: String = "",
    val kind: CategoryKind = CategoryKind.EXPENSE,
    val parentId: String? = null,
    val parentName: String? = null,
    val icon: String = LrIcon.FCart.key,
    val color: String = "primary",
    val error: Int? = null,
)

@HiltViewModel
class CategoryEditViewModel @Inject constructor(private val finance: FinanceRepository, handle: SavedStateHandle) : ViewModel() {
    private val route = handle.toRoute<FinanceCategoryEditRoute>()
    private val _form = MutableStateFlow(CategoryForm())
    val form: StateFlow<CategoryForm> = _form.asStateFlow()

    init {
        viewModelScope.launch {
            val d = finance.data.first()
            val cat = route.id?.let { d.category(it) }
            _form.value = if (cat != null) CategoryForm(true, cat.id, cat.name, cat.kind, cat.parentId, d.category(cat.parentId)?.name, cat.icon, cat.color)
            else {
                val parent = d.category(route.parentId)
                val kind = runCatching { CategoryKind.valueOf(route.kind) }.getOrDefault(CategoryKind.EXPENSE)
                CategoryForm(
                    loaded = true, kind = parent?.kind ?: kind, parentId = parent?.id, parentName = parent?.name,
                    icon = parent?.icon ?: if (kind == CategoryKind.INCOME) LrIcon.FWork.key else LrIcon.FCart.key,
                    color = parent?.color ?: if (kind == CategoryKind.INCOME) "success" else "primary",
                )
            }
        }
    }

    fun edit(op: (CategoryForm) -> CategoryForm) { _form.value = op(_form.value).copy(error = null) }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (f.name.isBlank()) { _form.value = f.copy(error = R.string.fin_err_name); return }
        viewModelScope.launch { finance.saveCategory(CategoryDraft(f.id, f.name, f.kind, f.parentId, f.icon, f.color)); onDone() }
    }

    fun remove(done: (RemoveResult) -> Unit) {
        val id = _form.value.id ?: return
        viewModelScope.launch { done(finance.removeCategory(id)) }
    }
}

@Composable
fun CategoryEditScreen(onDone: () -> Unit, viewModel: CategoryEditViewModel = hiltViewModel()) {
    val f by viewModel.form.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var confirm by rememberSaveable { mutableStateOf(false) }
    val title = when {
        f.id != null -> R.string.fin_edit_category
        f.parentId != null -> R.string.fin_add_subcategory
        f.kind == CategoryKind.INCOME -> R.string.fin_add_income
        else -> R.string.fin_add_category
    }
    LrScaffold(title = stringResource(title), onBack = onDone) { pad ->
        if (!f.loaded) return@LrScaffold
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            Text(
                stringResource(if (f.kind == CategoryKind.INCOME) R.string.fin_kind_income_source else R.string.fin_kind_expense_category) +
                    (f.parentName?.let { " · " + stringResource(R.string.fin_inside, it) } ?: ""),
                style = t.body, color = c.textMuted,
            )
            LrTextField(f.name, { v -> viewModel.edit { it.copy(name = v.take(40)) } }, label = stringResource(R.string.fin_name))
            Section(stringResource(R.string.fin_look)) {
                LrIconPicker(LrIcon.FinanceChoices, LrIcon.byKey(f.icon, LrIcon.FCart), { ic -> viewModel.edit { it.copy(icon = ic.key) } }, c.named(f.color),
                    describe = { stringResource(R.string.fin_icon_option, it.key) })
                LrColorPicker(f.color, { k -> viewModel.edit { it.copy(color = k) } }, describe = { colorName(it) })
            }
            f.error?.let { Text(stringResource(it), style = t.bodySmall, color = c.danger) }
            LrPrimaryButton(stringResource(DR.string.common_save), { viewModel.save(onDone) }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
            if (f.id != null) LrDangerButton(stringResource(R.string.fin_remove_category), { confirm = true }, Modifier.fillMaxWidth(), icon = LrIcon.Delete)
        }
    }
    if (confirm) {
        LrDialog(
            title = stringResource(R.string.fin_remove_category), body = stringResource(R.string.fin_remove_category_body),
            confirmText = stringResource(R.string.fin_remove), onConfirm = { confirm = false; viewModel.remove { onDone() } },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { confirm = false }, destructive = true, icon = LrIcon.Delete,
        )
    }
}
