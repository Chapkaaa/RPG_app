package app.liferpg.core.design.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Charts (HANDOFF §8.13 + dataviz rules): one series per chart, thin marks with 2 dp gaps and
 * rounded data ends on the baseline, recessive gridlines, mono 11 sp axis labels, tap a mark for a
 * tooltip (date in words + value), an accessibility summary for the whole chart.
 */

/** Tooltip line shown above a chart for the tapped mark (text ink, never the series colour). */
@Composable
private fun TooltipLine(text: String?, hint: String) {
    val c = LifeRpgTheme.colors
    Text(
        text ?: hint,
        style = LifeRpgTheme.type.counterTiny,
        color = if (text != null) c.text else c.textMuted,
        modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp),
    )
}

/**
 * Single-series bar chart (e.g. XP per day). [labels] are sparse axis labels (empty = none for that
 * bar); [tooltip] describes bar i in words.
 */
@Composable
fun LrTapBarChart(
    values: List<Long>,
    labels: List<String>,
    tooltip: (Int) -> String,
    accessibilityText: String,
    tapHint: String,
    modifier: Modifier = Modifier,
    color: Color = LifeRpgTheme.colors.primary,
) {
    val c = LifeRpgTheme.colors
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Column(modifier.semantics { contentDescription = accessibilityText }, verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        TooltipLine(selected?.let(tooltip), tapHint)
        Canvas(
            Modifier.fillMaxWidth().height(120.dp).pointerInput(values) {
                detectTapGestures { p ->
                    val n = values.size.coerceAtLeast(1)
                    val i = (p.x / (size.width / n)).toInt().coerceIn(0, n - 1)
                    selected = if (selected == i) null else i
                }
            },
        ) {
            val n = values.size.coerceAtLeast(1)
            val gap = 2.dp.toPx()
            val slot = size.width / n
            val w = (slot - gap).coerceIn(1f, 14.dp.toPx())
            // recessive gridlines at 50 % and 100 %
            for (f in listOf(0.5f, 1f)) drawLine(c.gridline, Offset(0f, size.height * (1 - f)), Offset(size.width, size.height * (1 - f)), 1f)
            drawLine(c.outline, Offset(0f, size.height), Offset(size.width, size.height), 1f)
            values.forEachIndexed { i, v ->
                if (v <= 0) return@forEachIndexed
                val h = (size.height * v / max).coerceAtLeast(2.dp.toPx())
                val x = i * slot + (slot - w) / 2
                val col = if (selected == null || selected == i) color else color.copy(alpha = 0.45f)
                drawRoundRect(col, Offset(x, size.height - h), Size(w, h), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
            }
        }
        // sparse labels: each one spans from its bar to the next labelled bar (left-aligned on its bar)
        Row(Modifier.fillMaxWidth()) {
            val starts = labels.indices.filter { labels[it].isNotEmpty() }
            val lead = starts.firstOrNull() ?: labels.size
            if (lead > 0) Box(Modifier.weight(lead.toFloat()))
            starts.forEachIndexed { k, i ->
                val span = (starts.getOrNull(k + 1) ?: labels.size) - i
                Text(labels[i], style = LifeRpgTheme.type.counterTiny.copy(fontSize = LifeRpgTheme.type.counterTiny.fontSize * 0.92f), color = c.textMuted,
                    modifier = Modifier.weight(span.toFloat()), textAlign = TextAlign.Start, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** One radar axis: label (3-letter stat code), icon, colour (paired with the label), value. */
data class RadarAxis(val label: String, val icon: LrIcon?, val color: Color, val value: Float)

/** Radar of the five stats: one polygon (primary), web gridlines, every axis labelled with icon + code + value. */
@Composable
fun LrRadarChart(axes: List<RadarAxis>, maxValue: Float, valueText: (RadarAxis) -> String, accessibilityText: String, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val n = axes.size
    Box(modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = accessibilityText }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(170.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            fun pt(i: Int, f: Float): Offset {
                val a = -PI / 2 + 2 * PI * i / n
                return Offset(center.x + (r * f * cos(a)).toFloat(), center.y + (r * f * sin(a)).toFloat())
            }
            for (ring in 1..4) {
                val p = Path().apply { for (i in 0 until n) { val o = pt(i, ring / 4f); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; close() }
                drawPath(p, c.gridline, style = Stroke(1f))
            }
            for (i in 0 until n) drawLine(c.gridline, center, pt(i, 1f), 1f)
            val poly = Path().apply {
                axes.forEachIndexed { i, a -> val o = pt(i, (a.value / maxValue).coerceIn(0.02f, 1f)); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
                close()
            }
            drawPath(poly, c.primary.copy(alpha = 0.16f))
            drawPath(poly, c.primary, style = Stroke(2.dp.toPx()))
            axes.forEachIndexed { i, a ->
                val o = pt(i, (a.value / maxValue).coerceIn(0.02f, 1f))
                drawCircle(c.surface, 5.dp.toPx(), o)
                drawCircle(a.color, 4.dp.toPx(), o)
            }
        }
        // axis labels outside the web: icon (stat colour) + code + value in text ink
        val radius = 118f
        axes.forEachIndexed { i, a ->
            val ang = -PI / 2 + 2 * PI * i / n
            val dx = (radius * cos(ang)).toFloat()
            val dy = (radius * sin(ang)).toFloat()
            Row(
                Modifier.align(Alignment.Center).offsetDp(dx, dy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                a.icon?.let { app.liferpg.core.design.icon.LrIcon(it, null, tint = a.color, size = 16.dp) }
                Text("${a.label} ${valueText(a)}", style = t.counterTiny, color = c.text)
            }
        }
    }
}

private fun Modifier.offsetDp(x: Float, y: Float) = this.offset(x.dp, y.dp)

/** Step line (e.g. level history): 2 dp line, 8 dp markers at changes, tap a marker for its tooltip. */
@Composable
fun LrStepChart(
    points: List<Pair<Float, Int>>,
    tooltip: (Int) -> String,
    accessibilityText: String,
    tapHint: String,
    modifier: Modifier = Modifier,
) {
    val c = LifeRpgTheme.colors
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val minY = (points.minOfOrNull { it.second } ?: 1) - 1
    val maxY = (points.maxOfOrNull { it.second } ?: 1).coerceAtLeast(minY + 1)
    Column(modifier.semantics { contentDescription = accessibilityText }, verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        TooltipLine(selected?.let(tooltip), tapHint)
        Canvas(
            Modifier.fillMaxWidth().height(110.dp).pointerInput(points) {
                detectTapGestures { p ->
                    val inset = 8.dp.toPx()
                    val i = points.indices.minByOrNull { kotlin.math.abs(inset + points[it].first * (size.width - 2 * inset) - p.x) }
                    selected = if (selected == i) null else i
                }
            },
        ) {
            fun y(v: Int) = size.height - (v - minY).toFloat() / (maxY - minY) * (size.height - 16.dp.toPx()) - 8.dp.toPx()
            val inset = 8.dp.toPx()
            fun x(f: Float) = inset + f * (size.width - 2 * inset)
            drawLine(c.outline, Offset(0f, size.height), Offset(size.width, size.height), 1f)
            if (points.isEmpty()) return@Canvas
            val path = Path()
            points.forEachIndexed { i, (fx, v) ->
                val px = x(fx)
                if (i == 0) path.moveTo(px, y(v)) else { path.lineTo(px, y(points[i - 1].second)); path.lineTo(px, y(v)) }
            }
            path.lineTo(x(1f), y(points.last().second))
            drawPath(path, c.primary, style = Stroke(2.dp.toPx()))
            points.forEachIndexed { i, (fx, v) ->
                val o = Offset(x(fx), y(v))
                drawCircle(c.surface, 6.dp.toPx(), o)
                drawCircle(if (selected == i) c.secondary else c.primary, 4.dp.toPx(), o)
            }
        }
    }
}
