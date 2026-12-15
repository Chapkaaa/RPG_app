package app.liferpg.core.design.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import java.time.LocalDate
import java.time.ZoneOffset

/** M3 date picker themed through the colour scheme, chamfered container (HANDOFF §8.9). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LrDatePickerDialog(
    initial: LocalDate?,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    confirmText: String,
    dismissText: String,
) {
    val c = LifeRpgTheme.colors
    val state = rememberDatePickerState(initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        shape = LrShapes.sheet,
        colors = DatePickerDefaults.colors(containerColor = c.surface2),
        confirmButton = {
            LrTertiaryButton(confirmText, {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            })
        },
        dismissButton = { LrTertiaryButton(dismissText, onDismiss) },
    ) {
        DatePicker(state, colors = DatePickerDefaults.colors(containerColor = c.surface2, selectedDayContainerColor = c.primary, todayDateBorderColor = c.secondary))
    }
}

/** M3 time picker in a chamfered sheet-coloured dialog. Minutes after midnight in/out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LrTimePickerDialog(
    initialMinutes: Int?,
    title: String,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    confirmText: String,
    dismissText: String,
) {
    val c = LifeRpgTheme.colors
    val m = initialMinutes ?: (9 * 60)
    val state = rememberTimePickerState(initialHour = m / 60, initialMinute = m % 60, is24Hour = true)
    Dialog(onDismissRequest = onDismiss) {
        LrCard(shape = LrShapes.sheet) {
            Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s12), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = LifeRpgTheme.type.h2, color = c.text)
                TimePicker(state, colors = TimePickerDefaults.colors(clockDialColor = c.surface2, selectorColor = c.primary, timeSelectorSelectedContainerColor = c.surface3))
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrTertiaryButton(dismissText, onDismiss)
                    LrTertiaryButton(confirmText, { onPick(state.hour * 60 + state.minute); onDismiss() })
                }
            }
        }
    }
}

/** − value + stepper with a 48 dp target on each side. */
@Composable
fun LrStepper(
    value: Int,
    onChange: (Int) -> Unit,
    range: IntRange,
    label: String,
    decreaseDescription: String,
    increaseDescription: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Text(label, style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.text, modifier = Modifier.weight(1f))
        LrIconButton(LrIcon.Back, decreaseDescription, { onChange((value - 1).coerceIn(range)) }, enabled = value > range.first)
        Text(value.toString(), style = LifeRpgTheme.type.counter, color = LifeRpgTheme.colors.text, modifier = Modifier.padding(horizontal = 4.dp))
        LrIconButton(LrIcon.Plus, increaseDescription, { onChange((value + 1).coerceIn(range)) }, enabled = value < range.last)
    }
}
