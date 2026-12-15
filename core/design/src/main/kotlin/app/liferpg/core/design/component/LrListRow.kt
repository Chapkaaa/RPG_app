package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.focusRing
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

/**
 * Generic list row (min 56 dp, padding 8×12, gap 12, top-left + bottom-right cut 10). Flat: no glow.
 * Module rows (habit, task, note, transaction) are built on this in their feature modules.
 */
@Composable
fun LrListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: LrIcon? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {
        if (onClick != null) app.liferpg.core.design.icon.LrIcon(LrIcon.Chevron, null, tint = LifeRpgTheme.colors.textMuted, size = 20.dp)
    },
) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.listRow
    val press = rememberPressState()
    val clickable = if (onClick != null) Modifier
        .focusRing(press.interaction, shape)
        .clickable(press.interaction, indication = null, role = Role.Button, onClick = onClick) else Modifier
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (press.pressed) c.surface3 else c.surface)
            .then(if (selected) Modifier.neonBorder(shape, 1.5.dp, c.secondary) else Modifier)
            .then(clickable)
            .padding(horizontal = LrSpacing.s12, vertical = LrSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12),
    ) {
        if (leading != null) app.liferpg.core.design.icon.LrIcon(leading, null, tint = c.textMuted)
        Column(Modifier.weight(1f)) {
            Text(title, style = LifeRpgTheme.type.body, color = c.text)
            if (subtitle != null) Text(subtitle, style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
        }
        trailing()
    }
}
