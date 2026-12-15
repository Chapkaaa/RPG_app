package app.liferpg.feature.tasks

import androidx.compose.ui.focus.focusRequester
import app.liferpg.core.design.component.rememberAutoFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.tasks.Priority
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrCheckbox
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDatePickerDialog
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTagSelector
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrTimePickerDialog
import app.liferpg.core.design.component.TagUi
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import app.liferpg.feature.hero.StatPicker
import app.liferpg.core.design.R as DR

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditScreen(onDone: () -> Unit, onOpenTask: (TaskEditRoute) -> Unit, viewModel: TaskEditViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var subTitle by rememberSaveable { mutableStateOf("") }
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    LrScaffold(
        title = stringResource(if (ui?.isNew != false) R.string.task_new else R.string.task_edit),
        onBack = onDone,
    ) { pad ->
        val u = ui ?: return@LrScaffold
        val task = u.task
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            u.parent?.let { p -> Text(stringResource(R.string.task_subtask_of, p.title), style = t.bodySmall, color = c.textMuted) }
            LrTextField(task.title, { v -> viewModel.edit { it.copy(title = v) } }, label = stringResource(R.string.task_title),
                placeholder = stringResource(R.string.task_title_hint), error = if (u.titleError) stringResource(R.string.task_title_error) else null,
                fieldModifier = Modifier.focusRequester(rememberAutoFocus(u.isNew)))
            LrTextField(task.description, { v -> viewModel.edit { it.copy(description = v) } }, label = stringResource(R.string.task_notes), singleLine = false)

            Section(stringResource(R.string.task_due)) {
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                    LrSecondaryButton(
                        task.dueDay?.let { d -> today?.let { dueText(d, null, it) } ?: d.toString() } ?: stringResource(R.string.task_no_due),
                        { pickDate = true }, icon = LrIcon.Calendar,
                    )
                    if (task.dueDay != null) {
                        LrSecondaryButton(task.dueMinutes?.let { "%02d:%02d".format(it / 60, it % 60) } ?: stringResource(R.string.task_add_time), { pickTime = true }, icon = LrIcon.Clock)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    today?.let { d ->
                        LrFilterChip(stringResource(R.string.due_today), task.dueDay == d, { viewModel.edit { it.copy(dueDay = d) } })
                        LrFilterChip(stringResource(R.string.due_tomorrow), task.dueDay == d.plusDays(1), { viewModel.edit { it.copy(dueDay = d.plusDays(1)) } })
                    }
                    if (task.dueDay != null) LrFilterChip(stringResource(R.string.task_clear_due), false, { viewModel.edit { it.copy(dueDay = null, dueMinutes = null) } })
                    if (task.dueMinutes != null) LrFilterChip(stringResource(R.string.task_clear_time), false, { viewModel.edit { it.copy(dueMinutes = null) } })
                }
                Text(stringResource(R.string.task_late_hint), style = t.bodySmall, color = c.textMuted)
            }
            Section(stringResource(R.string.task_priority)) {
                LrSegmentedControl(Priority.entries.map { it to stringResource(priorityName(it)) }, task.priority, { p -> viewModel.edit { it.copy(priority = p) } })
                Text(stringResource(R.string.task_priority_hint), style = t.bodySmall, color = c.textMuted)
            }
            Section(stringResource(R.string.task_stats)) {
                StatPicker(task.allStats, { l -> viewModel.edit { it.copy(stat = l.first(), stats = l) } })
            }
            Section(stringResource(R.string.task_list)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    lists.forEach { l -> LrFilterChip(listName(l), task.listId == l.id, { viewModel.edit { it.copy(listId = l.id) } }, dotColor = c.named(l.color)) }
                }
            }
            Section(stringResource(DR.string.tags_title)) {
                LrTagSelector(
                    tags.map { TagUi(it.id, it.name, it.color) }, task.tagIds.toSet(), viewModel::toggleTag, viewModel::createTag,
                    newTagLabel = stringResource(DR.string.tags_new), tagNameLabel = stringResource(DR.string.tags_name),
                    addLabel = stringResource(DR.string.tags_add), describeColor = { colorKeyName(it) },
                )
            }
            Section(stringResource(R.string.task_subtasks)) {
                if (u.children.isEmpty()) Text(stringResource(R.string.task_subtasks_hint), style = t.bodySmall, color = c.textMuted)
                u.children.forEach { child ->
                    LrListRow(
                        child.title,
                        subtitle = child.dueDay?.let { d -> today?.let { dueText(d, child.dueMinutes, it) } },
                        onClick = { viewModel.saveThen { onOpenTask(TaskEditRoute(id = child.id)) } },
                        trailing = { LrCheckbox(child.done, { viewModel.setChildDone(child.id, it) }, stringResource(R.string.task_complete, child.title)) },
                    )
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrTextField(
                        subTitle, { subTitle = it }, Modifier.weight(1f), label = stringResource(R.string.task_add_subtask),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { viewModel.addSubtask(subTitle); subTitle = "" }),
                    )
                    LrIconButton(LrIcon.Plus, stringResource(R.string.task_add_subtask), { viewModel.addSubtask(subTitle); subTitle = "" }, enabled = subTitle.isNotBlank())
                }
                if (u.children.isNotEmpty()) Text(stringResource(R.string.task_parent_bonus_hint), style = t.bodySmall, color = c.textMuted)
            }
            LrPrimaryButton(stringResource(DR.string.common_save), { viewModel.save(onDone) }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
            if (!u.isNew) {
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrSecondaryButton(stringResource(if (task.done) R.string.task_reopen else R.string.task_mark_done), { viewModel.setDone(!task.done) },
                        icon = if (task.done) LrIcon.Undo else LrIcon.Check)
                    LrDangerButton(stringResource(R.string.task_delete), { confirmDelete = true }, icon = LrIcon.Delete)
                }
            }
            if (task.done) Text(stringResource(R.string.task_done_word), style = t.body, color = c.success, textDecoration = TextDecoration.None)
        }
        if (pickDate) LrDatePickerDialog(task.dueDay ?: today, { d -> viewModel.edit { it.copy(dueDay = d) } }, { pickDate = false },
            stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
        if (pickTime) LrTimePickerDialog(task.dueMinutes, stringResource(R.string.task_due), { m -> viewModel.edit { it.copy(dueMinutes = m) } }, { pickTime = false },
            stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
    }
    if (confirmDelete) {
        LrDialog(
            title = stringResource(R.string.task_delete_title), body = stringResource(R.string.task_delete_body),
            confirmText = stringResource(R.string.task_delete), onConfirm = { confirmDelete = false; viewModel.delete(onDone) },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { confirmDelete = false }, destructive = true, icon = LrIcon.Delete,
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
