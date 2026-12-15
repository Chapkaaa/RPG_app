package app.liferpg.feature.stats

import app.liferpg.feature.hero.R as HeroR
import app.liferpg.feature.hero.AchievementText
import app.liferpg.feature.hero.rarity
import app.liferpg.feature.hero.rarityWord
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.design.component.LrCard
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColors
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.game.AchievementContext
import app.liferpg.game.AchievementDef
import app.liferpg.game.AchievementGroup
import app.liferpg.game.Achievements
import app.liferpg.game.Rarity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AchievementUi(
    val def: AchievementDef,
    val unlockedDay: String?,
    val progress: Long,
    val xp: Long,
    val credits: Long,
) {
    val unlocked: Boolean get() = unlockedDay != null
}

@HiltViewModel
class AchievementsViewModel @Inject constructor(game: GameRepository) : ViewModel() {
    val items: StateFlow<List<AchievementUi>> = game.hero.map { h ->
        if (h == null) return@map emptyList()
        val ctx = AchievementContext(h.state, game.levels, h.installDay)
        Achievements.all.map { d ->
            AchievementUi(d, h.state.unlocked[d.id], Achievements.progress(d, ctx).first, Achievements.xp(game.config, d.rarity), Achievements.credits(game.config, d.rarity))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

fun groupIcon(g: AchievementGroup): LrIcon = when (g) {
    AchievementGroup.HABITS -> LrIcon.Habits
    AchievementGroup.QUITTING -> LrIcon.StatWil
    AchievementGroup.TASKS -> LrIcon.Tasks
    AchievementGroup.NOTES -> LrIcon.Notes
    AchievementGroup.FINANCE -> LrIcon.Finance
    AchievementGroup.HERO -> LrIcon.Star
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AchievementsScreen(onBack: () -> Unit, viewModel: AchievementsViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var rarity by rememberSaveable { mutableStateOf<Rarity?>(null) }
    var status by rememberSaveable { mutableStateOf(0) } // 0 all, 1 unlocked, 2 locked
    val shown = items.filter { (rarity == null || it.def.rarity == rarity) && (status == 0 || (status == 1) == it.unlocked) }
    LrScaffold(title = stringResource(HeroR.string.ach_title), onBack = onBack) { pad ->
        LazyVerticalGrid(
            GridCells.Adaptive(156.dp), Modifier.fillMaxSize().padding(pad),
            horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    Text(stringResource(HeroR.string.ach_count, items.count { it.unlocked }, items.size), style = t.counterSmall, color = c.text)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        LrFilterChip(stringResource(HeroR.string.ach_all), rarity == null, { rarity = null })
                        Rarity.entries.forEach { r -> LrFilterChip(stringResource(rarityWord(r)), rarity == r, { rarity = if (rarity == r) null else r }, dotColor = c.rarity(r)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        listOf(HeroR.string.ach_all, HeroR.string.ach_unlocked, HeroR.string.ach_locked).forEachIndexed { i, res -> LrFilterChip(stringResource(res), status == i, { status = i }) }
                    }
                }
            }
            items(shown, key = { it.def.id }) { a -> AchievementCard(a) }
            item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(bottom = LrSpacing.s32)) }
        }
    }
}

/** HANDOFF §8.7: unlocked = rarity border + icon + name + condition; locked = desaturated silhouette, lock, condition, 75 % opacity. */
@Composable
fun AchievementCard(a: AchievementUi) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val hiddenLocked = a.def.hidden && !a.unlocked
    val name = if (hiddenLocked) stringResource(HeroR.string.ach_hidden_name) else stringResource(AchievementText.names.getValue(a.def.id))
    val desc = if (hiddenLocked) stringResource(HeroR.string.ach_hidden_desc) else stringResource(AchievementText.descriptions.getValue(a.def.id))
    val rarityName = stringResource(rarityWord(a.def.rarity))
    val a11y = stringResource(if (a.unlocked) HeroR.string.ach_a11y_unlocked else HeroR.string.ach_a11y_locked, name, "$rarityName. $desc")
    LrCard(
        Modifier.fillMaxWidth().heightIn(min = 170.dp).alpha(if (a.unlocked) 1f else 0.75f).clearAndSetSemantics { contentDescription = a11y },
        borderColor = if (a.unlocked) c.rarity(a.def.rarity) else c.outline,
        padding = androidx.compose.foundation.layout.PaddingValues(LrSpacing.s12),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                app.liferpg.core.design.icon.LrIcon(
                    if (a.unlocked) groupIcon(a.def.group) else LrIcon.Lock, null,
                    tint = if (a.unlocked) c.rarity(a.def.rarity) else c.textFaint, size = 28.dp,
                )
                Box(Modifier.weight(1f))
                Text(rarityName, style = t.label, color = if (a.unlocked) c.rarity(a.def.rarity) else c.textMuted)
            }
            Text(name, style = t.bodyStrong, color = c.text, maxLines = 2)
            Text(desc, style = t.bodySmall, color = c.textMuted, maxLines = 3)
            if (!a.unlocked && !hiddenLocked && a.def.target > 1) {
                app.liferpg.core.design.component.LrBar(a.progress.toFloat() / a.def.target, { androidx.compose.ui.graphics.SolidColor(c.secondary) }, height = 6.dp)
                Text(stringResource(HeroR.string.ach_progress, a.progress.toInt(), a.def.target.toInt()), style = t.counterTiny, color = c.textMuted)
            }
            Text(stringResource(HeroR.string.ach_reward, a.xp.toInt(), a.credits.toInt()), style = t.counterTiny, color = if (a.unlocked) c.text else c.textMuted)
        }
    }
}

