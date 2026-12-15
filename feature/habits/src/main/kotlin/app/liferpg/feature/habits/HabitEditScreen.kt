package app.liferpg.feature.habits

import androidx.compose.ui.focus.focusRequester
import app.liferpg.core.design.component.rememberAutoFocus
import app.liferpg.core.design.R as DR

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.QuitMode
import app.liferpg.core.data.habits.ScheduleType
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrColorPicker
import app.liferpg.core.design.component.LrDatePickerDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconPicker
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrStepper
import app.liferpg.core.design.component.LrTagSelector
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrTimePickerDialog
import app.liferpg.core.design.component.LrToggle
import app.liferpg.core.design.component.TagUi
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import app.liferpg.feature.hero.DifficultyPicker
import app.liferpg.feature.hero.StatPicker
import app.liferpg.game.RelapseSeverity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitEditScreen(onDone: () -> Unit, viewModel: HabitEditViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var pickReminder by rememberSaveable { mutableStateOf(false) }
    var pickStartDate by rememberSaveable { mutableStateOf(false) }
    var pickStartTime by rememberSaveable { mutableStateOf(false) }
    val f = form
    val title = when {
        f == null -> ""
        !f.isNew -> stringResource(R.string.habit_edit)
        f.habit.kind == HabitKind.NEGATIVE -> stringResource(R.string.habit_new_quit)
        else -> stringResource(R.string.habit_new_positive)
    }
    LrScaffold(title = title, onBack = onDone) { pad ->
        val fm = form ?: return@LrScaffold
        val h = fm.habit
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            LrTextField(h.name, { v -> viewModel.edit { it.copy(name = v) } }, label = stringResource(R.string.habit_name),
                placeholder = stringResource(if (h.kind == HabitKind.NEGATIVE) R.string.habit_name_hint_quit else R.string.habit_name_hint),
                error = if (fm.nameError) stringResource(R.string.habit_name_error) else null, fieldModifier = Modifier.focusRequester(rememberAutoFocus(fm.isNew)))
            LrTextField(h.description, { v -> viewModel.edit { it.copy(description = v) } }, label = stringResource(R.string.habit_description), singleLine = false)

            Section(stringResource(R.string.habit_look)) {
                LrIconPicker(LrIcon.HabitChoices, LrIcon.byKey(h.icon), { icon -> viewModel.edit { it.copy(icon = icon.key) } }, c.named(h.color),
                    describe = { stringResource(R.string.habit_icon_option, it.key) })
                LrColorPicker(h.color, { k -> viewModel.edit { it.copy(color = k) } }, describe = { colorName(it) })
            }
            Section(stringResource(R.string.habit_stat_difficulty)) {
                StatPicker(h.allStats, { l -> viewModel.edit { it.copy(stat = l.first(), stats = l) } })
                DifficultyPicker(h.difficulty, { d -> viewModel.edit { it.copy(difficulty = d) } })
            }
            Section(stringResource(DR.string.tags_title)) {
                LrTagSelector(
                    tags.map { TagUi(it.id, it.name, it.color) }, h.tagIds.toSet(), viewModel::toggleTag, viewModel::createTag,
                    newTagLabel = stringResource(DR.string.tags_new), tagNameLabel = stringResource(DR.string.tags_name), addLabel = stringResource(DR.string.tags_add),
                    describeColor = { colorName(it) },
                )
            }
            if (h.kind == HabitKind.POSITIVE) {
                Section(stringResource(R.string.habit_schedule)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        ScheduleType.entries.forEach { s -> LrFilterChip(stringResource(scheduleName(s)), h.schedule == s, { viewModel.edit { it.copy(schedule = s) } }) }
                    }
                    when (h.schedule) {
                        ScheduleType.WEEKDAYS -> {
                            val locale = LocalConfiguration.current.locales[0]
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                                DayOfWeek.entries.forEach { d ->
                                    LrFilterChip(d.getDisplayName(TextStyle.SHORT, locale), d in h.weekdays, { on ->
                                        viewModel.edit { it.copy(weekdays = if (on) it.weekdays + d else (it.weekdays - d).ifEmpty { it.weekdays }) }
                                    })
                                }
                            }
                        }
                        ScheduleType.PER_WEEK -> LrStepper(h.target.coerceIn(1, 7), { n -> viewModel.edit { it.copy(target = n) } }, 1..7,
                            stringResource(R.string.habit_times_per_week), stringResource(DR.string.common_less), stringResource(DR.string.common_more))
                        ScheduleType.PER_MONTH -> LrStepper(h.target.coerceIn(1, 31), { n -> viewModel.edit { it.copy(target = n) } }, 1..31,
                            stringResource(R.string.habit_times_per_month), stringResource(DR.string.common_less), stringResource(DR.string.common_more))
                        else -> Unit
                    }
                    if (h.schedule != ScheduleType.OPTIONAL) {
                        ToggleLine(stringResource(R.string.habit_strict), stringResource(if (h.isFlexible) R.string.habit_strict_hint_flexible else R.string.habit_strict_hint), h.strict) { v -> viewModel.edit { it.copy(strict = v) } }
                    } else {
                        Text(stringResource(R.string.habit_optional_hint), style = t.bodySmall, color = c.textMuted)
                    }
                }
                Section(stringResource(R.string.habit_reminder)) {
                    ToggleLine(stringResource(R.string.habit_reminder_on), null, h.reminderMinutes != null) { on ->
                        viewModel.edit { it.copy(reminderMinutes = if (on) (it.reminderMinutes ?: (20 * 60)) else null) }
                    }
                    h.reminderMinutes?.let { m -> LrSecondaryButton("%02d:%02d".format(m / 60, m % 60), { pickReminder = true }, icon = LrIcon.Clock) }
                    if (h.reminderMinutes != null) {
                        ToggleLine(stringResource(R.string.habit_reminder_quiet), stringResource(R.string.habit_reminder_quiet_hint), h.reminderIgnoresQuiet) { on ->
                            viewModel.edit { it.copy(reminderIgnoresQuiet = on) }
                        }
                    }
                }
            } else {
                Section(stringResource(R.string.quit_mode)) {
                    LrSegmentedControl(
                        listOf(QuitMode.QUIT to stringResource(R.string.quit_mode_quit), QuitMode.REDUCE to stringResource(R.string.quit_mode_reduce)),
                        h.quitMode, { m -> viewModel.edit { it.copy(quitMode = m, allowedPerWeek = if (m == QuitMode.REDUCE) it.allowedPerWeek.coerceAtLeast(1) else 0) } },
                    )
                    Text(stringResource(if (h.quitMode == QuitMode.QUIT) R.string.quit_mode_quit_hint else R.string.quit_mode_reduce_hint), style = t.bodySmall, color = c.textMuted)
                    if (h.quitMode == QuitMode.REDUCE) {
                        LrStepper(h.allowedPerWeek.coerceIn(1, 50), { n -> viewModel.edit { it.copy(allowedPerWeek = n) } }, 1..50,
                            stringResource(R.string.quit_allowed_per_week), stringResource(DR.string.common_less), stringResource(DR.string.common_more))
                    }
                    Text(stringResource(R.string.quit_severity), style = t.body, color = c.text)
                    LrSegmentedControl(
                        listOf(RelapseSeverity.MINOR to stringResource(R.string.severity_minor), RelapseSeverity.MAJOR to stringResource(R.string.severity_major)),
                        h.severity, { s -> viewModel.edit { it.copy(severity = s) } },
                    )
                    Text(stringResource(R.string.quit_severity_hint), style = t.bodySmall, color = c.textMuted)
                }
                Section(stringResource(R.string.quit_money)) {
                    LrTextField(fm.costText, viewModel::setCost, label = stringResource(R.string.quit_cost_per_day, MoneyFormat.symbol(h.currency).trim()),
                        placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        error = if (fm.costError) stringResource(R.string.quit_cost_error) else null, helper = stringResource(R.string.quit_cost_hint))
                }
                if (fm.isNew) {
                    Section(stringResource(R.string.quit_start)) {
                        val start = Instant.ofEpochMilli(h.startedAt).atZone(viewModel.zone())
                        Text(stringResource(R.string.quit_start_hint), style = t.bodySmall, color = c.textMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                            LrSecondaryButton(start.toLocalDate().toString(), { pickStartDate = true }, icon = LrIcon.Calendar)
                            LrSecondaryButton("%02d:%02d".format(start.hour, start.minute), { pickStartTime = true }, icon = LrIcon.Clock)
                        }
                    }
                }
            }
            LrPrimaryButton(stringResource(DR.string.common_save), { viewModel.save { onDone() } }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
        }
        if (pickReminder) LrTimePickerDialog(h.reminderMinutes, stringResource(R.string.habit_reminder), { m -> viewModel.edit { it.copy(reminderMinutes = m) } },
            { pickReminder = false }, stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
        val start = Instant.ofEpochMilli(h.startedAt).atZone(viewModel.zone())
        fun setStart(date: LocalDate, minutes: Int) {
            val ms = date.atTime(minutes / 60, minutes % 60).atZone(viewModel.zone()).toInstant().toEpochMilli().coerceAtMost(viewModel.now())
            viewModel.edit { it.copy(startedAt = ms, startDay = it.startDay) }
        }
        if (pickStartDate) LrDatePickerDialog(start.toLocalDate(), { d -> setStart(d, start.hour * 60 + start.minute) }, { pickStartDate = false },
            stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
        if (pickStartTime) LrTimePickerDialog(start.hour * 60 + start.minute, stringResource(R.string.quit_start), { m -> setStart(start.toLocalDate(), m) },
            { pickStartTime = false }, stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    LrCardColumn(Modifier.fillMaxWidth()) {
        LrSectionLabel(title)
        content()
    }
}

@Composable
private fun ToggleLine(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.text)
            if (hint != null) Text(hint, style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
        }
        LrToggle(checked, onChange, title)
    }
}

internal fun scheduleName(s: ScheduleType): Int = when (s) {
    ScheduleType.DAILY -> R.string.schedule_daily
    ScheduleType.WEEKDAYS -> R.string.schedule_weekdays
    ScheduleType.PER_WEEK -> R.string.schedule_weekly
    ScheduleType.PER_MONTH -> R.string.schedule_monthly
    ScheduleType.OPTIONAL -> R.string.schedule_optional
}

@Composable
internal fun colorName(key: String): String = stringResource(
    when (key) {
        "primary" -> DR.string.color_primary
        "secondary" -> DR.string.color_secondary
        "accent" -> DR.string.color_accent
        "gold" -> DR.string.color_gold
        "success" -> DR.string.color_success
        "violet" -> DR.string.color_violet
        "warning" -> DR.string.color_warning
        else -> DR.string.color_danger
    },
)
