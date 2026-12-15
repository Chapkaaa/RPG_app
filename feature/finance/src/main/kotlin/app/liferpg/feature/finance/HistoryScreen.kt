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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.liferpg.core.data.finance.CategoryKind
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.finance.Transaction
import app.liferpg.core.data.tags.Tag
import app.liferpg.core.data.tags.TagsRepository
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSearchField
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

enum class HistoryPeriod { WEEK, MONTH, LAST_MONTH, ALL }

data class HistoryFilter(
    val period: HistoryPeriod = HistoryPeriod.MONTH,
    val accountId: String? = null,
    val categoryId: String? = null,
    val tagId: String? = null,
    val query: String = "",
)

data class HistoryDay(val date: LocalDate, val items: List<Transaction>, val netMinor: Long)

data class HistoryState(val data: FinanceData, val filter: HistoryFilter, val days: List<HistoryDay>, val tags: List<Tag>)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val finance: FinanceRepository,
    tags: TagsRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val route = handle.toRoute<FinanceHistoryRoute>()
    private val _filter = MutableStateFlow(
        HistoryFilter(
            period = if (route.accountId != null || route.categoryId != null) HistoryPeriod.ALL else HistoryPeriod.MONTH,
            accountId = route.accountId, categoryId = route.categoryId,
        ),
    )
    val filter: StateFlow<HistoryFilter> = _filter.asStateFlow()

    val state: StateFlow<HistoryState?> = combine(finance.data, _filter, tags.tags) { d, f, t ->
        val range = when (f.period) {
            HistoryPeriod.WEEK -> FinanceRules.range(app.liferpg.core.data.finance.FinPeriod.WEEK, d.today)
            HistoryPeriod.MONTH -> FinanceRules.month(YearMonth.from(d.today))
            HistoryPeriod.LAST_MONTH -> FinanceRules.month(YearMonth.from(d.today).minusMonths(1))
            HistoryPeriod.ALL -> null
        }
        val list = FinanceRules.filter(d.transactions, FinanceRules.TxFilter(f.accountId, f.categoryId, range, f.tagId, query = f.query), d.categories)
        val days = list.groupBy { it.date }.map { (date, items) ->
            HistoryDay(date, items, FinanceRules.net(items, app.liferpg.core.data.finance.DateRange(date, date), d.rates))
        }
        HistoryState(d, f, days, t)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _sheet = MutableStateFlow<TxRequest?>(null)
    val sheet: StateFlow<TxRequest?> = _sheet.asStateFlow()
    private val _deleted = MutableStateFlow<String?>(null)
    val deleted: StateFlow<String?> = _deleted.asStateFlow()

    fun update(op: (HistoryFilter) -> HistoryFilter) { _filter.value = op(_filter.value) }
    fun edit(tx: Transaction) { _sheet.value = TxRequest(tx.type, editId = tx.id) }
    fun closeSheet() { _sheet.value = null }
    fun onDeleted(id: String) { _deleted.value = id }
    fun clearDeleted() { _deleted.value = null }
    fun undo() {
        val id = _deleted.value ?: return
        _deleted.value = null
        viewModelScope.launch { finance.restoreTransaction(id) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, @Suppress("UNUSED_PARAMETER") navigate: (Any) -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    var pick by rememberSaveable { mutableStateOf<String?>(null) } // account | category | tag

    LrScaffold(title = stringResource(R.string.fin_history), onBack = onBack) { pad ->
        val s = st ?: return@LrScaffold
        val f = s.filter
        Box(Modifier.fillMaxSize().padding(pad)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8), modifier = Modifier.fillMaxSize()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        LrSearchField(f.query, { q -> viewModel.update { it.copy(query = q) } }, stringResource(R.string.fin_search_notes))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                            listOf(
                                HistoryPeriod.WEEK to R.string.fin_period_week, HistoryPeriod.MONTH to R.string.fin_period_month,
                                HistoryPeriod.LAST_MONTH to R.string.fin_period_last_month, HistoryPeriod.ALL to R.string.fin_period_all,
                            ).forEach { (p, res) -> LrFilterChip(stringResource(res), f.period == p, { viewModel.update { it.copy(period = p) } }) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                            LrFilterChip(s.data.account(f.accountId)?.name ?: stringResource(R.string.fin_filter_account), f.accountId != null || pick == "account",
                                { if (f.accountId != null) viewModel.update { it.copy(accountId = null) } else pick = if (pick == "account") null else "account" })
                            LrFilterChip(s.data.category(f.categoryId)?.name ?: stringResource(R.string.fin_filter_category), f.categoryId != null || pick == "category",
                                { if (f.categoryId != null) viewModel.update { it.copy(categoryId = null) } else pick = if (pick == "category") null else "category" })
                            if (s.tags.isNotEmpty()) {
                                LrFilterChip(s.tags.firstOrNull { it.id == f.tagId }?.name ?: stringResource(R.string.fin_filter_tag), f.tagId != null || pick == "tag",
                                    { if (f.tagId != null) viewModel.update { it.copy(tagId = null) } else pick = if (pick == "tag") null else "tag" })
                            }
                        }
                        when (pick) {
                            "account" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                                s.data.accounts.forEach { a -> LrFilterChip(a.name, false, { viewModel.update { it.copy(accountId = a.id) }; pick = null }, dotColor = c.named(a.color)) }
                            }
                            "category" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                                val cats = s.data.categories
                                (cats.filter { it.kind == CategoryKind.EXPENSE } + cats.filter { it.kind == CategoryKind.INCOME }).forEach { cat ->
                                    LrFilterChip(if (cat.parentId != null) "· ${cat.name}" else cat.name, false, { viewModel.update { it.copy(categoryId = cat.id) }; pick = null }, dotColor = c.named(cat.color))
                                }
                            }
                            "tag" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                                s.tags.forEach { tag -> LrFilterChip(tag.name, false, { viewModel.update { it.copy(tagId = tag.id) }; pick = null }, dotColor = c.named(tag.color)) }
                            }
                        }
                    }
                }
                if (s.days.isEmpty()) item { EmptyText(stringResource(R.string.fin_history_empty)) }
                s.days.forEach { day ->
                    item(key = "h-${day.date}") {
                        Row(Modifier.fillMaxWidth().padding(top = LrSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                            Text(money.dayHeader(day.date), style = t.label, color = c.secondary, modifier = Modifier.weight(1f))
                            if (day.netMinor != 0L) Text(money.signed(day.netMinor, s.data.rates.base), style = t.counterTiny, color = if (day.netMinor > 0) c.success else c.textMuted)
                        }
                    }
                    items(day.items, key = { it.id }) { tx ->
                        TransactionRow(tx, s.data, f.accountId, onClick = { viewModel.edit(tx) })
                    }
                }
                item { Box(Modifier.padding(bottom = 96.dp)) }
            }
            deleted?.let {
                LaunchedEffect(it) { delay(UNDO_WINDOW_MS); viewModel.clearDeleted() }
                LrToast(
                    stringResource(R.string.fin_deleted), LrToastKind.Info, Modifier.align(Alignment.BottomCenter).padding(bottom = LrSpacing.s16),
                    actionLabel = stringResource(R.string.fin_undo), onAction = viewModel::undo,
                )
            }
        }
    }
    sheet?.let { TransactionSheet(it, onDismiss = viewModel::closeSheet, onDeleted = viewModel::onDeleted) }
}

