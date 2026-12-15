package app.liferpg.feature.finance

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.finance.AccountDraft
import app.liferpg.core.data.finance.BudgetProgress
import app.liferpg.core.data.finance.CategoryDraft
import app.liferpg.core.data.finance.CategoryKind
import app.liferpg.core.data.finance.FinPeriod
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.finance.TxType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

enum class TokenKind { ACCOUNT, INCOME, EXPENSE }

data class TokenRef(val kind: TokenKind, val id: String)

data class BoardToken(
    val ref: TokenRef,
    val name: String,
    val icon: String,
    val color: String,
    /** Account: balance. Income / expense: total for the selected period. */
    val amountMinor: Long,
    val currency: String,
    /** Expense categories with a budget: this month's progress (budgets are monthly). */
    val budget: BudgetProgress? = null,
)

data class BoardState(
    val period: FinPeriod,
    val base: String,
    val totalMinor: Long,
    val periodIncomeMinor: Long,
    val periodExpenseMinor: Long,
    val accounts: List<BoardToken>,
    val incomes: List<BoardToken>,
    val expenses: List<BoardToken>,
)

@HiltViewModel
class FinanceBoardViewModel @Inject constructor(
    private val finance: FinanceRepository,
    private val handle: SavedStateHandle,
) : ViewModel() {

    val period: StateFlow<FinPeriod> = handle.getStateFlow(KEY_PERIOD, FinPeriod.MONTH)

    val board: StateFlow<BoardState?> = combine(finance.data, period) { d, p -> build(d, p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Open amount popup (kept across rotation). */
    private val _sheet = MutableStateFlow<TxRequest?>(null)
    val sheet: StateFlow<TxRequest?> = _sheet.asStateFlow()

    private val _deleted = MutableStateFlow<String?>(null)
    val deleted: StateFlow<String?> = _deleted.asStateFlow()

    fun setPeriod(p: FinPeriod) { handle[KEY_PERIOD] = p }

    fun seed(accounts: List<AccountDraft>, categories: List<CategoryDraft>) {
        viewModelScope.launch {
            finance.ensureSeeded(accounts, categories)
            finance.reconcileGame()
        }
    }

    /** A drop (or the tap path) from [src] onto [dst]. */
    fun open(src: TokenRef, dst: TokenRef) {
        _sheet.value = when {
            src.kind == TokenKind.ACCOUNT && dst.kind == TokenKind.EXPENSE -> TxRequest(TxType.EXPENSE, accountId = src.id, categoryId = dst.id)
            src.kind == TokenKind.ACCOUNT && dst.kind == TokenKind.ACCOUNT -> TxRequest(TxType.TRANSFER, accountId = src.id, toAccountId = dst.id)
            src.kind == TokenKind.INCOME && dst.kind == TokenKind.ACCOUNT -> TxRequest(TxType.INCOME, accountId = dst.id, categoryId = src.id)
            else -> return
        }
    }

    fun closeSheet() { _sheet.value = null }
    fun onDeleted(id: String) { _deleted.value = id }
    fun clearDeleted() { _deleted.value = null }
    fun undoDelete() {
        val id = _deleted.value ?: return
        _deleted.value = null
        viewModelScope.launch { finance.restoreTransaction(id) }
    }

    private fun build(d: FinanceData, p: FinPeriod): BoardState {
        val range = FinanceRules.range(p, d.today)
        val month = YearMonth.from(d.today)
        val exp = FinanceRules.rollUp(FinanceRules.categoryTotals(d.transactions, TxType.EXPENSE, range, d.rates), d.categories)
        val inc = FinanceRules.rollUp(FinanceRules.categoryTotals(d.transactions, TxType.INCOME, range, d.rates), d.categories)
        val top = d.categories.filter { it.parentId == null && !it.archived }
        return BoardState(
            period = p,
            base = d.rates.base,
            totalMinor = d.totalInBase,
            periodIncomeMinor = inc.values.sum(),
            periodExpenseMinor = exp.values.sum(),
            accounts = d.accounts.filter { !it.archived }.map {
                BoardToken(TokenRef(TokenKind.ACCOUNT, it.id), it.name, it.icon, it.color, d.balances[it.id] ?: 0L, it.currency)
            },
            incomes = top.filter { it.kind == CategoryKind.INCOME }.map {
                BoardToken(TokenRef(TokenKind.INCOME, it.id), it.name, it.icon, it.color, inc[it.id] ?: 0L, d.rates.base)
            },
            expenses = top.filter { it.kind == CategoryKind.EXPENSE }.map {
                BoardToken(
                    TokenRef(TokenKind.EXPENSE, it.id), it.name, it.icon, it.color, exp[it.id] ?: 0L, d.rates.base,
                    FinanceRules.budgetProgress(it.id, month, d.budgets, d.categories, d.transactions, d.rates),
                )
            },
        )
    }

    private companion object { const val KEY_PERIOD = "period" }
}
