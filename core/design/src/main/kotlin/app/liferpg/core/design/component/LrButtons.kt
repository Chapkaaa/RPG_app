package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.focusRing
import app.liferpg.core.design.modifier.glow
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

private enum class ButtonKind { Primary, Secondary, Danger }

/** Primary: sunset fill, on-primary label. One per screen region; [glowing] only for the single main action. */
@Composable
fun LrPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: LrIcon? = null,
    enabled: Boolean = true,
    glowing: Boolean = false,
) = LrButton(ButtonKind.Primary, text, onClick, modifier, icon, enabled, glowing)

/** Secondary: 1 dp secondary outline on bg, secondary label. */
@Composable
fun LrSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: LrIcon? = null,
    enabled: Boolean = true,
) = LrButton(ButtonKind.Secondary, text, onClick, modifier, icon, enabled, false)

/** Danger: danger outline + label, always with an icon or explicit word; pair with a confirm step. */
@Composable
fun LrDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: LrIcon? = null,
    enabled: Boolean = true,
) = LrButton(ButtonKind.Danger, text, onClick, modifier, icon, enabled, false)

@Composable
private fun LrButton(
    kind: ButtonKind,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: LrIcon?,
    enabled: Boolean,
    glowing: Boolean,
) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.button
    val press = rememberPressState()
    val content: Color = when {
        !enabled -> c.textFaint
        kind == ButtonKind.Primary -> c.onPrimary
        kind == ButtonKind.Secondary -> c.secondary
        else -> c.danger
    }
    val base = modifier
        .defaultMinSize(minWidth = LrSpacing.touchMin, minHeight = LrSpacing.touchMin)
        .graphicsLayer { scaleX = press.scale; scaleY = press.scale }
        .glow(c.glowPrimary, shape, enabled = enabled && glowing && kind == ButtonKind.Primary && c.isDark)
        .clip(shape)
    val filled = when {
        !enabled -> base.background(c.surface2)
        kind == ButtonKind.Primary -> base.drawBehind {
            drawRect(c.sunset(size))
            if (press.pressed) drawRect(Color.Black.copy(alpha = 0.18f))
        }
        kind == ButtonKind.Secondary -> base.background(if (press.pressed) c.surface3 else c.surface2)
        else -> base.background(if (press.pressed) c.surface3 else c.surface2)
    }
    Row(
        filled
            .focusRing(press.interaction, shape)
            .clickable(press.interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) app.liferpg.core.design.icon.LrIcon(icon, null, tint = content, size = 18.dp)
        Text(text, style = LifeRpgTheme.type.button, color = content, textAlign = TextAlign.Center)
    }
}

/** Tertiary: underlined secondary text only, still a 48 dp target. */
@Composable
fun LrTertiaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LifeRpgTheme.colors
    val press = rememberPressState()
    Box(
        modifier
            .defaultMinSize(minWidth = LrSpacing.touchMin, minHeight = LrSpacing.touchMin)
            .focusRing(press.interaction, LrShapes.button)
            .clickable(press.interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = LifeRpgTheme.type.button.copy(textDecoration = TextDecoration.Underline),
            color = if (enabled) c.secondary else c.textFaint,
        )
    }
}

/** 48 × 48 icon button: surface-2 fill, outline border, bottom-right cut 10. [contentDescription] is required. */
@Composable
fun LrIconButton(
    icon: LrIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LifeRpgTheme.colors.text,
) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.iconButton
    val press = rememberPressState()
    Box(
        modifier
            .size(LrSpacing.touchMin)
            .graphicsLayer { scaleX = press.scale; scaleY = press.scale }
            .clip(shape)
            .background(if (press.pressed) c.surface2 else androidx.compose.ui.graphics.Color.Transparent)
            .focusRing(press.interaction, shape)
            .clickable(press.interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        app.liferpg.core.design.icon.LrIcon(icon, null, tint = if (enabled) tint else c.textFaint)
    }
}

/** 56 × 56 FAB: sunset fill, top-left + bottom-right cut 12, glow-primary in dark. */
@Composable
fun LrFab(icon: LrIcon, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.fab
    val press = rememberPressState()
    Box(
        modifier
            .size(56.dp)
            .graphicsLayer { scaleX = press.scale; scaleY = press.scale }
            .clip(shape)
            .drawBehind {
                drawRect(c.sunset(size))
                if (press.pressed) drawRect(Color.Black.copy(alpha = 0.18f))
            }
            .focusRing(press.interaction, shape)
            .clickable(press.interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        app.liferpg.core.design.icon.LrIcon(icon, null, tint = c.onPrimary)
    }
}
