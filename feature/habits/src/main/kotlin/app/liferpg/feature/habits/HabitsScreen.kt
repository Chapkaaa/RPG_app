package app.liferpg.feature.habits

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.HabitCard
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitRules
import app.liferpg.core.data.habits.StreakUnit
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrCheckbox
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrFab
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrHeatStrip
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import app.liferpg.core.design.theme.stat
import app.liferpg.feature.hero.GameText
import app.liferpg.feature.hero.toLr
import app.liferpg.game.Stat

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitsScreen(onBack: () -> Unit, onOpenDetail: (String) -> Unit, onCreate: (String) -> Unit, viewModel: HabitsViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val now by rememberNow(viewModel::now)
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var chooseKind by rememberSaveable { mutableStateOf(false) }
    var tokens by rememberSaveable { mutableStateOf(false) }
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type

    LrScaffold(title = stringResource(R.string.habits_title), onBack = onBack) { pad ->
        val u = ui ?: return@LrScaffold
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = LrSpacing.screen, end = LrSpacing.screen, top = LrSpacing.s8, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
            ) {
                item {
                    Text(
                        stringResource(R.string.habits_today_summary, u.overview.doneToday, u.overview.dueToday, u.overview.bestStreakDays),
                        style = t.counterSmall, color = c.textMuted,
                    )
                }
                item {
                    LrListRow(
                        pluralStringResource(R.plurals.habits_tokens_left, u.restTokens, u.restTokens),
                        leading = LrIcon.Star,
                        onClick = { tokens = true },
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        LrSegmentedControl(
                            listOf(null to stringResource(R.string.habits_filter_all), HabitKind.POSITIVE to stringResource(R.string.habits_filter_positive), HabitKind.NEGATIVE to stringResource(R.string.habits_filter_quit)),
                            u.filter.kind, viewModel::setKind,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                            Stat.entries.forEach { s -> LrFilterChip(stringResource(GameText.statShort(s)), u.filter.stat == s, { viewModel.setStat(s) }, dotColor = c.stat(s.toLr())) }
                            u.tags.forEach { tag -> LrFilterChip(tag.name, u.filter.tagId == tag.id, { viewModel.setTag(tag.id) }, dotColor = c.named(tag.color)) }
                        }
                    }
                }
                if (u.overview.cards.isEmpty()) {
                    item { Text(stringResource(R.string.habits_empty), style = t.body, color = c.textMuted, modifier = Modifier.padding(vertical = LrSpacing.s24)) }
                }
                val positives = u.visible.filter { it.habit.kind == HabitKind.POSITIVE }
                val quits = u.visible.filter { it.habit.kind == HabitKind.NEGATIVE }
                if (positives.isNotEmpty()) item { LrSectionLabel(stringResource(R.string.habits_section_positive)) }
                items(positives, key = { it.habit.id }) { card ->
                    PositiveRow(card, onOpen = { onOpenDetail(card.habit.id) }, onToggle = { viewModel.toggleDone(card) }, onLong = { actionsFor = card.habit.id })
                }
                if (quits.isNotEmpty()) item { LrSectionLabel(stringResource(R.string.habits_section_quit), color = c.violet) }
                items(quits, key = { it.habit.id }) { card -> QuitRow(card, now) { onOpenDetail(card.habit.id) } }
            }
            LrFab(LrIcon.Plus, stringResource(R.string.habits_add), { chooseKind = true }, Modifier.align(Alignment.BottomEnd).padding(LrSpacing.s16))
        }
    }

    actionsFor?.let { id ->
        val card = ui?.overview?.cards?.firstOrNull { it.habit.id == id }
        if (card != null) {
            LrBottomSheet(onDismiss = { actionsFor = null }, title = card.habit.name) {
                LrSecondaryButton(stringResource(R.string.habit_action_skip), { viewModel.skip(id); actionsFor = null }, Modifier.fillMaxWidth(), icon = LrIcon.Skip)
                if (HabitRules.canFail(card.habit)) LrDangerButton(stringResource(R.string.habit_action_fail), { viewModel.fail(id); actionsFor = null }, Modifier.fillMaxWidth(), icon = LrIcon.Fail)
                if (card.todayState != null) LrSecondaryButton(stringResource(R.string.habit_action_clear), { viewModel.clear(id); actionsFor = null }, Modifier.fillMaxWidth(), icon = LrIcon.Undo)
                Text(stringResource(R.string.habit_actions_today_only), style = t.bodySmall, color = c.textMuted)
            }
        } else actionsFor = null
    }
    if (chooseKind) {
        LrBottomSheet(onDismiss = { chooseKind = false }, title = stringResource(R.string.habits_add)) {
            LrListRow(stringResource(R.string.habit_kind_positive), subtitle = stringResource(R.string.habit_kind_positive_hint), leading = LrIcon.Habits,
                onClick = { chooseKind = false; onCreate(HabitKind.POSITIVE.name) })
            LrListRow(stringResource(R.string.habit_kind_quit), subtitle = stringResource(R.string.habit_kind_quit_hint), leading = LrIcon.StatWil,
                onClick = { chooseKind = false; onCreate(HabitKind.NEGATIVE.name) })
        }
    }
    if (tokens) {
        val u = ui
        LrBottomSheet(onDismiss = { tokens = false }, title = stringResource(R.string.tokens_title)) {
            Text(pluralStringResource(R.plurals.habits_tokens_left, u?.restTokens ?: 0, u?.restTokens ?: 0), style = t.h3, color = c.text)
            Text(stringResource(R.string.tokens_explain), style = t.bodySmall, color = c.textMuted)
            val misses = u?.refundable.orEmpty()
            if (misses.isEmpty()) Text(stringResource(R.string.tokens_none), style = t.body, color = c.textMuted)
            misses.take(10).forEach { m ->
                LrListRow(
                    m.habitName, subtitle = stringResource(R.string.tokens_miss_line, m.day, m.hp, m.statXp.toInt()),
                    leading = LrIcon.Fail,
                    trailing = { LrSecondaryButton(stringResource(R.string.tokens_use), { viewModel.applyToken(m); tokens = false }, enabled = (u?.restTokens ?: 0) > 0) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PositiveRow(card: HabitCard, onOpen: () -> Unit, onToggle: () -> Unit, onLong: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val h = card.habit
    val shape = LrShapes.listRow
    val actionsLabel = stringResource(R.string.habit_more_actions)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(c.surface)
            .then(if (card.todayState == DayState.DONE) Modifier.neonBorder(shape, 1.5.dp, c.primary) else Modifier)
            .combinedClickable(role = Role.Button, onLongClickLabel = actionsLabel, onLongClick = onLong, onClick = onOpen)
            .padding(start = LrSpacing.s12, end = LrSpacing.s4, top = LrSpacing.s8, bottom = LrSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8),
    ) {
        app.liferpg.core.design.icon.LrIcon(LrIcon.byKey(h.icon), null, tint = c.named(h.color))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(h.name, style = t.h3, color = c.text)
            val meta = buildList {
                h.allStats.forEach { st -> add(stringResource(GameText.statShort(st))) }
                add(card.periodProgress?.let { (d, r) -> stringResource(R.string.habit_period_progress, d, r) } ?: scheduleText(h))
                if (card.streak.current > 0) add(streakText(card.streak.current, card.streak.unit))
            }
            Text(meta.joinToString(" · "), style = t.bodySmall, color = c.textMuted)
            card.todayState?.let { Text(stringResource(stateLabel(it)), style = t.bodySmall, color = if (it == DayState.FAILED) c.danger else c.secondary) }
        }
        if (card.week.isNotEmpty()) LrHeatStrip(card.week.map { it.toHeat() }, heatSummary(card.week))
        val canCheck = card.dueToday || h.isFlexible || h.schedule == app.liferpg.core.data.habits.ScheduleType.OPTIONAL
        if (canCheck) LrCheckbox(card.todayState == DayState.DONE, { onToggle() }, stringResource(R.string.habit_done_today, h.name))
    }
}

@Composable
private fun QuitRow(card: HabitCard, now: Long, onOpen: () -> Unit) {
    val c = LifeRpgTheme.colors
    val since = card.quitResetAt ?: card.habit.startedAt
    LrListRow(
        title = card.habit.name,
        subtitle = card.quit?.let { stringResource(R.string.quit_best_short, compactElapsed(it.bestMillis)) },
        leading = LrIcon.byKey(card.habit.icon, LrIcon.StatWil),
        onClick = onOpen,
        trailing = { Text(compactElapsed(now - since), style = LifeRpgTheme.type.counterSmall, color = c.accent) },
    )
}

@Composable
internal fun streakText(n: Int, unit: StreakUnit): String = when (unit) {
    StreakUnit.DAYS -> pluralStringResource(R.plurals.streak_days, n, n)
    StreakUnit.WEEKS -> pluralStringResource(R.plurals.streak_weeks, n, n)
    StreakUnit.MONTHS -> pluralStringResource(R.plurals.streak_months, n, n)
}

internal fun stateLabel(s: DayState): Int = when (s) {
    DayState.DONE -> R.string.state_done
    DayState.SKIPPED -> R.string.state_skipped
    DayState.FAILED -> R.string.state_failed
}