/**
 * One-time unlock moment (HANDOFF motion: "level-up / achievement = burst once"): a short radial
 * burst in the rarity colour, the card, one confirm haptic. Reduced motion → fade only.
 */
@Composable
fun AchievementUnlockOverlay(id: String, onDone: () -> Unit, game: AchievementOverlayData) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val m = LifeRpgTheme.motion
    val def = Achievements.byId[id] ?: run { LaunchedEffect(id) { onDone() }; return }
    val haptic = LocalHapticFeedback.current
    val burst = remember(id) { Animatable(0f) }
    val pop = remember(id) { Animatable(if (m.reduced) 1f else 0.6f) }
    LaunchedEffect(id) {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        if (!m.reduced) {
            pop.animateTo(1f, tween(m.durEmphasis, easing = m.emphasized))
            burst.animateTo(1f, tween(700))
        }
    }
    val color = c.rarity(def.rarity)
    Box(
        Modifier.fillMaxSize().background(c.scrim).clickable(onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        if (!m.reduced) {
            Canvas(Modifier.size(320.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val p = burst.value
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    val r0 = size.minDimension * (0.18f + 0.22f * p)
                    val r1 = size.minDimension * (0.24f + 0.26f * p)
                    drawLine(
                        color.copy(alpha = (1f - p).coerceIn(0f, 1f)),
                        Offset(center.x + r0 * kotlin.math.cos(a).toFloat(), center.y + r0 * kotlin.math.sin(a).toFloat()),
                        Offset(center.x + r1 * kotlin.math.cos(a).toFloat(), center.y + r1 * kotlin.math.sin(a).toFloat()),
                        3.dp.toPx(),
                    )
                }
            }
        }
        Column(
            Modifier.scale(pop.value).padding(LrSpacing.s24).background(c.surface2, LrShapes.sheet).padding(LrSpacing.s24),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
        ) {
            Text(stringResource(HeroR.string.ach_unlocked_banner), style = t.label, color = color)
            app.liferpg.core.design.icon.LrIcon(groupIcon(def.group), null, tint = color, size = 48.dp)
            Text(stringResource(AchievementText.names.getValue(id)), style = t.h2, color = c.text, textAlign = TextAlign.Center)
            Text(stringResource(AchievementText.descriptions.getValue(id)), style = t.body, color = c.textMuted, textAlign = TextAlign.Center)
            Text(stringResource(HeroR.string.ach_reward, game.xp(def).toInt(), game.credits(def).toInt()), style = t.counterSmall, color = c.text)
            LrPrimaryButton(stringResource(HeroR.string.ach_close), onDone, icon = LrIcon.Check)
        }
    }
}

/** Reward lookup for the overlay (from the engine config). */
class AchievementOverlayData(private val config: app.liferpg.game.EconomyConfig) {
    fun xp(d: AchievementDef) = Achievements.xp(config, d.rarity)
    fun credits(d: AchievementDef) = Achievements.credits(config, d.rarity)
}
