package app.liferpg.feature.habits

import androidx.compose.runtime.remember
import app.liferpg.core.design.component.LrTapBarChart
import app.liferpg.core.design.R as DR

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.habits.Cell
import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.HabitDetail
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitRules
import app.liferpg.core.data.habits.QuitMode
import app.liferpg.core.data.habits.RelapseRecord
import app.liferpg.core.design.component.HeatState
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrHeatLegend
import app.liferpg.core.design.component.LrHeatmap
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrStreakFlame
import app.liferpg.core.design.component.LrTagChip
import app.liferpg.core.design.component.LrToggle
import app.liferpg.core.design.component.QuitCounter
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import app.liferpg.core.design.theme.stat
import app.liferpg.feature.hero.GameText
import app.liferpg.feature.hero.toLr
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HabitDetailScreen(onBack: () -> Unit, onEdit: (String) -> Unit, viewModel: HabitDetailViewModel = hiltViewModel()) {
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LrScaffold(
        title = detail?.card?.habit?.name.orEmpty(),
        onBack = onBack,
        actions = { LrIconButton(LrIcon.Edit, stringResource(R.string.habit_edit), { onEdit(viewModel.id) }) },
    ) { pad ->
        val d = detail ?: return@LrScaffold
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s24),
        ) {
            Header(d)
            if (d.card.habit.kind == HabitKind.POSITIVE) PositiveBody(d, viewModel) else QuitBody(d, viewModel)
            Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                LrSecondaryButton(stringResource(if (d.card.habit.archived) R.string.habit_unarchive else R.string.habit_archive), { viewModel.archive(!d.card.habit.archived) }, icon = LrIcon.Archive)
                LrDangerButton(stringResource(R.string.habit_delete), { confirmDelete = true }, icon = LrIcon.Delete)
            }
        }
    }
    if (confirmDelete) {
        LrDialog(
            title = stringResource(R.string.habit_delete_title), body = stringResource(R.string.habit_delete_body),
            confirmText = stringResource(R.string.habit_delete), onConfirm = { confirmDelete = false; viewModel.delete(onBack) },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { confirmDelete = false },
            destructive = true, icon = LrIcon.Delete,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(d: HabitDetail) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val h = d.card.habit
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
        app.liferpg.core.design.icon.LrIcon(LrIcon.byKey(h.icon), null, tint = c.named(h.color), size = 32.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (h.kind == HabitKind.POSITIVE) scheduleText(h) + if (!h.strict) " · " + stringResource(R.string.habit_not_strict) else ""
                else stringResource(if (h.quitMode == QuitMode.QUIT) R.string.quit_mode_quit else R.string.quit_mode_reduce),
                style = t.body, color = c.textMuted,
            )
            if (h.description.isNotBlank()) Text(h.description, style = t.bodySmall, color = c.textMuted)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        h.allStats.forEach { st -> LrTagChip(stringResource(GameText.stat(st)), c.stat(st.toLr())) }
        LrTagChip(stringResource(GameText.difficulty(h.difficulty)), null)
    }
}

