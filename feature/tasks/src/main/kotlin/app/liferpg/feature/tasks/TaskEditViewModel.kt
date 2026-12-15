package app.liferpg.feature.tasks

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.tags.Tag
import app.liferpg.core.data.tags.TagsRepository
import app.liferpg.core.data.tasks.Task
import app.liferpg.core.data.tasks.TaskList
import app.liferpg.core.data.tasks.TaskRules
import app.liferpg.core.data.tasks.TasksRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class TaskEditUi(
    val task: Task,
    val isNew: Boolean,
    val children: List<Task>,
    val parent: Task?,
    val depth: Int,
    val titleError: Boolean = false,
)

@HiltViewModel
class TaskEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tasks: TasksRepository,
    private val tagsRepo: TagsRepository,
    game: GameRepository,
) : ViewModel() {
    private val route = handle.toRoute<TaskEditRoute>()
    private val draft = MutableStateFlow<Task?>(null)
    private var isNew = route.id == null
    private val titleError = MutableStateFlow(false)

    val lists: StateFlow<List<TaskList>> = tasks.lists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tags: StateFlow<List<Tag>> = tagsRepo.tags.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val today: StateFlow<LocalDate?> = game.hero.filterNotNull().let { f ->
        kotlinx.coroutines.flow.flow { f.collect { emit(it.today) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ui: StateFlow<TaskEditUi?> = combine(draft.filterNotNull(), tasks.tasks, titleError) { d, all, err ->
        TaskEditUi(
            task = d, isNew = isNew,
            children = TaskRules.children(d.id, all).sortedWith(compareBy({ it.sortOrder }, { it.createdAt })),
            parent = d.parentId?.let { p -> all.firstOrNull { it.id == p } },
            depth = TaskRules.depthOf(d, all + d),
            titleError = err,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            draft.value = route.id?.let { tasks.task(it) } ?: tasks.draft(route.listId, route.parentId)
        }
    }

    fun edit(block: (Task) -> Task) { draft.update { it?.let(block) }; titleError.value = false }
    fun toggleTag(id: String) = edit { t -> t.copy(tagIds = if (id in t.tagIds) t.tagIds - id else t.tagIds + id) }
    fun createTag(name: String, color: String) = viewModelScope.launch {
        val tag = tagsRepo.create(name, color)
        edit { it.copy(tagIds = it.tagIds + tag.id) }
    }

    private suspend fun persist(): Boolean {
        val t = draft.value ?: return false
        if (t.title.isBlank()) { titleError.value = true; return false }
        tasks.save(t)
        isNew = false
        return true
    }

    fun save(onSaved: () -> Unit) = viewModelScope.launch { if (persist()) onSaved() }

    /** Adds a subtask inline (saves this task first if it is new). */
    fun addSubtask(title: String) = viewModelScope.launch {
        if (title.isBlank() || !persist()) return@launch
        val parent = draft.value ?: return@launch
        val child = tasks.draft(parent.listId, parent.id).copy(title = title.trim())
        tasks.save(child)
    }

    fun setChildDone(id: String, done: Boolean) = viewModelScope.launch { tasks.setDone(id, done) }
    fun setDone(done: Boolean) = viewModelScope.launch {
        if (!persist()) return@launch
        draft.value?.let { tasks.setDone(it.id, done) }
        draft.value = draft.value?.let { tasks.task(it.id) }
    }

    fun delete(onDeleted: () -> Unit) = viewModelScope.launch {
        draft.value?.let { if (!isNew) tasks.delete(it.id) }
        onDeleted()
    }

    /** Saves and returns the id so the UI can open a child for editing (depth ≥ 3). */
    fun saveThen(block: (String) -> Unit) = viewModelScope.launch { if (persist()) draft.value?.let { block(it.id) } }
}
