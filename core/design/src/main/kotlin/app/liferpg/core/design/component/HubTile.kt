package app.liferpg.core.design.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.LrElevation
import app.liferpg.core.design.modifier.focusRing
import app.liferpg.core.design.modifier.lrElevation
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrModule
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.module
import app.liferpg.core.design.theme.moduleFill

/**
 * Hub tile (HANDOFF §8.2): duotone module icon, uppercase label, mono summary.
 * [attention] = "has something to do": border in the module colour; [glow] adds the edge glow
 * (on the Hub at most one tile may glow — the hero ring is the screen's strong glow).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HubTile(
    module: LrModule,
    label: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    attention: Boolean = false,
    glow: Boolean = false,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    contentPadding: Dp = LrSpacing.s12,
    /** Optional 48 dp action in the top-right corner (e.g. quick-add). Needs its own description. */
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val shape = LrShapes.hubTile
    val press = rememberPressState()
    val accent = c.module(module)
    Column(
        modifier
            .heightIn(min = 96.dp)
            .graphicsLayer { scaleX = press.scale; scaleY = press.scale }
            .lrElevation(LrElevation.Level1, shape)
            .clip(shape)
            .background(if (press.pressed) c.surface3 else c.surface)
            .then(if (attention && enabled) Modifier.neonBorder(shape, 1.5.dp, accent) else Modifier)
            .focusRing(press.interaction, shape)
            .combinedClickable(
                interactionSource = press.interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            app.liferpg.core.design.icon.LrIcon(LrIcon.forModule(module), null, tint = if (enabled) c.moduleFill(module) else c.textFaint)
            Spacer(Modifier.weight(1f))
            trailingAction?.invoke()
        }
        Spacer(Modifier.weight(1f))
        FitWordsText(label, t.label, if (enabled) c.text else c.textFaint, Modifier.fillMaxWidth(), minScale = 0.6f)
        FitWordsText(summary, t.counterSmall, if (enabled) c.textMuted else c.textFaint, Modifier.fillMaxWidth(), minScale = 0.6f)
    }
}
