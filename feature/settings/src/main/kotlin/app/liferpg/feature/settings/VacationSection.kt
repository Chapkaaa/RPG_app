package app.liferpg.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.design.component.LrDatePickerDialog
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import java.time.LocalDate
import app.liferpg.core.design.R as DR

/** Vacation mode (spec §4.3): pause all penalties and decay between two dates. */
@Composable
internal fun VacationSection(vm: SettingsViewModel) {
    val (today, ranges) = vm.vacations.collectAsStateWithLifecycle().value
    var from by rememberSaveable { mutableStateOf<String?>(null) }
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Text(stringResource(R.string.settings_vacation_hint), style = t.bodySmall, color = c.textMuted)
        val upcoming = ranges.filter { today == null || it.to >= today.toString() }
        upcoming.forEach { r ->
            val active = today != null && r.contains(today.toString())
            LrListRow(
                "${r.from} – ${r.to}",
                subtitle = stringResource(if (active) R.string.settings_vacation_active else R.string.settings_vacation_planned),
                leading = LrIcon.HSun,
                trailing = { LrIconButton(LrIcon.Close, stringResource(R.string.settings_vacation_cancel, r.from, r.to), { vm.cancelVacation(r) }) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            LrSecondaryButton(from ?: stringResource(R.string.settings_vacation_from), { picking = "from" }, icon = LrIcon.Calendar)
            LrSecondaryButton(to ?: stringResource(R.string.settings_vacation_to), { picking = "to" }, icon = LrIcon.Calendar)
        }
        LrSecondaryButton(stringResource(R.string.settings_vacation_schedule), {
            val f = from; val tt = to
            if (f != null && tt != null) { vm.scheduleVacation(LocalDate.parse(f), LocalDate.parse(tt)); from = null; to = null }
        }, enabled = from != null && to != null, icon = LrIcon.Check)
    }
    picking?.let { which ->
        LrDatePickerDialog(
            initial = (if (which == "from") from else to)?.let(LocalDate::parse) ?: today,
            onPick = { d -> if (which == "from") from = d.toString() else to = d.toString() },
            onDismiss = { picking = null },
            confirmText = stringResource(DR.string.common_ok), dismissText = stringResource(DR.string.common_cancel),
        )
    }
}
