package app.liferpg.feature.hero

import app.liferpg.core.design.component.LrListRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.game.HeroSnapshot
import app.liferpg.core.design.component.HeroStage
import app.liferpg.core.design.component.HeroStageState
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrRarity
import app.liferpg.core.design.component.LrRarityChip
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrStatBar
import app.liferpg.core.design.component.LrTagChip
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.stat
import app.liferpg.feature.hero.avatar.AvatarSpec
import app.liferpg.feature.hero.avatar.HeroAvatar
import app.liferpg.game.Buff
import app.liferpg.game.RoadmapProgress
import app.liferpg.game.Stat
import app.liferpg.game.WardrobeSlot
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.game.StatInsight
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Hero sheet (spec §4.4), full screen: stage, credits, buffs, stats, "why did I grow",
 * roadmap and the economy log. Laid out with design-system components only.
 */
@Composable
fun HeroScreen(
    onBack: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenWardrobe: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenRoadmap: () -> Unit,
    viewModel: HeroViewModel = hiltViewModel(),
) {
    val wardrobe by viewModel.wardrobe.collectAsStateWithLifecycle()
    val snap by viewModel.hero.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val roadmap by viewModel.roadmap.collectAsStateWithLifecycle()
    val window by viewModel.window.collectAsStateWithLifecycle()
    LrScaffold(title = stringResource(R.string.hero_screen_title), onBack = onBack) { pad ->
        val s = snap ?: return@LrScaffold
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s24),
        ) {
            val equipped = wardrobe?.equipped
            HeroHeader(s, equipped?.mapValues { it.value.id })
            EquippedSection(equipped, onOpenWardrobe)
            BuffsSection(s)
            StatsSection(s)
            InsightsSection(insights, window, viewModel::setWindow)
            ButtonsSection(onOpenLog, onOpenAchievements, onOpenRoadmap)
        }
    }
}

@Composable
fun heroStageState(s: HeroSnapshot) = HeroStageState(
    level = s.view.level,
    title = stringResource(GameText.title(s.view.title)),
    hp = s.view.hp,
    xpIntoLevel = s.view.xpIntoLevel,
    xpForNextLevel = s.view.xpForNextLevel,
    hpLabel = stringResource(R.string.hp_short),
    xpLabel = stringResource(R.string.xp_short),
    levelLabel = stringResource(R.string.level_short, s.view.level),
)

@Composable
private fun HeroHeader(s: HeroSnapshot, equipped: Map<WardrobeSlot, String>?) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val title = stringResource(GameText.title(s.view.title))
    HeroStage(heroStageState(s), Modifier.fillMaxWidth().height(340.dp)) { phase ->
        HeroAvatar(
            AvatarSpec.from(s.view, equipped), phase, Modifier.fillMaxWidth().height(240.dp),
            contentDescription = stringResource(R.string.avatar_description, s.view.level, title),
        )
    }
    Row(Modifier.fillMaxWidth().padding(top = LrSpacing.s12), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(GameText.mood(s.view.mood)), style = t.h3, color = c.text)
            Text(pluralStringResource(R.plurals.hero_rest_tokens, s.view.restTokens, s.view.restTokens), style = t.bodySmall, color = c.textMuted)
        }
        Text(stringResource(R.string.hero_credits, GameText.grouped(s.view.credits)), style = t.counter, color = c.gold)
    }
    if (s.view.onVacation) Text(stringResource(R.string.hero_vacation_on), style = t.bodySmall, color = c.secondary)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuffsSection(s: HeroSnapshot) {
    val c = LifeRpgTheme.colors
    Section(stringResource(R.string.hero_effects)) {
        if (s.view.buffs.isEmpty()) {
            Text(stringResource(R.string.hero_effects_none), style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                s.view.buffs.forEach { b ->
                    val parts = buildList {
                        add(stringResource(GameText.buff(b.buff)))
                        add(stringResource(R.string.hero_buff_xp, GameText.formatFactor(b.xpPercent)))
                        if (b.buff == Buff.EXHAUSTED) add(stringResource(R.string.hero_buff_no_credits))
                        b.untilMillis?.let { add(stringResource(R.string.hero_buff_until, formatTime(it))) }
                    }
                    val dot = when (b.buff) {
                        Buff.ON_FIRE -> c.accent
                        Buff.SHAKEN, Buff.EXHAUSTED -> c.danger
                        Buff.TIRED -> c.warning
                    }
                    LrTagChip(parts.joinToString(" · "), dot)
                }
            }
        }
    }
}

