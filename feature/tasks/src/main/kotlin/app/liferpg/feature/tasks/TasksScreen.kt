package app.liferpg.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.tasks.Priority
import app.liferpg.core.data.tasks.TaskList
import app.liferpg.core.data.tasks.TaskNode
import app.liferpg.core.data.tasks.TaskView
import app.liferpg.core.data.tasks.TasksRepositoryImpl
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrCheckbox
import app.liferpg.core.design.component.LrColorPicker
import app.liferpg.core.design.component.LrFab
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSearchField
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTextField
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
import java.time.LocalDate
import app.liferpg.core.design.R as DR

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(onBack: () -> Unit, onOpenTask: (TaskEditRoute) -> Unit, viewModel: TasksViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var manageLists by rememberSaveable { mutableStateOf(false) }
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    LrScaffold(
        title = stringResource(R.string.tasks_title),
        onBack = onBack,
        actions = { LrIconButton(LrIcon.ListIcon, stringResource(R.string.lists_manage), { manageLists = true }) },
    ) { _ ->
        val u = ui ?: return@LrScaffold
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = LrSpacing.screen, end = LrSpacing.screen, top = LrSpacing.s8, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
            ) {
                item { LrSegmentedControl(TaskView.entries.map { it to stringResource(viewName(it)) }, u.filter.view, viewModel::setView) }
                item { LrSearchField(u.filter.query, viewModel::setQuery, stringResource(R.string.tasks_search)) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        LrFilterChip(stringResource(R.string.sort_label, stringResource(sortName(u.filter.sort))), false, { viewModel.cycleSort() })
                        u.lists.forEach { l -> LrFilterChip(listName(l), u.filter.listId == l.id, { viewModel.setList(l.id) }, dotColor = c.named(l.color)) }
                        Stat.entries.forEach { s -> LrFilterChip(stringResource(GameText.statShort(s)), u.filter.stat == s, { viewModel.setStat(s) }, dotColor = c.stat(s.toLr())) }
                        u.tags.forEach { tag -> LrFilterChip(tag.name, u.filter.tagId == tag.id, { viewModel.setTag(tag.id) }, dotColor = c.named(tag.color)) }
                    }
                }
                if (u.nodes.isEmpty()) {
                    item {
                        Text(stringResource(if (u.filter.view == TaskView.DONE) R.string.tasks_empty_done else R.string.tasks_empty), style = t.body, color = c.textMuted,
                            modifier = Modifier.padding(vertical = LrSpacing.s24))
                    }
                }
                nodes(u.nodes, u, onOpen = { onOpenTask(TaskEditRoute(id = it)) }, onDone = viewModel::setDone, onToggle = viewModel::toggleCollapsed)
            }
            LrFab(LrIcon.Plus, stringResource(R.string.task_new), { onOpenTask(TaskEditRoute(listId = u.filter.listId)) },
                Modifier.align(Alignment.BottomEnd).padding(LrSpacing.s16))
        }
    }
    if (manageLists) ui?.let { u -> ListsSheet(u.lists, viewModel, onDismiss = { manageLists = false }) }
}

private fun LazyListScope.nodes(
    nodes: List<TaskNode>, u: TasksUi, onOpen: (String) -> Unit, onDone: (String, Boolean) -> Unit, onToggle: (String) -> Unit,
) {
    nodes.forEach { n ->
        item(key = n.task.id) { TaskRow(n, u.today, collapsed = n.task.id in u.collapsed, onOpen, onDone, onToggle, u) }
        if (n.task.id !in u.collapsed && n.children.isNotEmpty()) nodes(n.children, u, onOpen, onDone, onToggle)
    }
}

