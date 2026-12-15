package app.liferpg.feature.habits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitDetail
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.game.RelapseSeverity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class HabitDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val habits: HabitsRepository,
    private val time: TimeProvider,
    private val game: GameRepository,
    private val actions: app.liferpg.core.data.notify.HabitActions,
) : ViewModel() {
    val id: String = handle.toRoute<HabitDetailRoute>().id
    val detail: StateFlow<HabitDetail?> = habits.detail(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun now(): Long = time.nowMillis()
    fun zone(): ZoneId = time.zone()

    fun done() = launch { actions.complete(id, app.liferpg.core.data.notify.HabitActions.Source.APP) }
    fun skip() = launch { habits.skipToday(id) }
    fun fail() = launch { habits.failToday(id) }
    fun clear() = launch { habits.clearToday(id) }
    fun slip(atMillis: Long, severity: RelapseSeverity, note: String?) = launch { habits.logSlip(id, atMillis, severity, note) }
    fun deleteSlip(relapseId: String) = launch { habits.deleteSlip(relapseId) }
    fun archive(archived: Boolean) = launch { habits.setArchived(id, archived) }
    fun delete(onDone: () -> Unit) = launch { habits.delete(id); onDone() }
    fun refresh() = launch { game.refresh() }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}
