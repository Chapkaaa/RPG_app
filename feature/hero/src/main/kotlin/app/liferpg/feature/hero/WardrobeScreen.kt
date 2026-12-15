package app.liferpg.feature.hero

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.HeroSnapshot
import app.liferpg.core.data.wardrobe.BuyResult
import app.liferpg.core.data.wardrobe.ItemState
import app.liferpg.core.data.wardrobe.ItemView
import app.liferpg.core.data.wardrobe.WardrobeRepository
import app.liferpg.core.data.wardrobe.WardrobeState
import app.liferpg.core.design.component.HeroStage
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrRarity
import app.liferpg.core.design.component.LrRarityChip
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.avatar.AvatarSpec
import app.liferpg.feature.hero.avatar.HeroAvatar
import app.liferpg.game.Achievements
import app.liferpg.game.WardrobeSlot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WardrobeViewModel @Inject constructor(
    private val wardrobe: WardrobeRepository,
    private val game: GameRepository,
    private val handle: SavedStateHandle,
) : ViewModel() {
    val state: StateFlow<WardrobeState?> = wardrobe.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val hero: StateFlow<HeroSnapshot?> = game.hero
    val slot: StateFlow<WardrobeSlot> = handle.getStateFlow(KEY_SLOT, WardrobeSlot.TORSO)
    /** Item tried on (not bought or equipped yet): the preview shows it in its slot. */
    val preview: StateFlow<String?> = handle.getStateFlow(KEY_PREVIEW, null)
    val unlockedAchievements: Set<String> get() = game.hero.value?.state?.unlocked?.keys.orEmpty()

    init { viewModelScope.launch { wardrobe.ensureSeeded() } }

    fun selectSlot(s: WardrobeSlot) { handle[KEY_SLOT] = s; handle[KEY_PREVIEW] = null }
    fun togglePreview(id: String) { handle[KEY_PREVIEW] = if (preview.value == id) null else id }

    fun claim(id: String) = viewModelScope.launch {
        if (wardrobe.claim(id)) wardrobe.equip(id)
    }

    fun buy(id: String) = viewModelScope.launch {
        if (wardrobe.buy(id) == BuyResult.BOUGHT) wardrobe.equip(id)
        handle[KEY_PREVIEW] = null
    }
    fun equip(id: String) = viewModelScope.launch { wardrobe.equip(id); handle[KEY_PREVIEW] = null }
    fun unequip(s: WardrobeSlot) = viewModelScope.launch { wardrobe.unequip(s) }

    private companion object {
        const val KEY_SLOT = "wardrobe_slot"
        const val KEY_PREVIEW = "wardrobe_preview"
    }
}

fun slotName(s: WardrobeSlot): Int = when (s) {
    WardrobeSlot.HEAD -> R.string.slot_head
    WardrobeSlot.FACE -> R.string.slot_face
    WardrobeSlot.TORSO -> R.string.slot_torso
    WardrobeSlot.LEGS -> R.string.slot_legs
    WardrobeSlot.FEET -> R.string.slot_feet
    WardrobeSlot.ACCESSORY -> R.string.slot_accessory
    WardrobeSlot.BACK -> R.string.slot_back
    WardrobeSlot.AURA -> R.string.slot_aura
    WardrobeSlot.BACKGROUND -> R.string.slot_background
}

internal fun app.liferpg.game.Rarity.toLr(): LrRarity = LrRarity.valueOf(name)

