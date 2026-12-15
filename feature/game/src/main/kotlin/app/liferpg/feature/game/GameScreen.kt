package app.liferpg.feature.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.neon.Shadow
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.GameText
import app.liferpg.game.Stat
import app.liferpg.game.WeeklyNoteFacts
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/** Game section: gate before the character exists, then the Dossier (spec § 2.4) and the weekly note (§ 2.5). */
@Composable
fun GameScreen(
    onBack: () -> Unit,
    onCreateCharacter: () -> Unit,
    onOpenHeroSheet: () -> Unit,
    onOpenWardrobe: () -> Unit,
    vm: GameViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val tiers by vm.tiers.collectAsStateWithLifecycle()
    val loot by vm.loot.collectAsStateWithLifecycle()
    LrScaffold(title = stringResource(R.string.game_title), onBack = onBack) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(LrSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            if (ui.loading) return@Column
            if (ui.legend == null) {
                CharacterGate(onCreateCharacter)
            } else {
                ui.comeback?.let { ComebackBanner(ui) }
                NpcLineCard(ui)
                BoardCard(ui, tiers, vm::pickTier, { vm.accept(it) }, { vm.reroll(it) })
                InventoryCard(ui, loot, { vm.openChest() }, vm::dismissLoot, { vm.buy(it) }, { id, st -> vm.use(id, st) }, onOpenWardrobe)
                DistrictsCard(ui)
                Dossier(ui)
                ui.note?.let { WeeklyNoteCard(it) }
            }
            LrSecondaryButton(stringResource(R.string.game_hero_sheet), onOpenHeroSheet, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CharacterGate(onCreate: () -> Unit) {
    LrCardColumn {
        Text(stringResource(R.string.game_gate_title), style = LifeRpgTheme.type.h2, color = LifeRpgTheme.colors.text)
        Text(stringResource(R.string.game_gate_body), style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.textMuted)
        LrPrimaryButton(stringResource(R.string.game_gate_create), onCreate, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ComebackBanner(ui: GameUi) {
    val cb = ui.comeback ?: return
    val r = ui.comebackRewards
    LrCardColumn(borderColor = LifeRpgTheme.colors.secondary) {
        Text(stringResource(R.string.comeback_title), style = LifeRpgTheme.type.bodyStrong, color = LifeRpgTheme.colors.text)
        Text(
            stringResource(R.string.comeback_body, LocalDate.parse(cb.expiresAfterDay).format(DATE), r.rewardHp, -r.rewardStatic, r.rewardXp),
            style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted,
        )
    }
}

/** One NPC line per app open; hidden when no approved text exists for its key (spec § 13.4). */
@Composable
private fun NpcLineCard(ui: GameUi) {
    val line = ui.npc ?: return
    val text = NeonText.npcLine(line.key) ?: return
    val c = LifeRpgTheme.colors
    LrCardColumn(spacing = LrSpacing.s4) {
        Text(stringResource(NeonText.npcName(line.stat)), style = LifeRpgTheme.type.counterTiny, color = c.secondary)
        Text(stringResource(text), style = LifeRpgTheme.type.body, color = c.text)
    }
}

/** Districts = stats: rebuild tier (permanent) and light (current, relative to your own norm), spec § 3.2. */
@Composable
private fun DistrictsCard(ui: GameUi) {
    val c = LifeRpgTheme.colors
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.city_title), style = LifeRpgTheme.type.counterSmall, color = c.secondary)
        ui.districts.forEach { d ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
                Text(stringResource(NeonText.district(d.stat)), style = LifeRpgTheme.type.bodyStrong, color = c.text, modifier = Modifier.width(88.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.city_tier, d.tier), style = LifeRpgTheme.type.counterSmall, color = c.text)
                    val light = d.light
                    Text(
                        if (light == null) stringResource(R.string.city_light_unknown) else stringResource(R.string.city_light, light) + if (d.dim) " · " + stringResource(R.string.city_dim) else "",
                        style = LifeRpgTheme.type.counterSmall, color = if (d.dim) c.danger else c.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun Dossier(ui: GameUi) {
    val legend = ui.legend ?: return
    val c = LifeRpgTheme.colors
    LrCardColumn(spacing = LrSpacing.s8) {
        val title = if (legend.heroName.isBlank()) stringResource(R.string.dossier_title)
        else stringResource(R.string.dossier_title_named, legend.heroName)
        Text(title, style = LifeRpgTheme.type.counterSmall, color = c.secondary)
        DossierRow(stringResource(R.string.dossier_origin), listOf(stringResource(NeonText.origin(legend.origin))))
        DossierRow(stringResource(R.string.dossier_class), listOf(classLabel(legend.homeStat)))
        val shadows = legend.shadows.mapNotNull { Shadow.byId(it) }.map { stringResource(NeonText.shadow(it)) }
        DossierRow(stringResource(R.string.dossier_shadow), shadows.ifEmpty { listOf(stringResource(R.string.dossier_none)) })
        val vowLines = ui.vows.mapIndexed { i, v ->
            val name = if (v.archived) stringResource(R.string.dossier_vow_archived) else v.names.joinToString(", ")
            stringResource(R.string.dossier_vow_line, i + 1, name, v.votes)
        }
        DossierRow(stringResource(R.string.dossier_vows), vowLines.ifEmpty { listOf(stringResource(R.string.dossier_none)) })
        ui.horizonEnd?.let {
            DossierRow(stringResource(R.string.dossier_horizon), listOf(stringResource(R.string.dossier_horizon_value, legend.horizonMonths, it.format(DATE))))
        }
        DossierRow(stringResource(R.string.dossier_static), listOf(stringResource(R.string.dossier_static_value, ui.staticCharge)))
    }
}

@Composable
private fun DossierRow(label: String, lines: List<String>) {
    val c = LifeRpgTheme.colors
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = LifeRpgTheme.type.counterTiny, color = c.textMuted, modifier = Modifier.width(112.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
            lines.forEach { Text(it, style = LifeRpgTheme.type.counterSmall, color = c.text) }
        }
    }
}

/** Class label: "Dojo · DIS"; null = Harmony (the Centre). */
@Composable
internal fun classLabel(stat: Stat?): String =
    if (stat == null) stringResource(R.string.game_pair, stringResource(R.string.class_harmony), stringResource(NeonText.district(null)))
    else stringResource(R.string.game_pair, stringResource(NeonText.district(stat)), stringResource(GameText.statShort(stat)))

@Composable
private fun WeeklyNoteCard(n: WeeklyNoteFacts) {
    val c = LifeRpgTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    LrCardColumn(spacing = LrSpacing.s4) {
        Text(stringResource(R.string.note_title, n.week), style = LifeRpgTheme.type.counterSmall, color = c.secondary)
        if (n.actions == 0) {
            Text(stringResource(R.string.note_empty), style = LifeRpgTheme.type.body, color = c.text)
        } else {
            Text(stringResource(R.string.note_total, n.actions, n.xp), style = LifeRpgTheme.type.body, color = c.text)
            n.bestDay?.let {
                Text(stringResource(R.string.note_best, it.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale), n.bestDayActions), style = LifeRpgTheme.type.body, color = c.text)
            }
            n.weakestStat?.let {
                Text(stringResource(R.string.note_weak, stringResource(NeonText.district(it)), n.weakestStatIdleDays), style = LifeRpgTheme.type.body, color = c.text)
            }
        }
        // Advice line: copy key neon.note.advice (TODO(copy)); not shown until approved.
        Text(stringResource(R.string.note_sign), style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
    }
}
