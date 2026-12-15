package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.focusRing
import app.liferpg.core.design.modifier.glow
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

enum class LrRarity { COMMON, RARE, EPIC, LEGENDARY }

@Composable
private fun ChipFrame(
    border: Color,
    borderWidth: androidx.compose.ui.unit.Dp,
    fill: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val shape = LrShapes.chip
    // 32 dp visual chip inside a 48 dp-tall hit area.
    Box(modifier.heightIn(min = LrSpacing.touchMin), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .heightIn(min = 32.dp)
                .clip(shape)
                .background(fill)
                .then(if (borderWidth > 1.dp) Modifier.neonBorder(shape, borderWidth, border) else Modifier)
                .padding(horizontal = LrSpacing.s12, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

/** Tag chip: surface + outline + 8 dp colour dot. Long Ukrainian tags wrap to two lines. */
@Composable
fun LrTagChip(text: String, dotColor: Color?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c = LifeRpgTheme.colors
    val press = rememberPressState()
    val m = if (onClick != null) modifier.focusRing(press.interaction, LrShapes.chip)
        .clickable(press.interaction, indication = null, role = Role.Button, onClick = onClick) else modifier
    ChipFrame(c.outline, 1.dp, if (press.pressed) c.surface3 else c.surface, m) {
        if (dotColor != null) Box(Modifier.size(8.dp).clip(LrShapes.round).background(dotColor))
        Text(text, style = LifeRpgTheme.type.chip, color = c.text, maxLines = 2)
    }
}

/** Filter chip: selected = 1.5 dp secondary border, surface-3, check icon; optional colour dot. */
@Composable
fun LrFilterChip(text: String, selected: Boolean, onSelectedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, dotColor: Color? = null) {
    val c = LifeRpgTheme.colors
    val press = rememberPressState()
    ChipFrame(
        if (selected) c.secondary else c.outline,
        if (selected) 1.5.dp else 1.dp,
        if (selected || press.pressed) c.surface3 else c.surface2,
        modifier
            .focusRing(press.interaction, LrShapes.chip)
            .toggleable(selected, press.interaction, null, role = Role.Checkbox, onValueChange = onSelectedChange),
    ) {
        if (selected) app.liferpg.core.design.icon.LrIcon(LrIcon.Check, null, tint = c.secondary, size = 16.dp)
        if (dotColor != null) Box(Modifier.size(8.dp).clip(LrShapes.round).background(dotColor))
        Text(text, style = LifeRpgTheme.type.chip, color = c.text, maxLines = 2)
    }
}

/** Rarity chip: border in rarity colour + the rarity word; legendary adds glow-gold. */
@Composable
fun LrRarityChip(rarity: LrRarity, word: String, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    val (border, text) = when (rarity) {
        LrRarity.COMMON -> c.textMuted to c.textMuted
        LrRarity.RARE -> c.secondary to c.secondary
        LrRarity.EPIC -> c.violet to c.text
        LrRarity.LEGENDARY -> c.goldFill to c.gold
    }
    ChipFrame(border, 1.dp, c.surface, modifier) {
        Text(word, style = LifeRpgTheme.type.label, color = text)
    }
}
