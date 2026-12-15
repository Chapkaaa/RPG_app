package app.liferpg.feature.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.tasks.Priority
import app.liferpg.core.data.tasks.TasksRepository
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LrSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class QuickAddViewModel @Inject constructor(private val tasks: TasksRepository, private val game: GameRepository) : ViewModel() {
    fun add(title: String, dueOffsetDays: Int?, priority: Priority, onDone: () -> Unit) = viewModelScope.launch {
        val today = game.hero.value?.today
        tasks.quickAdd(title, dueOffsetDays?.let { today?.plusDays(it.toLong()) }, priority)
        onDone()
    }
}

/** Quick-add from the Hub (spec §7): title, due today/tomorrow/none, priority. Lands in the Inbox. */
@Composable
fun QuickAddTaskSheet(onDismiss: () -> Unit, viewModel: QuickAddViewModel = hiltViewModel()) {
    var title by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf<Int?>(0) }
    var priority by rememberSaveable { mutableStateOf(Priority.NORMAL) }
    LrBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.quick_add_title)) {
        LrTextField(
            title, { title = it }, Modifier.fillMaxWidth(), label = stringResource(R.string.task_title), placeholder = stringResource(R.string.task_title_hint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (title.isNotBlank()) viewModel.add(title, due, priority, onDismiss) }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            LrFilterChip(stringResource(R.string.due_today), due == 0, { due = 0 })
            LrFilterChip(stringResource(R.string.due_tomorrow), due == 1, { due = 1 })
            LrFilterChip(stringResource(R.string.task_no_due), due == null, { due = null })
        }
        LrSegmentedControl(Priority.entries.map { it to stringResource(priorityName(it)) }, priority, { priority = it })
        LrPrimaryButton(stringResource(R.string.quick_add_save), { viewModel.add(title, due, priority, onDismiss) }, Modifier.fillMaxWidth(),
            icon = LrIcon.Plus, enabled = title.isNotBlank())
    }
}
