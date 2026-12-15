package app.liferpg.feature.habits

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.liferpg.core.data.habits.Cell
import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.ScheduleType
import app.liferpg.core.design.component.ElapsedParts
import app.liferpg.core.design.component.ElapsedUnits
import app.liferpg.core.design.component.HeatState
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.format.TextStyle

/** A clock that ticks every [periodMs] (aligned), only while the screen is visible. */
@Composable
fun rememberNow(now: () -> Long, periodMs: Long = 60_000): State<Long> {
    val state = remember { mutableLongStateOf(now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, periodMs) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                state.longValue = now()
                delay(periodMs - state.longValue % periodMs + 5)
            }
        }
    }
    return state
}

@Composable
fun elapsedUnits() = ElapsedUnits(
    stringResource(R.string.unit_d), stringResource(R.string.unit_h), stringResource(R.string.unit_min), stringResource(R.string.unit_s),
)

/** "3 d 04 h" for list rows. */
@Composable
fun compactElapsed(millis: Long): String {
    val p = ElapsedParts.of(millis)
    return stringResource(R.string.elapsed_compact, p.days.toInt(), p.hours.toInt(), p.minutes.toInt())
}

@Composable
fun scheduleText(h: Habit): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (h.schedule) {
        ScheduleType.DAILY -> stringResource(R.string.schedule_daily)
        ScheduleType.WEEKDAYS -> DayOfWeek.entries.filter { it in h.weekdays }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
        ScheduleType.PER_WEEK -> pluralStringResource(R.plurals.schedule_per_week, h.target, h.target)
        ScheduleType.PER_MONTH -> pluralStringResource(R.plurals.schedule_per_month, h.target, h.target)
        ScheduleType.OPTIONAL -> stringResource(R.string.schedule_optional)
    }
}

fun Cell.toHeat(): HeatState = when (this) {
    Cell.DONE -> HeatState.DONE
    Cell.SKIPPED -> HeatState.SKIPPED
    Cell.FAILED -> HeatState.FAILED
    Cell.MISSED -> HeatState.MISSED
    Cell.OPEN -> HeatState.OPEN
    Cell.OFF -> HeatState.OFF
}

/** "Done 4, rest 1, missed 2 of the last 7 days" for the strip/heatmap content description. */
@Composable
fun heatSummary(cells: List<Cell>): String = stringResource(
    R.string.heat_a11y, cells.count { it == Cell.DONE }, cells.count { it == Cell.SKIPPED },
    cells.count { it == Cell.MISSED || it == Cell.FAILED }, cells.size,
)