@Composable
private fun PositiveBody(d: HabitDetail, vm: HabitDetailViewModel) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val h = d.card.habit
    val state = d.card.todayState
    LrCardColumn(Modifier.fillMaxWidth()) {
        LrSectionLabel(stringResource(R.string.habit_today))
        if (state != null) {
            Text(stringResource(stateLabel(state)), style = t.h3, color = if (state == DayState.FAILED) c.danger else c.secondary)
            LrSecondaryButton(stringResource(R.string.habit_action_clear), vm::clear, icon = LrIcon.Undo)
        } else {
            val canLog = !d.today.isBefore(h.startDay) && (d.card.dueToday || h.isFlexible || h.schedule == app.liferpg.core.data.habits.ScheduleType.OPTIONAL)
            if (!canLog) Text(stringResource(R.string.habit_not_due_today), style = t.body, color = c.textMuted)
            if (canLog) {
                LrPrimaryButton(stringResource(R.string.habit_action_done), vm::done, Modifier.fillMaxWidth(), icon = LrIcon.Check, glowing = true)
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrSecondaryButton(stringResource(R.string.habit_action_skip), vm::skip, icon = LrIcon.Skip)
                    if (HabitRules.canFail(h)) LrDangerButton(stringResource(R.string.habit_action_fail), vm::fail, icon = LrIcon.Fail)
                }
            }
        }
        d.card.periodProgress?.let { (done, req) -> Text(stringResource(R.string.habit_period_progress, done, req), style = t.counterSmall, color = c.textMuted) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LrSpacing.s24), verticalAlignment = Alignment.CenterVertically) {
        LrStreakFlame(d.card.streak.current, streakText(d.card.streak.current, d.card.streak.unit))
        Column {
            Text(stringResource(R.string.habit_best_streak, streakText(d.card.streak.best, d.card.streak.unit)), style = t.body, color = c.text)
            d.card.completionRate?.let { Text(stringResource(R.string.habit_completion_rate, (it * 100).toInt()), style = t.body, color = c.text) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        LrSectionLabel(stringResource(R.string.habit_heatmap))
        // 12 weeks, oldest first, rows of 14 days ending today
        val days = (83 downTo 0).map { d.today.minusDays(it.toLong()) }
        val cells = days.map { HabitRules.cell(h, it, d.entries, d.today) }
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        val dayFmt = remember(locale) { java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", locale) }
        val stateWords = mapOf(
            HeatState.DONE to stringResource(R.string.legend_done), HeatState.SKIPPED to stringResource(R.string.legend_rest),
            HeatState.MISSED to stringResource(R.string.legend_missed), HeatState.OPEN to stringResource(R.string.legend_open),
        )
        val tips = cells.mapIndexed { i, cell -> days[i].format(dayFmt) + (stateWords[cell.toHeat()]?.let { " · $it" } ?: "") }
        LrHeatmap(cells.map { it.toHeat() }, heatSummary(cells), tooltip = { tips[it] }, tapHint = stringResource(R.string.chart_tap_hint))
        LrHeatLegend(
            listOf(
                HeatState.DONE to stringResource(R.string.legend_done), HeatState.SKIPPED to stringResource(R.string.legend_rest),
                HeatState.MISSED to stringResource(R.string.legend_missed), HeatState.OPEN to stringResource(R.string.legend_open),
            ),
        )
        if (cells.none { it != Cell.OFF }) Text(stringResource(R.string.habit_heatmap_empty), style = t.bodySmall, color = c.textMuted)
    }
}

@Composable
private fun QuitBody(d: HabitDetail, vm: HabitDetailViewModel) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val h = d.card.habit
    val q = d.card.quit ?: return
    var slipOpen by rememberSaveable { mutableStateOf(false) }
    var seconds by rememberSaveable { mutableStateOf(false) }
    var deleteSlip by rememberSaveable { mutableStateOf<String?>(null) }
    val units = elapsedUnits()
    val res = androidx.compose.ui.platform.LocalResources.current
    QuitCounter(
        label = stringResource(R.string.quit_clean_for),
        sinceMillis = d.card.quitResetAt ?: h.startedAt,
        now = vm::now,
        units = units,
        accessibilityText = { p ->
            listOf(
                res.getQuantityString(R.plurals.words_days, p.days.toInt(), p.days.toInt()),
                res.getQuantityString(R.plurals.words_hours, p.hours.toInt(), p.hours.toInt()),
                res.getQuantityString(R.plurals.words_minutes, p.minutes.toInt(), p.minutes.toInt()),
            ).joinToString(" ")
        },
        bestText = stringResource(R.string.quit_best, compactElapsed(q.bestMillis)),
        actionLabel = stringResource(if (h.quitMode == QuitMode.REDUCE) R.string.quit_log_use else R.string.quit_slipped),
        onAction = { slipOpen = true },
        hint = if (h.quitMode == QuitMode.REDUCE) stringResource(R.string.quit_reduce_week, q.usedThisWeek, h.allowedPerWeek) else stringResource(R.string.quit_hint),
        showSeconds = seconds,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.quit_show_seconds), style = t.body, color = c.text, modifier = Modifier.weight(1f))
        LrToggle(seconds, { seconds = it }, stringResource(R.string.quit_show_seconds))
    }
    LrCardColumn(Modifier.fillMaxWidth(), spacing = LrSpacing.s8) {
        StatLine(stringResource(R.string.quit_relapses), pluralStringResource(R.plurals.count_times, q.relapseCount, q.relapseCount))
        if (h.quitMode == QuitMode.REDUCE) StatLine(stringResource(R.string.quit_uses_total), q.occurrenceCount.toString())
        StatLine(stringResource(R.string.quit_average), compactElapsed(q.averageMillis))
        StatLine(stringResource(R.string.quit_best_label), compactElapsed(q.bestMillis))
        q.moneySavedMinor?.let { StatLine(stringResource(R.string.quit_money_saved), MoneyFormat.format(it, h.currency)) }
    }
    if (q.periods.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            LrSectionLabel(stringResource(R.string.quit_periods_chart))
            // the last closed periods plus the current one; tap a bar for its dates and length
            val bounds = (q.periodBounds.takeLast(11) + (q.currentStart to q.currentStart + q.currentMillis))
            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            val zone = vm.zone()
            val fmt = remember(locale) { java.time.format.DateTimeFormatter.ofPattern("d MMM", locale) }
            fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            val nowWord = stringResource(R.string.quit_period_now)
            val tips = bounds.mapIndexed { i, (a, b) ->
                val end = if (i == bounds.lastIndex) nowWord else day(b).format(fmt)
                "${day(a).format(fmt)} – $end · ${compactElapsed(b - a)}"
            }
            val every = (bounds.size / 4).coerceAtLeast(1)
            LrTapBarChart(
                values = bounds.map { (a, b) -> ((b - a) / 3_600_000L).coerceAtLeast(1) },
                labels = bounds.mapIndexed { i, (_, b) -> if (i % every == 0 && i + every <= bounds.size) day(b).format(java.time.format.DateTimeFormatter.ofPattern("d.MM", locale)) else "" },
                tooltip = { tips[it] },
                accessibilityText = stringResource(R.string.quit_periods_a11y, bounds.size, compactElapsed(bounds.maxOf { (a, b) -> b - a })),
                tapHint = stringResource(R.string.chart_tap_hint),
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        LrSectionLabel(stringResource(R.string.quit_history))
        if (d.relapses.isEmpty()) Text(stringResource(R.string.quit_history_empty), style = t.bodySmall, color = c.textMuted)
        d.relapses.take(30).forEach { r -> SlipRow(r) { deleteSlip = r.id } }
    }
    if (slipOpen) SlipSheet(h, vm.now(), vm.zone(), onDismiss = { slipOpen = false }) { at, sev, note -> vm.slip(at, sev, note); slipOpen = false }
    deleteSlip?.let { id ->
        LrDialog(
            title = stringResource(R.string.quit_delete_slip_title), body = stringResource(R.string.quit_delete_slip_body),
            confirmText = stringResource(R.string.habit_delete), onConfirm = { vm.deleteSlip(id); deleteSlip = null },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { deleteSlip = null }, destructive = true, icon = LrIcon.Delete,
        )
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.textMuted, modifier = Modifier.weight(1f))
        Text(value, style = LifeRpgTheme.type.counterSmall, color = LifeRpgTheme.colors.text)
    }
}

@Composable
private fun SlipRow(r: RelapseRecord, onDelete: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).format(Instant.ofEpochMilli(r.occurredAt).atZone(java.time.ZoneId.systemDefault()))
    val kind = stringResource(
        when {
            r.withinAllowance -> R.string.slip_within_allowance
            r.severity == app.liferpg.game.RelapseSeverity.MAJOR -> R.string.severity_major
            else -> R.string.severity_minor
        },
    )
    LrListRow(
        title = time,
        subtitle = listOfNotNull(kind, r.note).joinToString(" · "),
        leading = if (r.withinAllowance) LrIcon.Check else LrIcon.Fail,
        trailing = { LrIconButton(LrIcon.Delete, stringResource(R.string.quit_delete_slip_title), onDelete) },
    )
}

