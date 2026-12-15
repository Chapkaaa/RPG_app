package app.liferpg.core.design.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.R
import app.liferpg.core.design.component.HeroStage
import app.liferpg.core.design.component.HeroStageState
import app.liferpg.core.design.component.HubTile
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrCheckbox
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFab
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrHpBar
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrProgressRing
import app.liferpg.core.design.component.LrRarity
import app.liferpg.core.design.component.LrRarityChip
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSearchField
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrStatBar
import app.liferpg.core.design.component.LrStreakFlame
import app.liferpg.core.design.component.LrTagChip
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.component.LrToggle
import app.liferpg.core.design.component.LrXpBar
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColors
import app.liferpg.core.design.theme.LrModule
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.LrStat

private const val CYR = "Ґанок їжака є і — ЗАВДАННЯ"
private const val LAT = "Level 12 Operative"

/** Hidden QA screen (Settings → About ×7): every token and component in the current theme. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignGallery(onBack: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var showDialog by rememberSaveable { mutableStateOf(false) }
    LrScaffold(title = stringResource(R.string.gallery_title), onBack = onBack) { pad ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(pad),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s24),
        ) {
            Text(
                stringResource(R.string.gallery_motion, LifeRpgTheme.motion.reduced, LifeRpgTheme.motion.powerSave),
                style = t.bodySmall, color = c.textMuted,
            )
            Section(stringResource(R.string.gallery_colors)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    swatches(c).forEach { (name, color) -> Swatch(name, color) }
                }
            }
            Section(stringResource(R.string.gallery_gradients)) {
                listOf<Pair<String, (androidx.compose.ui.graphics.drawscope.DrawScope) -> Unit>>(
                    "sunset" to { d -> d.drawRect(c.sunset(d.size)) },
                    "neon-night" to { d -> d.drawRect(c.neonNight(d.size)) },
                    "miami" to { d -> d.drawRect(c.miami) },
                    "horizon" to { d -> d.drawRect(c.horizon) },
                ).forEach { (name, draw) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
                        Box(Modifier.size(120.dp, 32.dp).drawBehind { draw(this) })
                        Text(name, style = t.counterTiny, color = c.textMuted)
                    }
                }
            }
            Section(stringResource(R.string.gallery_type)) {
                Text(LAT, style = t.display.copy(fontFamily = app.liferpg.core.design.theme.ChakraPetch), color = c.text)
                Text(CYR, style = t.display.copy(fontFamily = app.liferpg.core.design.theme.Exo2), color = c.text)
                Text("h1 · $LAT", style = t.h1, color = c.text)
                Text("h2 · $CYR", style = t.h2, color = c.text)
                Text("h3 · $LAT", style = t.h3, color = c.text)
                Text("label · $CYR", style = t.label, color = c.text)
                Text("body · Звичка виконана: сьогодні вже 14 днів поспіль. Ґ ї є і.", style = t.body, color = c.text)
                Text("body-small · Last done 2 h ago · ґ ї є і", style = t.bodySmall, color = c.textMuted)
                Text("14 d 03 h 15 min", style = t.counterXl, color = c.text)
                Text("1 240 XP · ₴ 4 200,00 · ґїєі", style = t.counter, color = c.text)
            }
            Section(stringResource(R.string.gallery_icons)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12), verticalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
                    LrIcon.entries.forEach { app.liferpg.core.design.icon.LrIcon(it, it.name, tint = c.text) }
                }
            }
            Section(stringResource(R.string.gallery_buttons)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrPrimaryButton("Complete", {}, glowing = true)
                    LrPrimaryButton("Complete", {}, enabled = false)
                    LrSecondaryButton("Details", {})
                    LrTertiaryButton("Skip", {})
                    LrDangerButton("Relapse", {}, icon = LrIcon.Close)
                    LrSecondaryButton("Гардероб", {})
                    LrFab(LrIcon.Plus, "Add", {})
                    LrIconButton(LrIcon.Search, "Search", {})
                    LrIconButton(LrIcon.Settings, "Settings", {})
                }
            }
            Section(stringResource(R.string.gallery_progress)) {
                LrXpBar(0.62f)
                LrHpBar(86); LrHpBar(52); LrHpBar(18)
                LrStat.entries.forEachIndexed { i, s -> LrStatBar(s, s.name, 0.4f + i * 0.1f, "${40 + i * 10}") }
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s16), verticalAlignment = Alignment.CenterVertically) {
                    LrProgressRing(0.68f, "68%")
                    LrProgressRing(0.92f, "92%", color = c.warning)
                    LrStreakFlame(14, "day streak")
                }
            }
            Section(stringResource(R.string.gallery_chips)) {
                var sel by rememberSaveable { mutableStateOf(true) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrTagChip("health", c.statStr)
                    LrTagChip("навчання й розвиток", c.statInt)
                    LrFilterChip("Today", sel, { sel = it })
                    LrRarityChip(LrRarity.COMMON, "Common")
                    LrRarityChip(LrRarity.RARE, "Rare")
                    LrRarityChip(LrRarity.EPIC, "Epic")
                    LrRarityChip(LrRarity.LEGENDARY, "Legendary")
                }
            }
            Section(stringResource(R.string.gallery_controls)) {
                var check by rememberSaveable { mutableStateOf(true) }
                var toggle by rememberSaveable { mutableStateOf(false) }
                var seg by rememberSaveable { mutableIntStateOf(0) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LrCheckbox(check, { check = it }, "Check")
                    LrCheckbox(false, {}, "Disabled", enabled = false)
                    Spacer(Modifier.width(LrSpacing.s16))
                    LrToggle(toggle, { toggle = it }, "Toggle")
                    LrToggle(true, {}, "Disabled toggle", enabled = false)
                }
                LrSegmentedControl(listOf(0 to "List", 1 to "Board", 2 to "Week"), seg, { seg = it })
                LrSegmentedControl(listOf(0 to "Системна", 1 to "Темна", 2 to "Світла"), seg, { seg = it })
            }
            Section(stringResource(R.string.gallery_inputs)) {
                var text by rememberSaveable { mutableStateOf("") }
                LrTextField(text, { text = it }, label = "Habit name", placeholder = "Push-ups", helper = "Shown on the hub")
                LrTextField("", {}, label = "Amount", placeholder = "0,00", error = "Enter an amount")
                LrSearchField(text, { text = it }, placeholder = "Search notes")
            }
            Section(stringResource(R.string.gallery_lists)) {
                LrListRow("Morning run", subtitle = "Strength · daily", leading = LrIcon.Habits, onClick = {})
                LrListRow("Нотатка про звички", subtitle = "2 год тому", leading = LrIcon.Notes, selected = true, onClick = {})
            }
            Section(stringResource(R.string.gallery_feedback)) {
                LrToast("Habit done · +20 XP", LrToastKind.Success)
                LrToast("Transaction deleted", LrToastKind.Info, actionLabel = "Undo", onAction = {})
                LrToast("Could not save the file", LrToastKind.Error)
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrSecondaryButton("Sheet", { showSheet = true })
                    LrDangerButton("Dialog", { showDialog = true }, icon = LrIcon.Close)
                }
            }
            Section(stringResource(R.string.gallery_hub)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrModule.entries.forEachIndexed { i, m ->
                        HubTile(m, m.name, "12 · ґїєі", {}, Modifier.size(104.dp, 120.dp), attention = i == 0, glow = i == 0)
                    }
                }
                HeroStage(
                    HeroStageState(12, "Rising operative", 82, 1240, 1500, "HP", "XP", "LV"),
                    Modifier.fillMaxWidth().height(320.dp),
                ) { phase -> GalleryAvatar { 1f + 0.012f * phase() } }
            }
            Spacer(Modifier.height(LrSpacing.s32))
        }
    }
    if (showSheet) {
        LrBottomSheet(onDismiss = { showSheet = false }, title = "Hero sheet") {
            LrStat.entries.forEach { LrStatBar(it, it.name, 0.5f, "50") }
            Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                LrSecondaryButton("Wardrobe", {}); LrSecondaryButton("Achievements", {})
            }
        }
    }
    if (showDialog) {
        LrDialog(
            title = "Log a relapse?",
            body = "Your counter resets to 0 d 00 h. Best streak is kept. No XP is lost.",
            confirmText = "Confirm", onConfirm = { showDialog = false },
            dismissText = "Cancel", onDismiss = { showDialog = false },
            destructive = true, icon = LrIcon.Close,
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
        LrSectionLabel(title)
        content()
    }
}

@Composable
private fun Swatch(name: String, color: Color) {
    val c = LifeRpgTheme.colors
    Column(Modifier.width(96.dp)) {
        Box(Modifier.fillMaxWidth().height(36.dp).background(color).drawBehind {
            drawRect(c.outline, style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        })
        Text(name, style = LifeRpgTheme.type.counterTiny, color = c.textMuted, maxLines = 1)
    }
}

@Composable
private fun GalleryAvatar(breath: () -> Float) {
    val c = LifeRpgTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(160.dp)
            .graphicsLayer { scaleY = breath(); transformOrigin = TransformOrigin(0.5f, 1f) }
            .background(c.scrim)
            .drawBehind { drawRect(c.textMuted, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) },
    )
}

internal fun swatches(c: LrColors): List<Pair<String, Color>> = listOf(
    "bg" to c.bg, "surface" to c.surface, "surface-2" to c.surface2, "surface-3" to c.surface3,
    "outline" to c.outline, "text" to c.text, "text-muted" to c.textMuted, "text-faint" to c.textFaint,
    "primary" to c.primary, "secondary" to c.secondary, "accent" to c.accent, "gold" to c.gold,
    "gold-fill" to c.goldFill, "success" to c.success, "warning" to c.warning, "danger" to c.danger,
    "violet" to c.violet, "on-primary" to c.onPrimary, "stat-str" to c.statStr, "stat-int" to c.statInt,
    "stat-dis" to c.statDis, "stat-wlt" to c.statWlt, "stat-wil" to c.statWil, "horizon-top" to c.horizonTop,
    "horizon-mid" to c.horizonMid, "horizon-glow" to c.horizonGlow, "gridline" to c.gridline, "scrim" to c.scrim,
    "glow-primary" to c.glowPrimary, "glow-secondary" to c.glowSecondary, "glow-accent" to c.glowAccent,
    "glow-success" to c.glowSuccess, "glow-gold" to c.glowGold, "glow-danger" to c.glowDanger, "focus-ring" to c.focusRing,
)
