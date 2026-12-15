package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.LrElevation
import app.liferpg.core.design.modifier.lrElevation
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

enum class LrToastKind { Info, Success, Error }

/**
 * Toast / snackbar bar (HANDOFF §8.15): surface-2, top-left cut 14, status icon + text, optional
 * single secondary text action (Undo). Level-up and achievement overlays arrive with the game layer.
 */
@Composable
fun LrToast(
    text: String,
    kind: LrToastKind,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.sheet
    val (icon, border) = when (kind) {
        LrToastKind.Info -> LrIcon.Info to c.outline
        LrToastKind.Success -> LrIcon.Check to c.success
        LrToastKind.Error -> LrIcon.Info to c.danger
    }
    Row(
        modifier
            .fillMaxWidth()
            .lrElevation(LrElevation.Level2, shape)
            .clip(shape)
            .background(c.surface2)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = LrSpacing.s16, vertical = LrSpacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12),
    ) {
        app.liferpg.core.design.icon.LrIcon(icon, null, tint = if (kind == LrToastKind.Info) c.secondary else border)
        Text(text, style = LifeRpgTheme.type.body, color = c.text, modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) LrTertiaryButton(actionLabel, onAction)
    }
}
