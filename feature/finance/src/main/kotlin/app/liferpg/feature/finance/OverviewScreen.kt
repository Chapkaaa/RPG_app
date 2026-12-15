package app.liferpg.feature.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.design.component.LrBar
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth
import javax.inject.Inject

data class OverviewState(val data: FinanceData, val overview: FinanceRules.MonthOverview, val isCurrent: Boolean)

@HiltViewModel
class OverviewViewModel @Inject constructor(finance: FinanceRepository, private val handle: SavedStateHandle) : ViewModel() {
    private val initial = handle.toRoute<FinanceOverviewRoute>().month
    private val month = handle.getStateFlow(KEY, initial ?: "")

    val state: StateFlow<OverviewState?> = combine(finance.data, month) { d, m ->
        val now = YearMonth.from(d.today)
        val ym = m.takeIf { it.isNotEmpty() }?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: now
        OverviewState(d, FinanceRules.overview(ym, d.transactions, d.categories, d.rates), ym == now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun shift(by: Long) {
        val cur = state.value?.overview?.month ?: return
        handle[KEY] = cur.plusMonths(by).toString()
    }

    // Not "month": the route argument of that name already lives in the handle (null when absent).
    private companion object { const val KEY = "overview_month" }
}

@Composable
fun OverviewScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: OverviewViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    LrScaffold(title = stringResource(R.string.fin_overview), onBack = onBack) { pad ->
        val s = st ?: return@LrScaffold
        val o = s.overview
        val base = s.data.rates.base
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LrIconButton(LrIcon.Chevron, stringResource(R.string.fin_prev_month), { viewModel.shift(-1) }, Modifier.rotate(180f))
                Text(money.month(o.month), style = t.h2, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                LrIconButton(LrIcon.Chevron, stringResource(R.string.fin_next_month), { viewModel.shift(1) }, enabled = !s.isCurrent)
            }
            LrCardColumn(spacing = LrSpacing.s8) {
                val max = maxOf(o.incomeMinor, o.expenseMinor).coerceAtLeast(1)
                Text(stringResource(R.string.fin_income_total), style = t.bodySmall, color = c.textMuted)
                Text(money.signed(o.incomeMinor, base), style = t.counter, color = c.success)
                LrBar(o.incomeMinor.toFloat() / max, { SolidColor(c.success) })
                Text(stringResource(R.string.fin_expense_total), style = t.bodySmall, color = c.textMuted)
                Text(money.signed(-o.expenseMinor, base), style = t.counter, color = c.text)
                LrBar(o.expenseMinor.toFloat() / max, { SolidColor(c.text) })
                StatLine(stringResource(R.string.fin_net), money.signed(o.netMinor, base), if (o.netMinor >= 0) c.success else c.text)
            }
            Section(stringResource(R.string.fin_by_category)) {
                if (o.expenses.isEmpty()) EmptyText(stringResource(R.string.fin_overview_empty))
                CategoryBars(s.data, o.expenses, o.expenseMinor, base, income = false, navigate)
            }
            Section(stringResource(R.string.fin_by_income)) {
                if (o.incomes.isEmpty()) EmptyText(stringResource(R.string.fin_overview_empty))
                CategoryBars(s.data, o.incomes, o.incomeMinor, base, income = true, navigate)
            }
            LrTertiaryButton(stringResource(R.string.fin_history), { navigate(FinanceHistoryRoute()) })
        }
    }
}

@Composable
private fun CategoryBars(d: FinanceData, rows: List<Pair<String, Long>>, total: Long, base: String, income: Boolean, navigate: (Any) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    rows.forEach { (id, v) ->
        val cat = d.category(id)
        val pct = if (total > 0) ((v * 100 + total / 2) / total).toInt() else 0
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.fin_open)) { navigate(FinanceCategoryRoute(id)) }
                .padding(vertical = LrSpacing.s4),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s4),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                app.liferpg.core.design.icon.LrIcon(LrIcon.byKey(cat?.icon, LrIcon.Finance), null, tint = c.named(cat?.color), size = 20.dp)
                Text(cat?.name ?: stringResource(R.string.fin_unknown), style = t.body, color = c.text, modifier = Modifier.weight(1f), maxLines = 1)
                Text(if (income) money.signed(v, base) else money.of(v, base), style = t.counterSmall, color = if (income) c.success else c.text)
                Text("$pct%", style = t.counterTiny, color = c.textMuted)
            }
            LrBar(if (total > 0) v.toFloat() / total else 0f, { SolidColor(c.named(cat?.color)) }, height = 6.dp)
        }
    }
}