/**
 * Task row (HANDOFF §8.7): check, title, tag chips, due badge ("Due today" in warning, overdue in
 * danger + word, "Done" for completed), nested rows indented 24 dp with a 1.5 dp outline connector.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRow(n: TaskNode, today: LocalDate, collapsed: Boolean, onOpen: (String) -> Unit, onDone: (String, Boolean) -> Unit, onToggle: (String) -> Unit, u: TasksUi) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val task = n.task
    val shape = LrShapes.listRow
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        repeat(n.depth.coerceAtMost(6)) {
            Box(Modifier.width(24.dp).fillMaxHeight().padding(start = 11.dp)) { Box(Modifier.width(1.5.dp).fillMaxHeight().background(c.outline)) }
        }
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(c.surface)
                .then(if (n.overdue) Modifier.neonBorder(shape, 1.5.dp, c.danger.copy(alpha = 0.7f)) else Modifier)
                .clickable(role = Role.Button) { onOpen(task.id) }
                .padding(end = LrSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LrCheckbox(task.done, { onDone(task.id, it) }, stringResource(R.string.task_complete, task.title))
            Column(Modifier.weight(1f).padding(vertical = LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    task.title, style = if (n.depth == 0) t.h3 else t.body,
                    color = if (task.done) c.textMuted else c.text,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                )
                val meta = buildList {
                    when {
                        task.done -> add(stringResource(R.string.task_done_word) to c.success)
                        n.overdue -> add(stringResource(R.string.task_overdue, dueText(task.dueDay!!, task.dueMinutes, today)) to c.danger)
                        task.dueDay == today -> add(stringResource(R.string.task_due_today) to c.warning)
                        task.dueDay != null -> add(dueText(task.dueDay!!, task.dueMinutes, today) to c.textMuted)
                    }
                    if (task.priority >= Priority.HIGH) add(stringResource(priorityName(task.priority)) to if (task.priority == Priority.URGENT) c.accent else c.textMuted)
                    task.allStats.forEach { st -> add(stringResource(GameText.statShort(st)) to c.textMuted) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    meta.forEach { (text, color) -> Text(text, style = t.bodySmall, color = color) }
                    task.tagIds.mapNotNull { id -> u.tags.firstOrNull { it.id == id } }.forEach { tag ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.width(8.dp).heightIn(min = 8.dp, max = 8.dp).background(c.named(tag.color)))
                            Text(tag.name, style = t.bodySmall, color = c.textMuted)
                        }
                    }
                }
            }
            if (n.children.isNotEmpty()) {
                val done = n.children.count { it.task.done }
                Text("$done/${n.children.size}", style = t.counterTiny, color = c.textMuted)
                LrIconButton(
                    LrIcon.Expand,
                    stringResource(if (collapsed) R.string.task_expand else R.string.task_collapse),
                    { onToggle(task.id) },
                    modifier = Modifier.rotate(if (collapsed) -90f else 0f),
                )
            }
        }
    }
}

@Composable
private fun ListsSheet(lists: List<TaskList>, vm: TasksViewModel, onDismiss: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf("secondary") }
    LrBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.lists_manage)) {
        lists.forEach { l ->
            LrListRow(
                listName(l), leading = LrIcon.ListIcon,
                onClick = if (l.id == TasksRepositoryImpl.INBOX_ID) null else ({ editing = l.id; name = l.name; color = l.color }),
                trailing = {
                    if (l.id != TasksRepositoryImpl.INBOX_ID) LrIconButton(LrIcon.Delete, stringResource(R.string.list_delete, l.name), { vm.deleteList(l.id) })
                },
            )
        }
        Text(stringResource(R.string.list_delete_hint), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
        LrTextField(name, { name = it }, label = stringResource(if (editing == null) R.string.list_new else R.string.list_rename))
        LrColorPicker(color, { color = it }, describe = { colorKeyName(it) })
        Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            LrSecondaryButton(stringResource(DR.string.common_save), {
                val id = editing ?: vm.newListId()
                vm.saveList(TaskList(id, name, color, lists.size))
                editing = null; name = ""
            }, enabled = name.isNotBlank())
            if (editing != null) LrSecondaryButton(stringResource(DR.string.common_cancel), { editing = null; name = "" })
        }
        Spacer(Modifier.heightIn(min = 8.dp))
    }
}

@Composable
internal fun colorKeyName(key: String): String = stringResource(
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
