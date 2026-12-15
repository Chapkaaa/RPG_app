package app.liferpg.feature.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.finance.AccountDraft
import app.liferpg.core.data.finance.AccountType
import app.liferpg.core.data.finance.Currencies
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.finance.RemoveResult
import app.liferpg.core.data.finance.SavingsGoal
import app.liferpg.core.data.finance.Transaction
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrBar
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrColorPicker
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrIconPicker
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSegmentedControl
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

// ====================================================================== goals (shared)

/** A savings goal with its live progress, for account and category detail screens. */
data class GoalUi(val goal: SavingsGoal, val currentMinor: Long, val reached: Boolean) {
    val fraction: Float get() = if (goal.targetMinor <= 0) 0f else (currentMinor.toDouble() / goal.targetMinor).toFloat().coerceIn(0f, 1f)
}

fun goalsFor(d: FinanceData, accountId: String?, categoryId: String?): List<GoalUi> =
    d.goals.filter { (accountId != null && it.accountId == accountId) || (categoryId != null && it.categoryId == categoryId) }
        .map { g -> GoalUi(g, FinanceRules.goalCurrent(g, d.accounts, d.categories, d.transactions, d.rates), FinanceRules.goalReached(g, d.accounts, d.categories, d.transactions, d.rates)) }

@Composable
fun GoalCard(g: GoalUi, onEdit: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    LrCardColumn(spacing = LrSpacing.s8) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            app.liferpg.core.design.icon.LrIcon(if (g.reached) LrIcon.Check else LrIcon.Goal, null, tint = if (g.reached) c.success else c.gold, size = 20.dp)
            Text(g.goal.name, style = t.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
            LrIconButton(LrIcon.Edit, stringResource(R.string.fin_goal_edit), onEdit)
        }
        LrBar(g.fraction, { androidx.compose.ui.graphics.SolidColor(if (g.reached) c.success else c.gold) })
        Text(
            stringResource(R.string.fin_goal_progress, money.of(g.currentMinor, g.goal.currency), money.of(g.goal.targetMinor, g.goal.currency)) +
                if (g.reached) " · " + stringResource(R.string.fin_goal_reached) else "",
            style = t.bodySmall, color = if (g.reached) c.success else c.textMuted,
        )
    }
}

