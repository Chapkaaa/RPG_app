package app.liferpg.feature.habits

import app.liferpg.core.design.R as DR

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.QuitMode
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDatePickerDialog
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrTimePickerDialog
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.game.RelapseSeverity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "I slipped" (spec §6 + HANDOFF §8.10): time (default now, or a custom date + time such as
 * "yesterday evening"), severity, optional trigger note, a plain sentence of what resets and what
 * is kept, then Confirm (Danger) with one heavy haptic and no animation.
 */
@Composable
internal fun SlipSheet(habit: Habit, now: Long, zone: ZoneId, onDismiss: () -> Unit, onConfirm: (Long, RelapseSeverity, String?) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val haptic = LocalHapticFeedback.current
    val nowLocal = Instant.ofEpochMilli(now).atZone(zone)
    var custom by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf(nowLocal.toLocalDate().toString()) }
    var minutes by rememberSaveable { mutableIntStateOf(nowLocal.hour * 60 + nowLocal.minute) }
    var severity by rememberSaveable { mutableStateOf(habit.severity) }
    var note by rememberSaveable { mutableStateOf("") }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val at = if (!custom) now else LocalDate.parse(date).atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli().coerceAtMost(now)

    LrBottomSheet(onDismiss = onDismiss, title = stringResource(if (habit.quitMode == QuitMode.REDUCE) R.string.quit_log_use else R.string.slip_title)) {
        LrSegmentedControl(listOf(false to stringResource(R.string.slip_now), true to stringResource(R.string.slip_other_time)), custom, { custom = it })
        if (custom) {
            Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                LrSecondaryButton(date, { pickDate = true }, icon = LrIcon.Calendar)
                LrSecondaryButton("%02d:%02d".format(minutes / 60, minutes % 60), { pickTime = true }, icon = LrIcon.Clock)
            }
        }
        LrSegmentedControl(
            listOf(RelapseSeverity.MINOR to stringResource(R.string.severity_minor), RelapseSeverity.MAJOR to stringResource(R.string.severity_major)),
            severity, { severity = it },
        )
        LrTextField(note, { note = it }, label = stringResource(R.string.slip_note), placeholder = stringResource(R.string.slip_note_hint), singleLine = false)
        Text(
            stringResource(if (habit.quitMode == QuitMode.REDUCE) R.string.slip_explain_reduce else R.string.slip_explain),
            style = t.body, color = c.textMuted,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            LrSecondaryButton(stringResource(DR.string.common_cancel), onDismiss)
            LrDangerButton(stringResource(R.string.slip_confirm), {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress) // one heavy, non-celebratory haptic
                onConfirm(at, severity, note)
            }, icon = LrIcon.Fail)
        }
    }
    if (pickDate) LrDatePickerDialog(LocalDate.parse(date), { date = minOf(it, nowLocal.toLocalDate()).toString() }, { pickDate = false },
        stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
    if (pickTime) LrTimePickerDialog(minutes, stringResource(R.string.slip_time), { minutes = it }, { pickTime = false },
        stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
}
