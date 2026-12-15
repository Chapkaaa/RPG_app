package app.liferpg.core.design.modifier

import android.os.Build
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrStrokes

/**
 * Outer neon glow in [color] (use a `glow-*` token). API 28+ uses a coloured shadow;
 * older devices skip it (decorative). Never use inside long lazy lists.
 */
fun Modifier.glow(color: Color, shape: Shape, blur: Dp = 16.dp, enabled: Boolean = true): Modifier =
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) this
    else this.shadow(elevation = blur, shape = shape, clip = false, ambientColor = color, spotColor = color)

/** Inner border that follows a chamfered [shape]: clip, then stroke twice the width (outer half clipped). */
fun Modifier.neonBorder(shape: Shape, width: Dp, brush: Brush): Modifier =
    this
        .clip(shape)
        .drawWithContent {
            drawContent()
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(outline, brush, style = Stroke(width.toPx() * 2f))
        }

fun Modifier.neonBorder(shape: Shape, width: Dp, color: Color): Modifier = neonBorder(shape, width, SolidColor(color))

/** HUD corner brackets: an L at top-left and bottom-right, inset 6 dp. Max two ornaments per screen. */
fun Modifier.hudBrackets(color: Color, size: Dp = 14.dp, stroke: Dp = 1.5.dp, inset: Dp = 6.dp): Modifier =
    this.drawWithContent {
        drawContent()
        val s = size.toPx(); val w = stroke.toPx(); val i = inset.toPx()
        // top-left
        drawLine(color, Offset(i, i), Offset(i + s, i), w, StrokeCap.Square)
        drawLine(color, Offset(i, i), Offset(i, i + s), w, StrokeCap.Square)
        // bottom-right
        val r = this.size.width - i; val b = this.size.height - i
        drawLine(color, Offset(r, b), Offset(r - s, b), w, StrokeCap.Square)
        drawLine(color, Offset(r, b), Offset(r, b - s), w, StrokeCap.Square)
    }

/** Solid 2 dp `focus-ring` border while the control has keyboard / accessibility focus. */
fun Modifier.focusRing(interactionSource: InteractionSource, shape: Shape): Modifier = composed {
    val focused by interactionSource.collectIsFocusedAsState()
    if (focused) this.neonBorder(shape, LrStrokes.focus, LifeRpgTheme.colors.focusRing) else this
}

enum class LrElevation { Level1, Level2 }

/**
 * Elevation = glow in dark (none at rest), soft warm drop shadow in light
 * (`elev-1` 0 2 8 #8a3b1a1f, `elev-2` 0 8 24 #8a3b1a2e).
 */
@Composable
fun Modifier.lrElevation(level: LrElevation, shape: Shape): Modifier {
    val c = LifeRpgTheme.colors
    if (c.isDark || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return this
    return when (level) {
        LrElevation.Level1 -> this.shadow(4.dp, shape, clip = false, ambientColor = c.shadow.copy(alpha = 0.12f), spotColor = c.shadow.copy(alpha = 0.12f))
        LrElevation.Level2 -> this.shadow(12.dp, shape, clip = false, ambientColor = c.shadow.copy(alpha = 0.18f), spotColor = c.shadow.copy(alpha = 0.18f))
    }
}
