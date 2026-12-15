package app.liferpg.feature.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.HeroSnapshot
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.data.tasks.TasksRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceSummary
import app.liferpg.core.data.notes.NotesRepository
import app.liferpg.core.data.notes.NotesSummary
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Hub tile summaries. Hero numbers are live from the game engine (Phase 1); module tiles stay at
 * zero until their phase lands and replaces one field with its repository flow.
 */
@Immutable
data class HubState(
    val hero: HeroSnapshot? = null,
    val notes: NotesSummary? = null,
    val habitsDoneToday: Int = 0,
    val habitsScheduledToday: Int = 0,
    val tasksOpenToday: Int = 0,
    val bestStreakDays: Int = 0,
    val habitsCount: Int = 0,
    val finance: FinanceSummary? = null,
    val externalAppPackage: String? = null,
    val equipped: Map<app.liferpg.game.WardrobeSlot, String>? = null,
) {
    val heroLevel: Int get() = hero?.view?.level ?: 1
}

@HiltViewModel
class HubViewModel @Inject constructor(
    settings: SettingsRepository,
    game: GameRepository,
    habits: HabitsRepository,
    tasks: TasksRepository,
    finance: FinanceRepository,
    private val notes: NotesRepository,
    wardrobe: app.liferpg.core.data.wardrobe.WardrobeRepository,
) : ViewModel() {
    fun refreshNotes() { viewModelScope.launch { notes.scan() } }

    val state: StateFlow<HubState> = combine(
        combine(settings.settings, game.hero, habits.overview) { s, hero, h -> Triple(s, hero, h) },
        tasks.openToday, finance.summary, notes.summary, wardrobe.equippedIds,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val (s, hero, h) = arr[0] as Triple<app.liferpg.core.data.settings.AppSettings, HeroSnapshot?, app.liferpg.core.data.habits.HabitsOverview>
        val open = arr[1] as Int
        val fin = arr[2] as FinanceSummary?
        val n = arr[3] as NotesSummary?
        @Suppress("UNCHECKED_CAST")
        val eq = arr[4] as Map<app.liferpg.game.WardrobeSlot, String>
        HubState(
            hero = hero,
            externalAppPackage = s.externalAppPackage,
            habitsDoneToday = h.doneToday,
            habitsScheduledToday = h.dueToday,
            bestStreakDays = h.bestStreakDays,
            habitsCount = h.cards.size,
            tasksOpenToday = open,
            finance = fin,
            notes = n,
            equipped = eq,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HubState())
}
