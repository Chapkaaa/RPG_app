package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColorKeys
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named

/** A tag as the UI needs it (keeps core:design free of data classes). */
data class TagUi(val id: String, val name: String, val colorKey: String)

/** Round colour swatches for token colour keys; 48 dp targets, check on the selected one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LrColorPicker(selected: String, onSelect: (String) -> Unit, describe: @Composable (String) -> String, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        LrColorKeys.Choices.forEach { key ->
            val isSel = key == selected
            val desc = describe(key)
            Box(
                Modifier
                    .size(LrSpacing.touchMin)
                    .selectable(isSel, role = Role.RadioButton) { onSelect(key) }
                    .semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(c.named(key))
                        .then(if (isSel) Modifier.border(2.dp, c.focusRing, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSel) app.liferpg.core.design.icon.LrIcon(LrIcon.Check, null, tint = c.onPrimary, size = 16.dp)
                }
            }
        }
    }
}

/** Grid of line icons (48 dp each); selected = secondary border on surface-3. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LrIconPicker(icons: List<LrIcon>, selected: LrIcon, onSelect: (LrIcon) -> Unit, tint: androidx.compose.ui.graphics.Color, describe: @Composable (LrIcon) -> String, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4), verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        icons.forEach { icon ->
            val isSel = icon == selected
            val desc = describe(icon)
            Box(
                Modifier
                    .size(LrSpacing.touchMin)
                    .clip(LrShapes.iconButton)
                    .background(if (isSel) c.surface3 else c.surface2)
                    .then(if (isSel) Modifier.neonBorder(LrShapes.iconButton, 2.dp, c.secondary) else Modifier)
                    .selectable(isSel, role = Role.RadioButton) { onSelect(icon) }
                    .semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) { app.liferpg.core.design.icon.LrIcon(icon, null, tint = tint) }
        }
    }
}

/**
 * Multi-select of shared tags + inline "new tag" (name + colour). Chips wrap; long Ukrainian
 * tag names may take two lines.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LrTagSelector(
    tags: List<TagUi>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onCreate: (name: String, colorKey: String) -> Unit,
    newTagLabel: String,
    tagNameLabel: String,
    addLabel: String,
    describeColor: @Composable (String) -> String,
    modifier: Modifier = Modifier,
) {
    val c = LifeRpgTheme.colors
    var adding by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf("secondary") }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            tags.forEach { t -> LrFilterChip(t.name, t.id in selected, { onToggle(t.id) }, dotColor = c.named(t.colorKey)) }
            LrFilterChip("+ $newTagLabel", adding, { adding = it })
        }
        if (adding) {
            LrTextField(name, { name = it }, label = tagNameLabel)
            LrColorPicker(color, { color = it }, describeColor)
            Row { LrSecondaryButton(addLabel, { if (name.isNotBlank()) { onCreate(name, color); name = ""; adding = false } }, enabled = name.isNotBlank()) }
        }
    }
}
