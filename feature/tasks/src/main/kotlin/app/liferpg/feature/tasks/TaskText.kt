package app.liferpg.feature.tasks

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import app.liferpg.core.data.tasks.Priority
import app.liferpg.core.data.tasks.TaskList
import app.liferpg.core.data.tasks.TaskSort
import app.liferpg.core.data.tasks.TaskView
import app.liferpg.core.data.tasks.TasksRepositoryImpl
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun priorityName(p: Priority): Int = when (p) {
    Priority.LOW -> R.string.priority_low
    Priority.NORMAL -> R.string.priority_normal
    Priority.HIGH -> R.string.priority_high
    Priority.URGENT -> R.string.priority_urgent
}

internal fun viewName(v: TaskView): Int = when (v) {
    TaskView.TODAY -> R.string.view_today
    TaskView.UPCOMING -> R.string.view_upcoming
    TaskView.ALL -> R.string.view_all
    TaskView.DONE -> R.string.view_done
}

internal fun sortName(s: TaskSort): Int = when (s) {
    TaskSort.DUE -> R.string.sort_due
    TaskSort.PRIORITY -> R.string.sort_priority
    TaskSort.CREATED -> R.string.sort_created
    TaskSort.TITLE -> R.string.sort_title
}

/** The Inbox is stored with an English name; show it localised. */
@Composable
internal fun listName(l: TaskList): String = if (l.id == TasksRepositoryImpl.INBOX_ID) stringResource(R.string.list_inbox) else l.name

/** "Today", "Tomorrow", "Yesterday" or a short localised date (+ time). */
@Composable
internal fun dueText(due: LocalDate, minutes: Int?, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val day = when (due) {
        today -> stringResource(R.string.due_today)
        today.plusDays(1) -> stringResource(R.string.due_tomorrow)
        today.minusDays(1) -> stringResource(R.string.due_yesterday)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(due)
    }
    return if (minutes == null) day else "$day %02d:%02d".format(minutes / 60, minutes % 60)
}
