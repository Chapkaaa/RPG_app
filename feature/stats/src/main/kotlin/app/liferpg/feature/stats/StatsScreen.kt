package app.liferpg.feature.stats

import app.liferpg.feature.hero.R as HeroR
import app.liferpg.feature.hero.AchievementText
import app.liferpg.feature.hero.rarity
import app.liferpg.feature.hero.rarityWord
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.progress.StatsPeriod
import app.liferpg.core.data.progress.StatsRepository
import app.liferpg.core.data.progress.StatsSnapshot
import app.liferpg.core.design.component.LrBar
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrRadarChart
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrStepChart
import app.liferpg.core.design.component.LrTapBarChart
import app.liferpg.core.design.component.RadarAxis
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.LrStat
import app.liferpg.core.design.theme.stat
import app.liferpg.feature.hero.GameText
import app.liferpg.game.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val stats: StatsRepository,
    game: GameRepository,
    private val handle: SavedStateHandle,
) : ViewModel() {
    val period: StateFlow<StatsPeriod> = handle.getStateFlow(KEY, StatsPeriod.D30)

    /** Recomputed when the period or the hero (ledger) changes. */
    val snapshot: StateFlow<StatsSnapshot?> = combine(period, game.hero.filterNotNull().map { it.ledgerSize to it.today }) { p, _ -> p }
        .map { p -> runCatching { stats.compute(p) }.getOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPeriod(p: StatsPeriod) { handle[KEY] = p }

    private companion object { const val KEY = "stats_period" }
}

internal fun Stat.toLr(): LrStat = LrStat.valueOf(name)

@Composable
internal fun money(minor: Long, currency: String, signed: Boolean = false): String {
    val locale = LocalConfiguration.current.locales[0]
    return MoneyFormat.format(minor, currency, if (signed) MoneyFormat.Sign.ALWAYS else MoneyFormat.Sign.AUTO, locale = locale)
}

@Composable
fun StatsScreen(onBack: () -> Unit, navigate: (Any) -> Unit, onOpenSettings: () -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val s by viewModel.snapshot.collectAsStateWithLifecycle()
    LrScaffold(
        title = stringResource(R.string.stats_title),
        onBack = onBack,
        actions = {
            LrIconButton(LrIcon.Star, stringResource(HeroR.string.ach_title), { navigate(AchievementsRoute) })
            LrIconButton(LrIcon.Flag, stringResource(R.string.roadmap_title), { navigate(RoadmapRoute) })
            LrIconButton(LrIcon.Settings, stringResource(R.string.stats_settings), onOpenSettings)
        },
    ) { pad ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            LrSegmentedControl(
                listOf(
                    StatsPeriod.D7 to stringResource(R.string.stats_7d), StatsPeriod.D30 to stringResource(R.string.stats_30d),
                    StatsPeriod.D90 to stringResource(R.string.stats_90d), StatsPeriod.ALL to stringResource(R.string.stats_all),
                ),
                period, viewModel::setPeriod,
            )
            val snap = s ?: return@Column
            StatsBody(snap)
        }
    }
}

