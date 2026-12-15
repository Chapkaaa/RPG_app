package app.liferpg.feature.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.neon.CharacterScan
import app.liferpg.core.data.neon.Shadow
import app.liferpg.core.design.component.LrCard
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSearchField
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrXpBar
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.GameText
import app.liferpg.game.Address
import app.liferpg.game.Origin
import app.liferpg.game.Stat
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Character creation, seven steps (spec § 2.2). The game creates nothing in the tools by itself. */
@Composable
fun CharacterCreationScreen(
    onClose: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenWardrobe: () -> Unit,
    vm: CharacterCreationViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(ui.signed) { if (ui.signed) onClose() }
    // Back from the habits screen after "create a habit": pick up the new habit.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (ui.scan != null) vm.rescan() }
    val back = { if (!vm.back()) onClose() }
    BackHandler(onBack = back)
    val total = CreationStep.entries.size
    LrScaffold(title = stringResource(R.string.cc_title), onBack = back) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(LrSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            Text(
                stringResource(R.string.cc_step, ui.step.ordinal + 1, total),
                style = LifeRpgTheme.type.counterTiny, color = LifeRpgTheme.colors.textMuted,
            )
            val scan = ui.scan
            val draft = ui.draft
            if (scan == null || draft == null) {
                Text(stringResource(R.string.boot_scanning), style = LifeRpgTheme.type.counterSmall, color = LifeRpgTheme.colors.textMuted)
                return@Column
            }
            when (ui.step) {
                CreationStep.BOOT -> BootLog(scan)
                CreationStep.ORIGIN -> OriginStep(scan, draft.origin, vm::setOrigin, vm::quickStart)
                CreationStep.LOOK -> LookStep(draft.heroName, draft.address, vm::setName, vm::setAddress, onOpenWardrobe)
                CreationStep.CLASS -> ClassStep(scan, draft.homeStat, vm::setClass)
                CreationStep.SHADOW -> ShadowStep(scan, draft.shadows, ui.cfg.shadowsMax, vm::toggleShadow)
                CreationStep.VOWS -> VowsStep(ui, scan, vm, onOpenHabits)
                CreationStep.HORIZON -> HorizonStep(ui, vm::setHorizon, vm::sign)
            }
            if (ui.step != CreationStep.HORIZON) {
                LrPrimaryButton(stringResource(R.string.cc_next), vm::next, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun BootLog(scan: CharacterScan) {
    val c = LifeRpgTheme.colors
    val lines = buildList {
        add(stringResource(R.string.boot_no_profile))
        add(stringResource(R.string.boot_scanning))
        if (scan.isNewUser) {
            add(stringResource(R.string.boot_empty))
        } else {
            add(stringResource(R.string.boot_days, scan.daysOfHistory))
            add(stringResource(R.string.boot_habits, scan.activeHabits))
            add(stringResource(R.string.boot_tasks, scan.tasksDone))
            add(stringResource(R.string.boot_notes, scan.notes))
            add(stringResource(R.string.boot_streak, scan.longestStreak))
            scan.strongestStat?.let { add(stringResource(R.string.boot_strongest, stringResource(GameText.statShort(it)))) }
        }
    }
    LrCardColumn(spacing = LrSpacing.s4) {
        lines.forEach { Text(it, style = LifeRpgTheme.type.counterSmall, color = c.text) }
    }
}

@Composable
private fun OriginStep(scan: CharacterScan, selected: Origin, onSelect: (Origin) -> Unit, onQuickStart: () -> Unit) {
    LrSectionLabel(stringResource(R.string.dossier_origin))
    Origin.entries.forEach { o ->
        val rec = o == scan.recommendedOrigin
        LrListRow(
            title = stringResource(NeonText.origin(o)),
            subtitle = stringResource(NeonText.originFor(o)) + if (rec) stringResource(R.string.cc_recommended_suffix) else "",
            selected = o == selected,
            onClick = { onSelect(o) },
        )
    }
    LrCardColumn {
        Text(stringResource(R.string.cc_quick_start_hint), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
        LrSecondaryButton(stringResource(R.string.cc_quick_start), onQuickStart, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LookStep(name: String, address: Address, onName: (String) -> Unit, onAddress: (Address) -> Unit, onOpenWardrobe: () -> Unit) {
    LrSectionLabel(stringResource(R.string.cc_look_title))
    LrTextField(name, onName, Modifier.fillMaxWidth(), label = stringResource(R.string.cc_name))
    LrSectionLabel(stringResource(R.string.cc_address))
    LrSegmentedControl(
        options = Address.entries.map { it to stringResource(NeonText.address(it)) },
        selected = address,
        onSelect = onAddress,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.cc_look_hint), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
    LrTertiaryButton(stringResource(R.string.cc_wardrobe), onOpenWardrobe)
}

@Composable
private fun ClassStep(scan: CharacterScan, selected: Stat?, onSelect: (Stat?) -> Unit) {
    LrSectionLabel(stringResource(R.string.dossier_class))
    scan.strongestStat?.let {
        Text(
            stringResource(R.string.cc_class_hint, stringResource(GameText.statShort(it)), classLabel(scan.recommendedClass)),
            style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted,
        )
    }
    val options: List<Stat?> = Stat.entries + listOf(null)
    options.forEach { s ->
        LrListRow(
            title = classLabel(s),
            subtitle = (if (s != null) stringResource(GameText.stat(s)) else stringResource(R.string.cc_class_harmony_for)) +
                if (s == scan.recommendedClass) stringResource(R.string.cc_recommended_suffix) else "",
            selected = s == selected,
            onClick = { onSelect(s) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShadowStep(scan: CharacterScan, selected: List<String>, max: Int, onToggle: (String) -> Unit) {
    LrSectionLabel(stringResource(R.string.dossier_shadow))
    Text(stringResource(R.string.cc_shadow_hint, max), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
    val suggested = scan.suggestedShadows.toSet()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Shadow.entries.forEach { sh ->
            LrFilterChip(
                text = stringResource(NeonText.shadow(sh)),
                selected = sh.id in selected,
                onSelectedChange = { onToggle(sh.id) },
                dotColor = if (sh in suggested) LifeRpgTheme.colors.secondary else null,
            )
        }
    }
    if (suggested.isNotEmpty()) {
        Text(stringResource(R.string.cc_shadow_suggested), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
    }
}

@Composable
private fun VowsStep(ui: CreationUi, scan: CharacterScan, vm: CharacterCreationViewModel, onOpenHabits: () -> Unit) {
    val draft = ui.draft ?: return
    LrSectionLabel(stringResource(R.string.dossier_vows))
    Text(stringResource(R.string.cc_vows_hint), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
    LrSegmentedControl(
        options = draft.vows.indices.map { it to stringResource(R.string.cc_vow_slot, it + 1, draft.vows[it].size) },
        selected = ui.vowSlot,
        onSelect = vm::selectVowSlot,
        modifier = Modifier.fillMaxWidth(),
    )
    LrSearchField(ui.query, vm::setQuery, stringResource(R.string.cc_vow_search), Modifier.fillMaxWidth())
    val q = ui.query.trim().lowercase()
    val list = if (q.isEmpty()) scan.vowCandidates else scan.allHabits.filter { q in it.habit.name.lowercase() }
    val owner = draft.vows.flatMapIndexed { i, ids -> ids.map { it to i } }.toMap()
    if (list.isEmpty()) {
        Text(stringResource(R.string.cc_vows_empty), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
    }
    list.forEach { cand ->
        val slot = owner[cand.habit.id]
        val done = stringResource(R.string.cc_vow_done, ui.cfg.vowWindowDays, cand.doneInWindow)
        LrListRow(
            title = cand.habit.name,
            subtitle = if (slot != null) stringResource(R.string.cc_vow_in_slot, done, slot + 1) else done,
            selected = slot == ui.vowSlot,
            onClick = { vm.toggleVowHabit(cand.habit.id) },
        )
    }
    // Tiny habit for a newcomer: only on tap, the game never creates anything itself (spec § 1.2 p.1).
    LrCardColumn {
        Text(stringResource(R.string.cc_vow_create_hint), style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted)
        LrSecondaryButton(stringResource(R.string.cc_vow_create), onOpenHabits, Modifier.fillMaxWidth())
    }
}

@Composable
private fun HorizonStep(ui: CreationUi, onHorizon: (Int) -> Unit, onSign: () -> Unit) {
    val draft = ui.draft ?: return
    val c = LifeRpgTheme.colors
    LrSectionLabel(stringResource(R.string.dossier_horizon))
    LrSegmentedControl(
        options = ui.cfg.horizonMonths.map { it to stringResource(R.string.cc_horizon_months, it) },
        selected = draft.horizonMonths,
        onSelect = onHorizon,
        modifier = Modifier.fillMaxWidth(),
    )
    LrCardColumn(spacing = LrSpacing.s8) {
        SummaryRow(stringResource(R.string.dossier_origin), stringResource(NeonText.origin(draft.origin)))
        SummaryRow(stringResource(R.string.dossier_class), classLabel(draft.homeStat))
        val shadows = draft.shadows.mapNotNull { Shadow.byId(it) }.map { stringResource(NeonText.shadow(it)) }
        SummaryRow(stringResource(R.string.dossier_shadow), shadows.joinToString(", ").ifEmpty { stringResource(R.string.dossier_none) })
        SummaryRow(stringResource(R.string.dossier_vows), draft.vows.count { it.isNotEmpty() }.toString())
    }
    HoldToSign(ui.cfg.holdToSignMillis, enabled = !ui.signing, onSign = onSign)
    Text(stringResource(R.string.cc_sign_hint), style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = LifeRpgTheme.type.counterTiny, color = LifeRpgTheme.colors.textMuted)
        Text(value, style = LifeRpgTheme.type.counterSmall, color = LifeRpgTheme.colors.text)
    }
}

/** Hold for [millis] to sign; accessibility services get a plain click action. */
@Composable
private fun HoldToSign(millis: Long, enabled: Boolean, onSign: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.cc_hold)
    val a11y = stringResource(R.string.cc_sign_a11y)
    LrCard(
        Modifier
            .fillMaxWidth()
            .semantics {
                role = Role.Button
                onClick(label = a11y) { if (enabled) onSign(); enabled }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = {
                    val job: Job = scope.launch {
                        progress.animateTo(1f, tween(millis.toInt(), easing = LinearEasing))
                        onSign()
                    }
                    val released = tryAwaitRelease()
                    if (progress.value < 1f || !released) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f) }
                    }
                })
            },
        borderColor = LifeRpgTheme.colors.secondary,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            Text(label, style = LifeRpgTheme.type.bodyStrong, color = LifeRpgTheme.colors.text)
            LrXpBar(progress.value, Modifier.fillMaxWidth())
        }
    }
}