@Composable
private fun StatsSection(s: HeroSnapshot) {
    Section(stringResource(R.string.hero_stats)) {
        Stat.entries.forEach { stat ->
            val v = s.view.stats.getValue(stat)
            val name = stringResource(GameText.stat(stat))
            LrStatBar(
                stat = stat.toLr(),
                label = stringResource(GameText.statShort(stat)),
                progress = v.xpIntoLevel.toFloat() / v.xpForNextLevel.coerceAtLeast(1),
                valueText = stringResource(R.string.hero_stat_value, v.level, v.xpIntoLevel.toInt(), v.xpForNextLevel.toInt()),
                accessibilityText = stringResource(R.string.hero_stat_a11y, name, v.level, v.xpIntoLevel.toInt(), v.xpForNextLevel.toInt()),
            )
        }
    }
}

@Composable
private fun InsightsSection(insights: List<StatInsight>, window: Int, onWindow: (Int) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    Section(stringResource(R.string.hero_insights)) {
        LrSegmentedControl(
            listOf(14 to stringResource(R.string.hero_window_14), 90 to stringResource(R.string.hero_window_90)),
            window, onWindow,
        )
        val active = insights.filter { it.netXp != 0L }
        if (active.isEmpty()) {
            Text(stringResource(R.string.hero_insights_none), style = t.bodySmall, color = c.textMuted)
        }
        active.forEach { ins ->
            val statColor = c.stat(ins.stat.toLr())
            Column(
                Modifier.fillMaxWidth().clearAndSetSemantics { },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val statName = stringResource(GameText.stat(ins.stat))
                val head = if (ins.levelDelta == 0) {
                    stringResource(R.string.hero_insight_head_xp, statName, GameText.signed(ins.netXp))
                } else {
                    val levels = pluralStringResource(R.plurals.hero_insight_levels, kotlin.math.abs(ins.levelDelta), GameText.signed(ins.levelDelta.toLong()))
                    stringResource(R.string.hero_insight_head, statName, levels, GameText.signed(ins.netXp))
                }
                Text(head, style = t.h3, color = statColor)
                ins.topSourceName?.let { src ->
                    val extra = ins.topSourceStreak?.takeIf { it > 1 }?.let { " · " + stringResource(R.string.hero_insight_streak, it.toInt()) }.orEmpty()
                    Text(stringResource(R.string.hero_insight_source, src, ins.topSourceCount) + extra, style = t.bodySmall, color = c.textMuted)
                }
            }
        }
    }
}

/** One grouped list (iOS-style) instead of a row of buttons. */
@Composable
private fun ButtonsSection(onOpenLog: () -> Unit, onOpenAchievements: () -> Unit, onOpenRoadmap: () -> Unit) {
    LrCardColumn(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(vertical = LrSpacing.s4), spacing = 0.dp) {
        LrListRow(stringResource(R.string.hero_achievements), leading = LrIcon.Star, onClick = onOpenAchievements)
        LrListRow(stringResource(R.string.hero_roadmap_open), leading = LrIcon.Flag, onClick = onOpenRoadmap)
        LrListRow(stringResource(R.string.hero_economy_log), leading = LrIcon.Info, onClick = onOpenLog)
    }
}

/** Equipped set (spec §4.4): every wardrobe slot with its item, or "empty". */
@Composable
private fun EquippedSection(equipped: Map<WardrobeSlot, app.liferpg.core.data.wardrobe.WardrobeItem>?, onOpenWardrobe: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    Section(stringResource(R.string.hero_equipped)) {
        LrCardColumn(Modifier.fillMaxWidth(), spacing = LrSpacing.s4) {
            WardrobeSlot.entries.forEach { ws ->
                val item = equipped?.get(ws)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(slotName(ws)), style = t.bodySmall, color = c.textMuted, modifier = Modifier.weight(1f))
                    Text(item?.name(lang) ?: stringResource(R.string.wardrobe_empty), style = t.bodySmall, color = if (item != null) c.text else c.textMuted)
                }
            }
        }
        LrPrimaryButton(stringResource(R.string.hero_wardrobe), onOpenWardrobe, Modifier.fillMaxWidth(), icon = LrIcon.Star)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
        LrSectionLabel(title)
        content()
    }
}

/** Short date-time in the app's UI locale (per-app language), not the system one. */
@Composable
internal fun formatTime(millis: Long): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
}