@Composable
fun StatsBody(s: StatsSnapshot) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val locale = LocalConfiguration.current.locales[0]
    val dayFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

    // ---- XP per day (weekly bars when the period is long)
    val long = s.xpPerDay.size > 62
    val bars: List<Pair<LocalDate, Long>> = if (!long) s.xpPerDay else
        s.xpPerDay.chunked(7).map { w -> w.first().first to w.sumOf { it.second } }
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(if (long) R.string.stats_xp_per_week else R.string.stats_xp_per_day), style = t.label, color = c.textMuted)
        Text(stringResource(R.string.stats_xp_total, s.totalXpInPeriod.toInt()), style = t.counter, color = c.text)
        val labelEvery = (bars.size / 4).coerceAtLeast(1)
        LrTapBarChart(
            values = bars.map { it.second },
            labels = bars.mapIndexed { i, (d, _) -> if (i % labelEvery == 0 && i + labelEvery <= bars.size) d.format(DateTimeFormatter.ofPattern("d.MM", locale)) else "" },
            tooltip = { i -> "${bars[i].first.format(dayFmt)}: +${bars[i].second} XP" },
            accessibilityText = stringResource(R.string.stats_xp_a11y, bars.size, bars.maxOfOrNull { it.second }?.toInt() ?: 0, s.totalXpInPeriod.toInt()),
            tapHint = stringResource(R.string.stats_tap_hint),
        )
    }

    // ---- level history
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.stats_level_history), style = t.label, color = c.textMuted)
        val span = ChronoUnit.DAYS.between(s.from, s.to).coerceAtLeast(1)
        val pts = s.levelHistory.map { (d, l) -> (ChronoUnit.DAYS.between(s.from, d).toFloat() / span) to l }
        val tips = s.levelHistory.map { (d, l) -> stringResource(R.string.stats_level_on, d.format(dayFmt), l) }
        LrStepChart(
            points = pts,
            tooltip = { i -> tips[i] },
            accessibilityText = stringResource(R.string.stats_level_a11y, s.levelHistory.first().second, s.levelHistory.last().second),
            tapHint = stringResource(R.string.stats_tap_hint),
        )
    }

    // ---- radar of the five stats
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.stats_radar), style = t.label, color = c.textMuted)
        val axes = Stat.entries.map { st -> RadarAxis(stringResource(GameText.statShort(st)), LrIcon.forStat(st.toLr()), c.stat(st.toLr()), s.statLevels.getValue(st).toFloat()) }
        val max = (s.statLevels.values.maxOrNull() ?: 1).coerceAtLeast(5).toFloat()
        val names = Stat.entries.map { st -> "${stringResource(GameText.stat(st))} ${s.statLevels[st]}" }
        LrRadarChart(
            axes, max, valueText = { it.value.toInt().toString() },
            accessibilityText = names.joinToString(", "),
        )
    }

    // ---- habits & quitting
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.stats_habits), style = t.label, color = c.textMuted)
        Line(stringResource(R.string.stats_completion), s.completionPermille?.let { "${it / 10}%" } ?: "—")
        s.completionPermille?.let { LrBar(it / 1000f, { SolidColor(c.primary) }, height = 6.dp) }
        Line(stringResource(R.string.stats_done_of_due), "${s.habitDone} / ${s.habitDue}")
        Line(stringResource(R.string.stats_good_bad), "${s.goodHabits} / ${s.badHabits}")
        Line(stringResource(R.string.stats_streaks), stringResource(R.string.stats_days_pair, s.currentStreak, s.bestStreak))
        Line(stringResource(R.string.stats_relapses), s.relapses.toString())
        Line(stringResource(R.string.stats_longest_clean), stringResource(R.string.stats_days, (s.longestCleanMillis / 86_400_000).toInt()))
    }

    // ---- tasks & notes
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.stats_tasks_notes), style = t.label, color = c.textMuted)
        Line(stringResource(R.string.stats_tasks_done), s.tasksCompleted.toString())
        Line(stringResource(R.string.stats_notes_created), s.notesCreated.toString())
        Line(stringResource(R.string.stats_words), s.wordsWritten.toString())
    }

    // ---- money
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.stats_money), style = t.label, color = c.textMuted)
        Line(stringResource(R.string.stats_money_in), money(s.moneyIn, s.currency, signed = true), c.success)
        Line(stringResource(R.string.stats_money_out), money(-s.moneyOut, s.currency, signed = true))
        Line(stringResource(R.string.stats_money_net), money(s.moneyNet, s.currency, signed = true), if (s.moneyNet >= 0) c.success else c.text)
        val top = s.expensesByCategory.take(6)
        val maxCat = top.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        top.forEach { (name, v) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Line(name, money(v, s.currency))
                LrBar(v.toFloat() / maxCat, { SolidColor(c.secondary) }, height = 6.dp)
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String, valueColor: Color = LifeRpgTheme.colors.text) {
    val t = LifeRpgTheme.type
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = t.body, color = LifeRpgTheme.colors.textMuted, modifier = Modifier.weight(1f), maxLines = 2)
        Text(value, style = t.counterSmall, color = valueColor, maxLines = 1)
    }
}
