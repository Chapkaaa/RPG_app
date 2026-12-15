package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.R
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.LrElevation
import app.liferpg.core.design.modifier.lrElevation
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.ChamferShape
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

/** Module screen frame: bg, back icon button + h1 title, content padded by system bars. */
@Composable
fun LrScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val c = LifeRpgTheme.colors
    Column(modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = LrSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                LrIconButton(LrIcon.Back, stringResource(R.string.design_back), onBack, tint = c.text)
                Spacer(Modifier.width(LrSpacing.s4))
            } else {
                Spacer(Modifier.width(LrSpacing.s8))
            }
            Text(
                title,
                style = LifeRpgTheme.type.h1,
                color = c.text,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            actions()
        }
        Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            content(PaddingValues(horizontal = LrSpacing.screen, vertical = LrSpacing.s8))
        }
    }
}

/** Section header: quiet sentence-case label above a group (iOS-style). [color] is kept for callers; unused. */
@Composable
fun LrSectionLabel(text: String, modifier: Modifier = Modifier, @Suppress("UNUSED_PARAMETER") color: Color = LifeRpgTheme.colors.secondary) {
    Text(
        text, style = LifeRpgTheme.type.label, color = LifeRpgTheme.colors.textMuted,
        modifier = modifier.semantics { heading() }.padding(start = LrSpacing.s4, top = LrSpacing.s8),
    )
}

/** Quiet panel: tonal surface, 20 dp corners, no outline (a [borderColor] other than outline draws one). */
@Composable
fun LrCard(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = LrShapes.card,
    borderColor: Color = LifeRpgTheme.colors.outline,
    padding: PaddingValues = PaddingValues(LrSpacing.s16),
    content: @Composable BoxScope.() -> Unit,
) {
    val c = LifeRpgTheme.colors
    Box(
        modifier
            .lrElevation(LrElevation.Level1, shape)
            .clip(shape)
            .background(c.surface)
            .then(if (borderColor != c.outline) Modifier.neonBorder(shape, 1.5.dp, borderColor) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Column variant of [LrCard] for stacked rows. */
@Composable
fun LrCardColumn(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(LrSpacing.s16),
    spacing: androidx.compose.ui.unit.Dp = LrSpacing.s12,
    borderColor: Color = LifeRpgTheme.colors.outline,
    content: @Composable ColumnScope.() -> Unit,
) {
    LrCard(modifier, borderColor = borderColor, padding = padding) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}
