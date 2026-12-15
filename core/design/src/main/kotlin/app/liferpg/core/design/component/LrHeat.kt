package app.liferpg.core.design.component

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColors
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

/** Day state for heat strips / maps. Not colour alone: missed/failed carry a danger underline. */
enum class HeatState { DONE, SKIPPED, FAILED, MISSED, OPEN, OFF }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.cell(c: LrColors, s: HeatState, topLeft: Offset, size: Size) {
    val outline = LrShapes.heatCell.createOutline(size, layoutDirection, this)
    translate(topLeft.x, topLeft.y) {
        when (s) {
            HeatState.DONE -> drawOutline(outline, c.primary)
            HeatState.SKIPPED -> drawOutline(outline, c.primary.copy(alpha = 0.4f))
            HeatState.OPEN -> drawOutline(outline, c.surface3, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            HeatState.OFF -> drawOutline(outline, c.surface3.copy(alpha = 0.5f))
            HeatState.FAILED, HeatState.MISSED -> {
                drawOutline(outline, c.surface3)
                val h = 2.dp.toPx()
                drawRect(c.danger, Offset(0f, size.height - h), Size(size.width, h))
            }
        }
    }
}

/** 7-day strip for habit rows (HANDOFF §8.7): cells 10 × 18 dp, 3 dp gap, oldest first. */
@Composable
fun LrHeatStrip(states: List<HeatState>, accessibilityText: String, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    Canvas(modifier.size(width = (10 * states.size + 3 * (states.size - 1)).dp, height = 18.dp).clearAndSetSemantics { contentDescription = accessibilityText }) {
        val w = 10.dp.toPx(); val gap = 3.dp.toPx()
        states.forEachIndexed { i, s -> cell(c, s, Offset(i * (w + gap), 0f), Size(w, size.height)) }
    }
}

/**
 * Calendar heatmap (HANDOFF §8.13): square cells, 3 dp gap, 14 per row; rows of two weeks, oldest
 * first. With [tooltip], tapping a cell shows its line (date + state) above the grid and rings the cell.
 */
@Composable
fun LrHeatmap(
    states: List<HeatState>,
    accessibilityText: String,
    modifier: Modifier = Modifier,
    perRow: Int = 14,
    tooltip: ((Int) -> String)? = null,
    tapHint: String? = null,
) {
    val c = LifeRpgTheme.colors
    val rows = (states.size + perRow - 1) / perRow
    var selected by remember(states) { mutableStateOf<Int?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        if (tooltip != null) {
            Text(
                selected?.let(tooltip) ?: tapHint.orEmpty(),
                style = LifeRpgTheme.type.counterTiny,
                color = if (selected != null) c.text else c.textMuted,
                modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp),
            )
        }
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(perRow.toFloat() / rows.coerceAtLeast(1))
                .clearAndSetSemantics { contentDescription = accessibilityText }
                .then(
                    if (tooltip == null) Modifier else Modifier.pointerInput(states) {
                        detectTapGestures { p ->
                            val gap = 3.dp.toPx()
                            val side = (size.width - gap * (perRow - 1)) / perRow
                            val col = (p.x / (side + gap)).toInt().coerceIn(0, perRow - 1)
                            val r = (p.y / (side + gap)).toInt().coerceIn(0, rows - 1)
                            val i = (r * perRow + col).takeIf { it < states.size }
                            selected = if (selected == i) null else i
                        }
                    },
                ),
        ) {
            val gap = 3.dp.toPx()
            val side = (size.width - gap * (perRow - 1)) / perRow
            states.forEachIndexed { i, s ->
                val r = i / perRow; val col = i % perRow
                val o = Offset(col * (side + gap), r * (side + gap))
                cell(c, s, o, Size(side, side))
                if (i == selected) drawRoundRect(c.text, o, Size(side, side), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
    }
}

/** Legend row for the heatmap: label per state (done / rest day / missed / open). */
@Composable
fun LrHeatLegend(items: List<Pair<HeatState, String>>, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (s, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
                Canvas(Modifier.size(12.dp)) { cell(c, s, Offset.Zero, size) }
                Text(label, style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
            }
        }
    }
}

/** Simple bar chart (HANDOFF §8.13): one hue, value labels in mono, an accessibility summary. */
@Composable
fun LrBarChart(values: List<Float>, labels: List<String>, accessibilityText: String, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    val max = values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    Column(modifier.clearAndSetSemantics { contentDescription = accessibilityText }, verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        Canvas(Modifier.fillMaxWidth().height(100.dp)) {
            val n = values.size.coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val w = minOf((size.width - gap * (n - 1)) / n, 32.dp.toPx()) // thin bars even for one or two values
            // gridlines
            for (g in 1..3) {
                val y = size.height * g / 4f
                drawLine(c.gridline, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            values.forEachIndexed { i, v ->
                val h = size.height * (v / max)
                drawRect(c.primary, Offset(i * (w + gap), size.height - h), Size(w, h))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEach { Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { Text(it, style = LifeRpgTheme.type.counterTiny, color = c.textMuted, maxLines = 1) } }
        }
    }
}
