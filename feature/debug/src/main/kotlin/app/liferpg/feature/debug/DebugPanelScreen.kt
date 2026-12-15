package app.liferpg.feature.debug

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
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.component.LrToggle
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.GameText
import app.liferpg.game.Difficulty
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat

/** Developer menu behind 7 taps on the version: Debug panel + Design gallery. */
@Composable
fun DevToolsScreen(onBack: () -> Unit, onOpenDebug: () -> Unit, onOpenGallery: () -> Unit) {
    LrScaffold(title = stringResource(R.string.dev_tools_title), onBack = onBack) { pad ->
        Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            LrListRow(stringResource(R.string.dev_debug_panel), subtitle = stringResource(R.string.dev_debug_panel_sub), leading = LrIcon.Settings, onClick = onOpenDebug)
            LrListRow(stringResource(R.string.dev_gallery), subtitle = stringResource(R.string.dev_gallery_sub), leading = LrIcon.Theme, onClick = onOpenGallery)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugPanelScreen(onBack: () -> Unit, viewModel: DebugViewModel = hiltViewModel()) {
    val hero by viewModel.hero.collectAsStateWithLifecycle()
    val p by viewModel.params.collectAsStateWithLifecycle()
    var confirmWipe by rememberSaveable { mutableStateOf(false) }
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type

    LrScaffold(title = stringResource(R.string.debug_title), onBack = onBack) { pad ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            hero?.let { h ->
                LrCardColumn(Modifier.fillMaxWidth()) {
                    LrSectionLabel(stringResource(R.string.debug_status))
                    val offsetH = viewModel.offsetMillis / 3_600_000
                    Text(
                        stringResource(
                            R.string.debug_status_line,
                            h.today.toString(), "${offsetH / 24}d ${offsetH % 24}h",
                            h.view.level, h.view.totalXp.toInt(), h.view.hp, h.view.credits.toInt(), h.view.restTokens,
                            stringResource(GameText.mood(h.view.mood)),
                            h.view.buffs.joinToString { it.buff.name }.ifEmpty { "—" },
                            h.ledgerSize.toInt(), h.state.lastRolloverDay ?: "—",
                        ),
                        style = t.counterTiny, color = c.text,
                    )
                    Text(
                        stringResource(
                            R.string.debug_neon_line,
                            h.state.legend?.origin?.name ?: "—", h.state.staticCharge,
                            h.state.comeback?.let { "${it.trigger} → ${it.expiresAfterDay}" } ?: "—",
                            h.state.critsToday,
                        ),
                        style = t.counterTiny, color = c.text,
                    )
                }
            }
            p.lastAction?.let { LrToast(stringResource(R.string.debug_done, it), LrToastKind.Success) }

            Section(stringResource(R.string.debug_params)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    Stat.entries.forEach { s -> LrFilterChip(stringResource(GameText.statShort(s)), p.stat == s, { viewModel.setStat(s) }) }
                }
                LrSegmentedControl(Difficulty.entries.map { it to it.name.take(4) }, p.difficulty, viewModel::setDifficulty)
                Stepper(stringResource(R.string.debug_streak, p.streak), { viewModel.streak(-1) }, { viewModel.streak(1) }, { viewModel.streak(10) })
                Stepper(stringResource(R.string.debug_clean_days, p.cleanDays), { viewModel.cleanDays(-1) }, { viewModel.cleanDays(1) }, { viewModel.cleanDays(10) })
            }
            Section(stringResource(R.string.debug_modules)) {
                Buttons(
                    "Sample habits" to viewModel::sampleHabits, "Complete today's habits" to viewModel::completeAllHabits,
                    "Nested task demo" to viewModel::sampleTasks,
                    "Finance demo" to viewModel::sampleFinance, "Jump to next month" to viewModel::nextMonth,
                    "+2 000 XP" to { viewModel.grant(2_000, 0) }, "+5 000 CR" to { viewModel.grant(0, 5_000) },
                )
            }
            Section(stringResource(R.string.debug_habits)) {
                Buttons(
                    "Habit done" to viewModel::habitCompleted, "Habit missed" to viewModel::habitMissed,
                    "I messed up" to viewModel::habitFailed, "Skip (rest)" to viewModel::habitSkipped,
                    "Clean day" to viewModel::cleanDay,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrDangerButton("Relapse minor", { viewModel.relapse(RelapseSeverity.MINOR) })
                    LrDangerButton("Relapse major", { viewModel.relapse(RelapseSeverity.MAJOR) })
                }
            }
            Section(stringResource(R.string.debug_tasks)) {
                Buttons(
                    "Task" to { viewModel.task() }, "Overdue task" to { viewModel.task(overdue = true) },
                    "Parent +20 %" to { viewModel.task(parent = true) }, "Subtask" to viewModel::subtask,
                )
            }
            Section(stringResource(R.string.debug_notes_money)) {
                Buttons(
                    "New note" to viewModel::noteCreated, "Daily note 120 w" to { viewModel.dailyNote(120) },
                    "Daily note 20 w" to { viewModel.dailyNote(20) }, "Transaction" to viewModel::transaction,
                    "Budget kept" to viewModel::budgetKept, "Savings goal" to viewModel::savingsGoal,
                )
            }
            Section(stringResource(R.string.debug_economy)) {
                Buttons(
                    "Achievement +50 XP +100 CR" to viewModel::achievement, "Buy item 150 CR" to viewModel::buyItem,
                    "Vacation next 7 d" to viewModel::vacationWeek, "Rest token → last miss" to viewModel::restTokenOnLastMiss,
                    "Neon: test character" to viewModel::testLegend,
                )
            }
            Section(stringResource(R.string.debug_time)) {
                Text(stringResource(R.string.debug_time_hint), style = t.bodySmall, color = c.textMuted)
                ToggleRow(stringResource(R.string.debug_all_done), p.allHabitsDone, viewModel::setAllDone)
                ToggleRow(stringResource(R.string.debug_auto_miss), p.autoMiss, viewModel::setAutoMiss)
                Buttons(
                    "+1 day" to { viewModel.fastForward(1) }, "+7 days" to { viewModel.fastForward(7) },
                    "+30 days" to { viewModel.fastForward(30) }, "Reset offset" to viewModel::resetOffset,
                )
            }
            Section(stringResource(R.string.debug_avatar_lab)) { AvatarLab() }
            Section(stringResource(R.string.debug_danger)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrSecondaryButton("Rebuild from ledger", { viewModel.rebuild() })
                    LrDangerButton("Wipe hero", { confirmWipe = true }, icon = LrIcon.Close)
                }
            }
        }
    }
    if (confirmWipe) {
        LrDialog(
            title = stringResource(R.string.debug_wipe_title),
            body = stringResource(R.string.debug_wipe_body),
            confirmText = "Wipe", onConfirm = { confirmWipe = false; viewModel.wipe() },
            dismissText = "Cancel", onDismiss = { confirmWipe = false },
            destructive = true, icon = LrIcon.Close,
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    LrCardColumn(Modifier.fillMaxWidth()) {
        LrSectionLabel(title)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(vararg actions: Pair<String, () -> Unit>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        actions.forEach { (label, onClick) -> LrSecondaryButton(label, onClick) }
    }
}

@Composable
private fun Stepper(label: String, minus: () -> Unit, plus: () -> Unit, plusTen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        LrIconButton(LrIcon.Back, stringResource(R.string.debug_minus), minus)
        Text(label, style = LifeRpgTheme.type.counterTiny, color = LifeRpgTheme.colors.text, modifier = Modifier.weight(1f))
        LrIconButton(LrIcon.Plus, stringResource(R.string.debug_plus), plus)
        LrSecondaryButton("+10", plusTen)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.text, modifier = Modifier.weight(1f))
        LrToggle(checked, onChange, label)
    }
}
