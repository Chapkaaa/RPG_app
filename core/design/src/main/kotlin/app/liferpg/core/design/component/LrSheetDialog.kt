package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.LrElevation
import app.liferpg.core.design.modifier.lrElevation
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

/** Bottom sheet: surface-2, top-left cut 14, outline grab handle 40×4, h2 title, scrim behind. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LrBottomSheet(
    onDismiss: () -> Unit,
    title: String?,
    modifier: Modifier = Modifier,
    trailingTitle: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LifeRpgTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = LrShapes.sheet,
        containerColor = c.surface2,
        contentColor = c.text,
        scrimColor = c.scrim,
        dragHandle = {
            Box(Modifier.padding(vertical = LrSpacing.s12).size(40.dp, 4.dp).background(c.outline))
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = LrSpacing.s16).padding(bottom = LrSpacing.s16).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s12),
        ) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = LifeRpgTheme.type.h2, color = c.text, modifier = Modifier.weight(1f).semantics { heading() })
                    trailingTitle()
                }
            }
            content()
        }
    }
}

/**
 * Dialog: surface-2 on scrim, top-left cut 14, 16 dp margin. [destructive] adds the danger border
 * and disables dismiss by back / outside tap (explicit button only).
 */
@Composable
fun LrDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    icon: LrIcon? = null,
) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.sheet
    Dialog(
        onDismissRequest = { if (!destructive) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !destructive, dismissOnClickOutside = !destructive),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .lrElevation(LrElevation.Level2, shape)
                .clip(shape)
                .background(c.surface2)
                .then(if (destructive) Modifier.neonBorder(shape, 1.dp, c.danger) else Modifier)
                .padding(LrSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                if (icon != null) app.liferpg.core.design.icon.LrIcon(icon, null, tint = if (destructive) c.danger else c.secondary)
                Text(title, style = LifeRpgTheme.type.h2, color = c.text, modifier = Modifier.semantics { heading() })
            }
            Text(body, style = LifeRpgTheme.type.body, color = c.textMuted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8, Alignment.End)) {
                LrSecondaryButton(dismissText, onDismiss)
                if (destructive) LrDangerButton(confirmText, onConfirm) else LrPrimaryButton(confirmText, onConfirm)
            }
        }
    }
}
