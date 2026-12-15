package app.liferpg.feature.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.neon.CharacterDraft
import app.liferpg.core.data.neon.CharacterRepository
import app.liferpg.core.data.neon.CharacterScan
import app.liferpg.game.Address
import app.liferpg.game.CharacterConfig
import app.liferpg.game.Origin
import app.liferpg.game.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Steps of character creation (spec § 2.2). */
enum class CreationStep { BOOT, ORIGIN, LOOK, CLASS, SHADOW, VOWS, HORIZON }

data class CreationUi(
    val step: CreationStep = CreationStep.BOOT,
    val scan: CharacterScan? = null,
    val draft: CharacterDraft? = null,
    /** Vow slot the habit list currently fills (0-based). */
    val vowSlot: Int = 0,
    val query: String = "",
    val signing: Boolean = false,
    val signed: Boolean = false,
    val cfg: CharacterConfig = CharacterConfig(),
)

@HiltViewModel
class CharacterCreationViewModel @Inject constructor(
    private val character: CharacterRepository,
    game: GameRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(CreationUi(cfg = game.config.character))
    val ui: StateFlow<CreationUi> = _ui

    init {
        viewModelScope.launch { rescan() }
    }

    /** Re-reads history (also after the user created a habit from the vows step). */
    fun rescan() {
        viewModelScope.launch {
            val scan = character.scan()
            _ui.update { u ->
                val draft = u.draft ?: character.quickDraft(scan).copy(quickStart = false, vows = List(u.cfg.vowsMax) { emptyList() })
                u.copy(scan = scan, draft = draft)
            }
        }
    }

    fun next() = _ui.update { u -> u.copy(step = CreationStep.entries.getOrElse(u.step.ordinal + 1) { u.step }) }

    /** Back one step; false when already on the first one (the screen closes). */
    fun back(): Boolean {
        val u = _ui.value
        if (u.step.ordinal == 0) return false
        _ui.value = u.copy(step = CreationStep.entries[u.step.ordinal - 1])
        return true
    }

    /** Accept every recommendation and jump to signing; the hold-to-sign stays. */
    fun quickStart() = _ui.update { u ->
        val scan = u.scan ?: return@update u
        val q = character.quickDraft(scan)
        val vows = q.vows + List((u.cfg.vowsMax - q.vows.size).coerceAtLeast(0)) { emptyList() }
        u.copy(draft = q.copy(vows = vows, heroName = u.draft?.heroName.orEmpty(), address = u.draft?.address ?: q.address), step = CreationStep.HORIZON)
    }

    private fun edit(f: (CharacterDraft) -> CharacterDraft) = _ui.update { u -> u.draft?.let { u.copy(draft = f(it)) } ?: u }

    fun setOrigin(o: Origin) = edit { it.copy(origin = o) }
    fun setName(name: String) = edit { it.copy(heroName = name.take(NAME_MAX)) }
    fun setAddress(a: Address) = edit { it.copy(address = a) }
    fun setClass(s: Stat?) = edit { it.copy(homeStat = s) }
    fun setHorizon(months: Int) = edit { it.copy(horizonMonths = months) }

    fun toggleShadow(id: String) = edit { d ->
        val max = _ui.value.cfg.shadowsMax
        when {
            id in d.shadows -> d.copy(shadows = d.shadows - id)
            d.shadows.size >= max -> d.copy(shadows = d.shadows.drop(1) + id)
            else -> d.copy(shadows = d.shadows + id)
        }
    }

    fun selectVowSlot(i: Int) = _ui.update { it.copy(vowSlot = i) }
    fun setQuery(q: String) = _ui.update { it.copy(query = q) }

    /** Adds [habitId] to the current vow slot, or removes it; a habit belongs to one vow only. */
    fun toggleVowHabit(habitId: String) = edit { d ->
        val slot = _ui.value.vowSlot
        val vows = d.vows.mapIndexed { i, ids ->
            when {
                i == slot && habitId in ids -> ids - habitId
                i == slot -> ids + habitId
                else -> ids - habitId
            }
        }
        d.copy(vows = vows)
    }

    fun sign() {
        val u = _ui.value
        val draft = u.draft ?: return
        if (u.signing || u.signed) return
        _ui.value = u.copy(signing = true)
        viewModelScope.launch {
            character.sign(draft)
            _ui.update { it.copy(signing = false, signed = true) }
        }
    }

    private companion object { const val NAME_MAX = 24 }
}
