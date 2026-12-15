package app.liferpg.feature.tasks

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.tags.Tag
import app.liferpg.core.data.tags.TagsRepository
import app.liferpg.core.data.tasks.TaskFilter
import app.liferpg.core.data.tasks.TaskList
import app.liferpg.core.data.tasks.TaskNode
import app.liferpg.core.data.tasks.TaskRules
import app.liferpg.core.data.tasks.TaskSort
import app.liferpg.core.data.tasks.TaskView
import app.liferpg.core.data.tasks.TasksRepository
import app.liferpg.game.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class TasksUi(
    val nodes: List<TaskNode>,
    val lists: List<TaskList>,
    val tags: List<Tag>,
    val filter: TaskFilter,
    val today: LocalDate,
    val collapsed: Set<String>,
)

@HiltViewModel
class TasksViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tasks: TasksRepository,
    tags: TagsRepository,
    private val game: GameRepository,
    private val time: TimeProvider,
) : ViewModel() {
    // view + sort survive process death; the rest is cheap to re-pick
    private val filter = MutableStateFlow(
        TaskFilter(
            view = runCatching { TaskView.valueOf(handle["view"] ?: "") }.getOrDefault(TaskView.ALL),
            sort = runCatching { TaskSort.valueOf(handle["sort"] ?: "") }.getOrDefault(TaskSort.DUE),
        ),
    )
    private val collapsed = MutableStateFlow(emptySet<String>())
    private val saved = handle

    val ui: StateFlow<TasksUi?> = combine(tasks.tasks, tasks.lists, tags.tags, filter, combine(game.hero.filterNotNull(), collapsed) { h, c -> h to c }) { t, l, tg, f, (hero, col) ->
        TasksUi(TaskRules.tree(t, f, hero.today, time.nowMillis(), game.clock()), l, tg, f, hero.today, col)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setView(v: TaskView) { filter.update { it.copy(view = v) }; saved["view"] = v.name }
    fun setList(id: String?) = filter.update { it.copy(listId = if (it.listId == id) null else id) }
    fun setStat(s: Stat) = filter.update { it.copy(stat = if (it.stat == s) null else s) }
    fun setTag(id: String) = filter.update { it.copy(tagId = if (it.tagId == id) null else id) }
    fun setQuery(q: String) = filter.update { it.copy(query = q) }
    fun cycleSort() {
        filter.update { it.copy(sort = TaskSort.entries[(it.sort.ordinal + 1) % TaskSort.entries.size]) }
        saved["sort"] = filter.value.sort.name
    }
    fun toggleCollapsed(id: String) = collapsed.update { if (id in it) it - id else it + id }

    fun setDone(id: String, done: Boolean) = viewModelScope.launch { tasks.setDone(id, done) }

    fun saveList(list: TaskList) = viewModelScope.launch { tasks.saveList(list) }
    fun deleteList(id: String) = viewModelScope.launch { tasks.deleteList(id) }
    fun newListId(): String = app.liferpg.core.data.common.Ids.newId(time.nowMillis())
}