/** Sheet to create / edit a goal on an account or a category. */
@Composable
fun GoalSheet(
    existing: SavingsGoal?,
    currency: String,
    currentMinor: Long,
    isAccountGoal: Boolean,
    onDismiss: () -> Unit,
    onSave: (minor: Long, name: String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val money = rememberMoney()
    AmountPadSheet(
        title = stringResource(if (existing == null) R.string.fin_goal_new else R.string.fin_goal_edit),
        initialMinor = existing?.targetMinor,
        currency = currency,
        onDismiss = onDismiss,
        onSave = onSave,
        caption = stringResource(if (isAccountGoal) R.string.fin_goal_caption_account else R.string.fin_goal_caption_category, money.of(currentMinor, currency)),
        nameLabel = stringResource(R.string.fin_goal_name),
        initialName = existing?.name.orEmpty(),
        removeLabel = stringResource(R.string.fin_goal_delete),
        onRemove = onDelete,
        validate = { v -> if (v <= 0) R.string.fin_err_amount else if (existing == null && isAccountGoal && v <= currentMinor) R.string.fin_err_goal_reached else null },
    )
}

// ====================================================================== account detail

data class AccountDetailState(
    val data: FinanceData,
    val balanceMinor: Long,
    val monthIn: Long,
    val monthOut: Long,
    val recent: List<Transaction>,
    val goals: List<GoalUi>,
)

@HiltViewModel
class AccountDetailViewModel @Inject constructor(private val finance: FinanceRepository, handle: SavedStateHandle) : ViewModel() {
    val id: String = handle.toRoute<FinanceAccountRoute>().id

    val state: StateFlow<AccountDetailState?> = finance.data.map { d ->
        val acc = d.account(id) ?: return@map null
        val month = FinanceRules.month(YearMonth.from(d.today))
        val monthTx = d.transactions.filter { it.date in month }
        var inMinor = 0L
        var outMinor = 0L
        monthTx.forEach { tx -> FinanceRules.deltas(tx).filter { it.first == id }.forEach { (_, v) -> if (v > 0) inMinor += v else outMinor -= v } }
        AccountDetailState(
            d, d.balances[acc.id] ?: 0L, inMinor, outMinor,
            FinanceRules.filter(d.transactions, FinanceRules.TxFilter(accountId = id), d.categories).take(30),
            goalsFor(d, id, null),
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

    fun setBalance(minor: Long) = viewModelScope.launch { finance.setBalance(id, minor) }
    fun remove(done: (RemoveResult) -> Unit) = viewModelScope.launch { done(finance.removeAccount(id)) }
    fun restore() = viewModelScope.launch { finance.restoreAccount(id) }

    fun saveGoal(existing: SavingsGoal?, currency: String, minor: Long, name: String) = viewModelScope.launch {
        val now = finance.nowMillis()
        finance.saveGoal(
            existing?.copy(name = name, targetMinor = minor)
                ?: SavingsGoal(finance.newId(), name, id, null, minor, currency, now, finance.today(), false),
        )
    }
    fun deleteGoal(goalId: String) = viewModelScope.launch { finance.deleteGoal(goalId) }
}

@Composable
fun AccountDetailScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: AccountDetailViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    var balanceSheet by rememberSaveable { mutableStateOf(false) }
    var goalSheet by rememberSaveable { mutableStateOf<String?>(null) } // goal id or "new"
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val acc = st?.data?.account(viewModel.id)
    LrScaffold(
        title = acc?.name.orEmpty(), onBack = onBack,
        actions = { LrIconButton(LrIcon.Edit, stringResource(R.string.fin_edit_account), { navigate(FinanceAccountEditRoute(viewModel.id)) }) },
    ) { pad ->
        val s = st ?: return@LrScaffold
        val a = acc ?: return@LrScaffold
        Box(Modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
                LrCardColumn(spacing = LrSpacing.s8) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        app.liferpg.core.design.icon.LrIcon(LrIcon.byKey(a.icon, accountTypeIcon(a.type)), null, tint = c.named(a.color), size = 24.dp)
                        Text(stringResource(accountTypeName(a.type)) + " · " + a.currency + if (a.archived) " · " + stringResource(R.string.fin_archived) else "", style = t.body, color = c.textMuted)
                    }
                    Text(money.of(s.balanceMinor, a.currency), style = t.counterXl, color = if (s.balanceMinor < 0) c.warning else c.text, maxLines = 1)
                    StatLine(stringResource(R.string.fin_month_in), money.signed(s.monthIn, a.currency), c.success)
                    StatLine(stringResource(R.string.fin_month_out), money.signed(-s.monthOut, a.currency))
                    StatLine(stringResource(R.string.fin_opening), money.of(a.openingMinor, a.currency), c.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        LrSecondaryButton(stringResource(R.string.fin_set_balance), { balanceSheet = true }, icon = LrIcon.Edit)
                    }
                }
                Section(stringResource(R.string.fin_goal)) {
                    s.goals.forEach { g -> GoalCard(g) { goalSheet = g.goal.id } }
                    if (s.goals.isEmpty()) LrSecondaryButton(stringResource(R.string.fin_goal_new), { goalSheet = "new" }, icon = LrIcon.Goal)
                }
                Section(stringResource(R.string.fin_recent)) {
                    if (s.recent.isEmpty()) EmptyText(stringResource(R.string.fin_history_empty))
                    s.recent.forEach { tx -> TransactionRow(tx, s.data, a.id, onClick = { viewModel.edit(tx) }) }
                    LrTertiaryButton(stringResource(R.string.fin_show_all), { navigate(FinanceHistoryRoute(accountId = a.id)) })
                }
                if (a.archived) LrSecondaryButton(stringResource(R.string.fin_unarchive), { viewModel.restore() }, icon = LrIcon.Archive)
                else LrDangerButton(stringResource(R.string.fin_remove_account), { confirmRemove = true }, icon = LrIcon.Delete)
            }
            deleted?.let {
                LaunchedEffect(it) { delay(UNDO_WINDOW_MS); viewModel.clearDeleted() }
                LrToast(stringResource(R.string.fin_deleted), LrToastKind.Info, Modifier.align(Alignment.BottomCenter).padding(bottom = LrSpacing.s16),
                    actionLabel = stringResource(R.string.fin_undo), onAction = viewModel::undo)
            }
        }
        if (balanceSheet) {
            AmountPadSheet(
                title = stringResource(R.string.fin_set_balance), initialMinor = s.balanceMinor, currency = a.currency,
                onDismiss = { balanceSheet = false }, onSave = { v, _ -> viewModel.setBalance(v) },
                caption = stringResource(R.string.fin_set_balance_caption), allowNegative = true,
            )
        }
        goalSheet?.let { gid ->
            val existing = s.goals.firstOrNull { it.goal.id == gid }?.goal
            GoalSheet(
                existing, existing?.currency ?: a.currency, s.balanceMinor, isAccountGoal = true,
                onDismiss = { goalSheet = null },
                onSave = { v, name -> viewModel.saveGoal(existing, a.currency, v, name) },
                onDelete = existing?.let { e -> { viewModel.deleteGoal(e.id) } },
            )
        }
    }
    if (confirmRemove) {
        LrDialog(
            title = stringResource(R.string.fin_remove_account), body = stringResource(R.string.fin_remove_account_body),
            confirmText = stringResource(R.string.fin_remove), onConfirm = { confirmRemove = false; viewModel.remove { onBack() } },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { confirmRemove = false }, destructive = true, icon = LrIcon.Delete,
        )
    }
    sheet?.let { TransactionSheet(it, onDismiss = viewModel::closeSheet, onDeleted = viewModel::onDeleted) }
}

