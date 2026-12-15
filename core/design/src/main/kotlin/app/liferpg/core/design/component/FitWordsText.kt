package app.liferpg.core.design.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified

/**
 * Text that wraps between words but never breaks inside one: if the longest word is wider than
 * the available width (long Ukrainian words at 130 % font scale) the font shrinks just enough,
 * down to [minScale]. Used for tile labels and other fixed-width spots.
 */
@Composable
fun FitWordsText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    minScale: Float = 0.7f,
) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxPx = constraints.maxWidth
        val scale = remember(text, style, maxPx, density) {
            val longest = text.split(' ', '\n').filter { it.isNotEmpty() }
                .maxOfOrNull { measurer.measure(it, style, softWrap = false).size.width } ?: 0
            // 3 % margin: layout rounding can wrap a word that measures as an exact fit.
            val usable = maxPx * 0.97f
            if (longest <= 0 || longest <= usable) 1f else (usable / longest).coerceAtLeast(minScale)
        }
        val scaled = if (scale >= 1f) style else style.copy(
            fontSize = style.fontSize * scale,
            lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else TextUnit.Unspecified,
        )
        Text(text, style = scaled, color = color, textAlign = textAlign)
    }
}
