package app.liferpg.feature.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitCard
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsOverview
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.tags.Tag
import app.liferpg.core.data.tags.TagsRepository
import app.liferpg.game.AppliedMiss
import app.liferpg.game.RestTokenApplied
import app.liferpg.game.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HabitsFilter(val kind: HabitKind? = null, val stat: Stat? = null, val tagId: String? = null)

data class HabitsUi(
    val overview: HabitsOverview,
    val visible: List<HabitCard>,
    val tags: List<Tag>,
    val filter: HabitsFilter,
    val restTokens: Int,
    /** Penalised misses a rest token can still refund (newest first). */
    val refundable: List<AppliedMiss>,
)

@HiltViewModel
class HabitsViewModel @Inject constructor(
    private val habits: HabitsRepository,
    tags: TagsRepository,
    private val game: GameRepository,
    private val time: TimeProvider,
    private val actions: app.liferpg.core.data.notify.HabitActions,
) : ViewModel() {
    private val filter = MutableStateFlow(HabitsFilter())

    val ui: StateFlow<HabitsUi?> = combine(habits.overview, tags.tags, filter, game.hero) { o, t, f, hero ->
        HabitsUi(
            overview = o,
            visible = o.cards.filter { c ->
                (f.kind == null || c.habit.kind == f.kind) &&
                    (f.stat == null || f.stat in c.habit.allStats) &&
                    (f.tagId == null || f.tagId in c.habit.tagIds)
            },
            tags = t,
            filter = f,
            restTokens = hero?.view?.restTokens ?: 0,
            refundable = hero?.state?.refundableMisses.orEmpty().reversed(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun now(): Long = time.nowMillis()

    fun setKind(k: HabitKind?) = filter.update { it.copy(kind = k) }
    fun setStat(s: Stat?) = filter.update { it.copy(stat = if (it.stat == s) null else s) }
    fun setTag(id: String?) = filter.update { it.copy(tagId = if (it.tagId == id) null else id) }

    fun toggleDone(card: HabitCard) = launch {
        if (card.todayState == app.liferpg.core.data.habits.DayState.DONE) habits.clearToday(card.habit.id) else actions.complete(card.habit.id, app.liferpg.core.data.notify.HabitActions.Source.APP)
    }
    fun skip(id: String) = launch { habits.skipToday(id) }
    fun fail(id: String) = launch { habits.failToday(id) }
    fun clear(id: String) = launch { habits.clearToday(id) }

    fun applyToken(miss: AppliedMiss) = launch {
        val s = game.stamp()
        game.record(RestTokenApplied(s.id, s.occurredAt, s.day, miss.eventId))
    }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}