// ====================================================================== account edit

data class AccountForm(
    val loaded: Boolean = false,
    val id: String? = null,
    val name: String = "",
    val type: AccountType = AccountType.CARD,
    val currency: String = Currencies.DEFAULT_BASE,
    val opening: String = "",
    val icon: String = LrIcon.FCard.key,
    val color: String = "secondary",
    val hasHistory: Boolean = false,
    val error: Int? = null,
)

@HiltViewModel
class AccountEditViewModel @Inject constructor(private val finance: FinanceRepository, handle: SavedStateHandle) : ViewModel() {
    private val route = handle.toRoute<FinanceAccountEditRoute>()
    private val _form = MutableStateFlow(AccountForm())
    val form: StateFlow<AccountForm> = _form.asStateFlow()

    init {
        viewModelScope.launch {
            val d = finance.data.first()
            val a = route.id?.let { d.account(it) }
            _form.value = if (a != null) AccountForm(
                true, a.id, a.name, a.type, a.currency, MoneyFormat.plain(a.openingMinor), a.icon, a.color,
                hasHistory = d.transactions.any { it.accountId == a.id || it.toAccountId == a.id },
            ) else AccountForm(loaded = true, currency = d.rates.base)
        }
    }

    fun edit(op: (AccountForm) -> AccountForm) { _form.value = op(_form.value).copy(error = null) }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (f.name.isBlank()) { _form.value = f.copy(error = R.string.fin_err_name); return }
        val raw = f.opening.trim()
        val negative = raw.startsWith("-") || raw.startsWith("−")
        val opening = if (raw.isEmpty()) 0L else MoneyFormat.parse(raw.trimStart('-', '−'))?.let { if (negative) -it else it }
            ?: run { _form.value = f.copy(error = R.string.fin_err_amount); return }
        viewModelScope.launch {
            finance.saveAccount(AccountDraft(f.id, f.name, f.type, f.currency, opening, f.icon, f.color))
            onDone()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountEditScreen(onDone: () -> Unit, viewModel: AccountEditViewModel = hiltViewModel()) {
    val f by viewModel.form.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    LrScaffold(title = stringResource(if (f.id == null) R.string.fin_add_account else R.string.fin_edit_account), onBack = onDone) { pad ->
        if (!f.loaded) return@LrScaffold
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            LrTextField(f.name, { v -> viewModel.edit { it.copy(name = v.take(40)) } }, label = stringResource(R.string.fin_name))
            Section(stringResource(R.string.fin_account_type)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    AccountType.entries.forEach { ty ->
                        LrFilterChip(stringResource(accountTypeName(ty)), f.type == ty, { viewModel.edit { it.copy(type = ty, icon = accountTypeIcon(ty).key) } })
                    }
                }
            }
            Section(stringResource(R.string.fin_currency)) {
                LrSegmentedControl(Currencies.supported.map { it.code to "${it.symbol} ${it.code}" }, f.currency, { cur -> viewModel.edit { if (it.hasHistory) it else it.copy(currency = cur) } })
                if (f.hasHistory) Text(stringResource(R.string.fin_currency_change_hint), style = t.bodySmall, color = c.textMuted)
            }
            LrTextField(
                f.opening, { v -> viewModel.edit { it.copy(opening = v.take(16)) } }, label = stringResource(R.string.fin_opening),
                helper = stringResource(R.string.fin_opening_hint), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Section(stringResource(R.string.fin_look)) {
                LrIconPicker(LrIcon.FinanceChoices, LrIcon.byKey(f.icon, LrIcon.FCard), { ic -> viewModel.edit { it.copy(icon = ic.key) } }, c.named(f.color),
                    describe = { stringResource(R.string.fin_icon_option, it.key) })
                LrColorPicker(f.color, { k -> viewModel.edit { it.copy(color = k) } }, describe = { colorName(it) })
            }
            f.error?.let { Text(stringResource(it), style = t.bodySmall, color = c.danger) }
            LrPrimaryButton(stringResource(DR.string.common_save), { viewModel.save(onDone) }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
        }
    }
}
