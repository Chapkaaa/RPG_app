package app.liferpg.feature.habits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.tags.Tag
import app.liferpg.core.data.tags.TagsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

data class HabitForm(
    val habit: Habit,
    val isNew: Boolean,
    /** Cost per day as typed (validated on save). */
    val costText: String,
    val nameError: Boolean = false,
    val costError: Boolean = false,
)

@HiltViewModel
class HabitEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val habits: HabitsRepository,
    private val tagsRepo: TagsRepository,
    private val time: TimeProvider,
) : ViewModel() {
    private val route = handle.toRoute<HabitEditRoute>()
    private val _form = MutableStateFlow<HabitForm?>(null)
    val form: StateFlow<HabitForm?> = _form.asStateFlow()
    val tags: StateFlow<List<Tag>> = tagsRepo.tags.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val existing = route.id?.let { habits.habit(it) }
            val h = existing ?: habits.draft(runCatching { HabitKind.valueOf(route.kind) }.getOrDefault(HabitKind.POSITIVE))
            _form.value = HabitForm(h, existing == null, h.costPerDayMinor?.let { "%d.%02d".format(it / 100, it % 100) }.orEmpty())
        }
    }

    fun now(): Long = time.nowMillis()
    fun zone(): ZoneId = time.zone()

    fun edit(block: (Habit) -> Habit) = _form.update { f -> f?.copy(habit = block(f.habit), nameError = false) }
    fun setCost(text: String) = _form.update { it?.copy(costText = text, costError = false) }

    fun toggleTag(id: String) = edit { h -> h.copy(tagIds = if (id in h.tagIds) h.tagIds - id else h.tagIds + id) }

    fun createTag(name: String, color: String) = viewModelScope.launch {
        val t = tagsRepo.create(name, color)
        edit { it.copy(tagIds = it.tagIds + t.id) }
    }

    /** Validates and saves; calls [onSaved] with the id. */
    fun save(onSaved: (String) -> Unit) {
        val f = _form.value ?: return
        val nameBad = f.habit.name.isBlank()
        val cost = if (f.costText.isBlank()) null else MoneyFormat.parse(f.costText)
        val costBad = f.costText.isNotBlank() && cost == null
        if (nameBad || costBad) { _form.value = f.copy(nameError = nameBad, costError = costBad); return }
        viewModelScope.launch {
            val h = f.habit.copy(costPerDayMinor = cost, startedAt = f.habit.startedAt.coerceAtMost(time.nowMillis()))
            onSaved(habits.save(h))
        }
    }
}
