package app.liferpg.feature.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.neon.CharacterRepository
import app.liferpg.core.data.neon.QuestRepository
import app.liferpg.game.BoardGenerator
import app.liferpg.game.City
import app.liferpg.game.DistrictView
import app.liferpg.game.NpcLine
import app.liferpg.game.ComebackConfig
import app.liferpg.game.EconomyConfig
import app.liferpg.game.GameClock
import app.liferpg.game.QuestTier
import app.liferpg.game.Stat
import app.liferpg.game.WeekBoard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
    val board: WeekBoard? = null,
    val canAccept: Boolean = false,
    val chests: Int = 0,
    val inventory: Map<String, Int> = emptyMap(),
    val shards: Int = 0,
    val credits: Long = 0,
    val economy: EconomyConfig = EconomyConfig(),
    val districts: List<DistrictView> = emptyList(),
    val npc: NpcLine? = null,
)

/** What the last opened chest gave (diff of credits / inventory / shards). */
data class Loot(val credits: Long, val items: Map<String, Int>, val shards: Int)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModel @Inject constructor(
    private val game: GameRepository,
    private val habits: HabitsRepository,
    private val character: CharacterRepository,
    private val quests: QuestRepository,
) : ViewModel() {
    private val _tiers = MutableStateFlow<Map<String, QuestTier>>(emptyMap())
    /** Tier picked on each card before accepting. */
    val tiers: StateFlow<Map<String, QuestTier>> = _tiers
    private val _loot = MutableStateFlow<Loot?>(null)
    val loot: StateFlow<Loot?> = _loot
    private var boardRequested: String? = null
    /** One NPC line per app open: chosen on the first state with a character, then kept. */
    private var npcChosen = false
    private var npcLine: NpcLine? = null


    val ui: StateFlow<GameUi> = game.hero.filterNotNull()
        .mapLatest { hero ->
            val legend = hero.state.legend ?: return@mapLatest GameUi(loading = false)
            val week = GameClock.weekId(hero.today)
            if (hero.state.board?.weekId != week && boardRequested != week) {
                boardRequested = week
                viewModelScope.launch { quests.ensureBoard() }
            }
            if (!npcChosen) { npcChosen = true; npcLine = City.npcLine(hero.state, game.config) }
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
                board = hero.state.board?.takeIf { it.weekId == week },
                canAccept = BoardGenerator.canAccept(hero.today.toString(), game.config.quest),
                chests = hero.state.chests.size,
                inventory = hero.state.inventory,
                shards = hero.state.shards,
                credits = hero.state.credits,
                economy = game.config,
                districts = City.districts(hero.state, game.config),
                npc = npcLine,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GameUi())

    fun pickTier(offerId: String, tier: QuestTier) = _tiers.update { it + (offerId to tier) }
    fun accept(offerId: String) = viewModelScope.launch { quests.accept(offerId, _tiers.value[offerId] ?: QuestTier.BRONZE) }
    fun reroll(offerId: String) = viewModelScope.launch { quests.reroll(offerId) }
    fun buy(itemId: String) = viewModelScope.launch { quests.buy(itemId) }
    fun use(itemId: String, stat: Stat? = null) = viewModelScope.launch { quests.use(itemId, stat) }
    fun dismissLoot() { _loot.value = null }

    fun openChest() = viewModelScope.launch {
        val before = game.hero.filterNotNull().first().state
        val chest = before.chests.firstOrNull() ?: return@launch
        quests.openChest(chest.chestId)
        val after = game.hero.filterNotNull().first().state
        val items = (after.inventory.keys + before.inventory.keys).associateWith { (after.inventory[it] ?: 0) - (before.inventory[it] ?: 0) }.filterValues { it > 0 }
        _loot.value = Loot(after.credits - before.credits, items, after.shards - before.shards)
    }

    init {
        viewModelScope.launch { game.refresh() }
    }
}