/** Wardrobe & shop (spec §4.5): pick a slot, try items on (live preview), buy with credits, equip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WardrobeScreen(onBack: () -> Unit, viewModel: WardrobeViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsStateWithLifecycle()
    val hero by viewModel.hero.collectAsStateWithLifecycle()
    val slot by viewModel.slot.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val lang = LocalConfiguration.current.locales[0].language
    var confirm by remember { mutableStateOf<ItemView?>(null) }

    LrScaffold(title = stringResource(R.string.hero_wardrobe), onBack = onBack) { pad ->
        val s = st ?: return@LrScaffold
        val h = hero ?: return@LrScaffold
        val equipped = s.equipped.mapValues { it.value.id }
        val tried = preview?.let { id -> s.items.firstOrNull { it.item.id == id } }
        val shown = if (tried != null) equipped + (tried.item.slot to tried.item.id) else equipped
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            HeroStage(heroStageState(h), Modifier.fillMaxWidth().height(300.dp)) { phase ->
                HeroAvatar(
                    AvatarSpec.from(h.view, shown), phase, Modifier.fillMaxWidth().height(210.dp),
                    contentDescription = stringResource(R.string.wardrobe_preview_a11y, shown.size),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wardrobe_filled, s.slotsFilled, WardrobeSlot.entries.size), style = t.bodySmall, color = c.textMuted)
                    if (tried != null) Text(stringResource(R.string.wardrobe_trying, tried.item.name(lang)), style = t.bodySmall, color = c.secondary)
                }
                Text(stringResource(R.string.hero_credits, GameText.grouped(s.credits)), style = t.counter, color = c.gold)
            }

            LrSectionLabel(stringResource(R.string.wardrobe_slots))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                WardrobeSlot.entries.forEach { ws ->
                    val lvl = s.slotLevels[ws] ?: 1
                    val label = if (s.level < lvl) stringResource(R.string.wardrobe_slot_locked_chip, stringResource(slotName(ws)), lvl)
                    else stringResource(slotName(ws))
                    // filled slots carry a success dot (with "Slots filled: n / 9" above as the text cue)
                    LrFilterChip(label, ws == slot, { viewModel.selectSlot(ws) }, dotColor = if (s.equipped[ws] != null) c.success else null)
                }
            }

            val slotLevel = s.slotLevels[slot] ?: 1
            if (s.level < slotLevel) {
                Text(stringResource(R.string.wardrobe_slot_locked, slotLevel), style = t.body, color = c.textMuted)
            }
            s.items.filter { it.item.slot == slot }.forEach { v ->
                ItemCard(v, lang, selected = v.item.id == preview, unlocked = viewModel.unlockedAchievements,
                    onTry = { viewModel.togglePreview(v.item.id) },
                    onBuy = { confirm = v }, canClaim = s.canClaim(v), onClaim = { viewModel.claim(v.item.id) }, onEquip = { viewModel.equip(v.item.id) }, onUnequip = { viewModel.unequip(v.item.slot) })
            }
        }
    }
    confirm?.let { v ->
        LrDialog(
            title = stringResource(R.string.wardrobe_buy_title, v.item.name(lang)),
            body = stringResource(R.string.wardrobe_buy_body, GameText.grouped(v.item.price), GameText.grouped(st?.credits ?: 0)),
            confirmText = stringResource(R.string.wardrobe_buy_confirm),
            onConfirm = { viewModel.buy(v.item.id); confirm = null },
            dismissText = stringResource(R.string.wardrobe_cancel),
            onDismiss = { confirm = null },
            icon = LrIcon.Star,
        )
    }
}

@Composable
private fun ItemCard(
    v: ItemView, lang: String, selected: Boolean, unlocked: Set<String>,
    onTry: () -> Unit, onBuy: () -> Unit, canClaim: Boolean, onClaim: () -> Unit, onEquip: () -> Unit, onUnequip: () -> Unit,
) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val item = v.item
    LrCardColumn(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.wardrobe_try), onClick = onTry),
        spacing = LrSpacing.s8,
        borderColor = when {
            v.state == ItemState.EQUIPPED -> c.success
            selected -> c.secondary
            else -> c.outline
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            Text(item.name(lang), style = t.h3, color = c.text, modifier = Modifier.weight(1f))
            LrRarityChip(item.rarity.toLr(), stringResource(rarityWord(item.rarity)))
        }
        val status = when (v.state) {
            ItemState.EQUIPPED -> stringResource(R.string.wardrobe_equipped)
            ItemState.OWNED -> stringResource(R.string.wardrobe_owned)
            ItemState.BUYABLE -> stringResource(R.string.wardrobe_price, GameText.grouped(item.price))
            ItemState.NOT_ENOUGH_CREDITS -> stringResource(R.string.wardrobe_price, GameText.grouped(item.price))
            ItemState.LEVEL_LOCKED -> stringResource(R.string.wardrobe_level_locked, item.levelRequired)
            ItemState.SLOT_LOCKED -> stringResource(R.string.wardrobe_slot_locked, v.slotLevel)
            ItemState.ACHIEVEMENT_LOCKED -> {
                val a = item.achievementId?.let { Achievements.byId[it] }
                val name = when {
                    a == null -> "?"
                    a.hidden && a.id !in unlocked -> stringResource(R.string.ach_hidden_name)
                    else -> AchievementText.names[a.id]?.let { stringResource(it) } ?: a.id
                }
                stringResource(R.string.wardrobe_achievement_locked, name)
            }
        }
        Text(status, style = t.counterSmall, color = if (v.state == ItemState.NOT_ENOUGH_CREDITS) c.textMuted else c.text)
        if (selected) Text(stringResource(R.string.wardrobe_trying_hint), style = t.bodySmall, color = c.secondary)
        when (v.state) {
            ItemState.EQUIPPED -> LrSecondaryButton(stringResource(R.string.wardrobe_unequip), onUnequip, Modifier.fillMaxWidth())
            ItemState.OWNED -> LrPrimaryButton(stringResource(R.string.wardrobe_equip), onEquip, Modifier.fillMaxWidth())
            ItemState.BUYABLE -> LrPrimaryButton(stringResource(R.string.wardrobe_buy, GameText.grouped(item.price)), onBuy, Modifier.fillMaxWidth())
            ItemState.NOT_ENOUGH_CREDITS -> Text(stringResource(R.string.wardrobe_no_credits), style = t.bodySmall, color = c.textMuted)
            else -> Unit
        }
        if (canClaim) LrSecondaryButton(stringResource(R.string.wardrobe_claim), onClaim, Modifier.fillMaxWidth())
    }
}
