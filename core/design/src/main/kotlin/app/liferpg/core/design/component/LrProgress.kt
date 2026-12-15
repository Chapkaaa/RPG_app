package app.liferpg.core.design.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.LrStat
import app.liferpg.core.design.theme.stat

@Composable
private fun animatedProgress(target: Float): Float {
    val m = LifeRpgTheme.motion
    val v by animateFloatAsState(target.coerceIn(0f, 1f), tween(m.standardOrZero(), easing = m.standard), label = "progress")
    return v
}

/**
 * Base bar: track `surface-3`, ends cut 4 dp (top-right + bottom-left), fill brush, optional
 * segment ticks (2 dp gaps in `bg`) every 1/[ticks].
 */
@Composable
fun LrBar(
    progress: Float,
    fill: (Size) -> Brush,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
    ticks: Int = 0,
) {
    val c = LifeRpgTheme.colors
    val p = animatedProgress(progress)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(LrShapes.bar)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) },
    ) {
        drawRect(c.surface3)
        if (p > 0f) drawRect(fill(size), size = Size(size.width * p, size.height))
        if (ticks > 1) {
            val gap = 2.dp.toPx()
            for (i in 1 until ticks) {
                val x = size.width * i / ticks
                drawRect(c.bg, Offset(x - gap / 2, 0f), Size(gap, size.height))
            }
        }
    }
}

/** XP bar: sunset fill, segmented ticks every 10 %. */
@Composable
fun LrXpBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val c = LifeRpgTheme.colors
    LrBar(progress, { c.sunset(it) }, modifier, height, ticks = 10)
}

/** HP bar: colour by the HP rule (>70 success, 30–70 warning, <30 danger). Show the number beside it. */
@Composable
fun LrHpBar(hp: Int, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val color = LifeRpgTheme.colors.hp(hp)
    LrBar(hp / 100f, { SolidColor(color) }, modifier, height)
}

/** Stat bar row: icon + 3-letter label (never colour alone) + bar + mono value. */
@Composable
fun LrStatBar(
    stat: LrStat,
    label: String,
    progress: Float,
    valueText: String,
    modifier: Modifier = Modifier,
    accessibilityText: String? = null,
) {
    val c = LifeRpgTheme.colors
    val color = c.stat(stat)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (accessibilityText != null) Modifier.clearAndSetSemantics { contentDescription = accessibilityText } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8),
    ) {
        Row(Modifier.widthIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
            app.liferpg.core.design.icon.LrIcon(LrIcon.forStat(stat), null, tint = color, size = 18.dp)
            Text(label, style = LifeRpgTheme.type.label, color = color)
        }
        LrBar(progress, { SolidColor(color) }, Modifier.weight(1f), height = 6.dp)
        Text(valueText, style = LifeRpgTheme.type.counterTiny, color = c.text, modifier = Modifier.widthIn(min = 40.dp))
    }
}

/** Budget ring 72/56 dp: success under budget, warning near limit; value text in mono. */
@Composable
fun LrProgressRing(
    progress: Float,
    centerText: String,
    modifier: Modifier = Modifier,
    color: Color = LifeRpgTheme.colors.success,
    outer: Dp = 72.dp,
    inner: Dp = 56.dp,
) {
    val c = LifeRpgTheme.colors
    val p = animatedProgress(progress)
    Box(modifier.size(outer), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(outer)) {
            val stroke = (outer - inner).toPx() / 2f
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(c.surface3, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
        }
        Text(centerText, style = LifeRpgTheme.type.counterTiny, color = c.text)
    }
}

/** Streak flame: accent flame (32 dp) + mono count. */
@Composable
fun LrStreakFlame(days: Int, caption: String?, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
            app.liferpg.core.design.icon.LrIcon(LrIcon.Habits, null, tint = c.accent, size = 32.dp)
            Text(days.toString(), style = LifeRpgTheme.type.counter, color = c.accent)
        }
        if (caption != null) Text(caption, style = LifeRpgTheme.type.label, color = c.textMuted)
    }
}
