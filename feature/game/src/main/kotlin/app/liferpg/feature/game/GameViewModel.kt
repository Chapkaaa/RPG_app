package app.liferpg.feature.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.neon.CharacterRepository
import app.liferpg.game.ComebackConfig
import app.liferpg.game.ComebackState
import app.liferpg.game.Legend
import app.liferpg.game.WeeklyNoteFacts
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** One vow row of the Dossier: habit names, votes, and whether every habit is gone (N11). */
data class DossierVow(val names: List<String>, val votes: Long, val archived: Boolean)

data class GameUi(
    val loading: Boolean = true,
    val legend: Legend? = null,
    val vows: List<DossierVow> = emptyList(),
    val horizonEnd: LocalDate? = null,
    val staticCharge: Int = 0,
    val comeback: ComebackState? = null,
    val comebackRewards: ComebackConfig = ComebackConfig(),
    val note: WeeklyNoteFacts? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModel @Inject constructor(
    private val game: GameRepository,
    private val habits: HabitsRepository,
    private val character: CharacterRepository,
) : ViewModel() {

    val ui: StateFlow<GameUi> = game.hero.filterNotNull()
        .mapLatest { hero ->
            val legend = hero.state.legend ?: return@mapLatest GameUi(loading = false)
            val live = habits.history().first.associateBy { it.id }
            val vows = legend.vows.map { v ->
                val present = v.habitIds.mapNotNull { live[it] }
                DossierVow(
                    names = present.map { it.name },
                    votes = hero.state.vowVotes[v.vowId] ?: 0L,
                    archived = present.isEmpty() || present.all { it.archived },
                )
            }
            GameUi(
                loading = false,
                legend = legend,
                vows = vows,
                horizonEnd = LocalDate.parse(legend.signedDay).plusMonths(legend.horizonMonths.toLong()),
                staticCharge = hero.state.staticCharge,
                comeback = hero.state.comeback,
                comebackRewards = game.config.comeback,
                note = character.lastWeekNote(),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GameUi())

    init {
        viewModelScope.launch { game.refresh() }
    }
}
