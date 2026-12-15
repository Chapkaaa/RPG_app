package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import kotlinx.coroutines.delay

/** d / h / min / s split of an elapsed time. */
data class ElapsedParts(val days: Long, val hours: Long, val minutes: Long, val seconds: Long) {
    companion object {
        fun of(millis: Long): ElapsedParts {
            val s = millis.coerceAtLeast(0) / 1000
            return ElapsedParts(s / 86_400, s % 86_400 / 3_600, s % 3_600 / 60, s % 60)
        }
    }
}

/** Units for the readout, localised by the caller ("d", "h", "min", "s" / "д", "год", "хв", "с"). */
data class ElapsedUnits(val d: String, val h: String, val min: String, val s: String)

/**
 * Quit counter (HANDOFF §8.11): "Clean for" label → sunset-gradient readout `0 d 03 h 15 min`
 * → best streak with a gold star → Danger action (the caller adds a confirm step) → hint.
 * Ticks once a minute (or second with [showSeconds]) aligned to the boundary, only while visible.
 * No celebration colours while running. TalkBack reads [accessibilityText].
 */
@Composable
fun QuitCounter(
    label: String,
    sinceMillis: Long,
    now: () -> Long,
    units: ElapsedUnits,
    accessibilityText: (ElapsedParts) -> String,
    bestText: String?,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    showSeconds: Boolean = false,
) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var nowMs by remember { mutableLongStateOf(now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, showSeconds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowMs = now()
                val step = if (showSeconds) 1_000L else 60_000L
                delay(step - (nowMs - sinceMillis).mod(step) + 5)
            }
        }
    }
    val parts = ElapsedParts.of(nowMs - sinceMillis)
    val shape = LrShapes.card
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .padding(horizontal = LrSpacing.s16, vertical = LrSpacing.s24),
        verticalArrangement = Arrangement.spacedBy(LrSpacing.s12),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = t.label, color = c.textMuted)
        val units20 = SpanStyle(fontSize = 20.sp)
        val readout = buildAnnotatedString {
            append(parts.days.toString()); withStyle(units20) { append(" ${units.d} ") }
            append("%02d".format(parts.hours)); withStyle(units20) { append(" ${units.h} ") }
            append("%02d".format(parts.minutes)); withStyle(units20) { append(" ${units.min}") }
            if (showSeconds) { append(" %02d".format(parts.seconds)); withStyle(units20) { append(" ${units.s}") } }
        }
        Text(
            readout,
            style = t.counterXl.copy(brush = c.sunset(androidx.compose.ui.geometry.Size(600f, 120f))),
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { contentDescription = accessibilityText(parts) },
        )
        if (bestText != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
                app.liferpg.core.design.icon.LrIcon(LrIcon.Star, null, tint = c.goldFill, size = 16.dp)
                Text(bestText, style = t.bodySmall, color = c.gold)
            }
        }
        LrDangerButton(actionLabel, onAction, icon = LrIcon.Fail)
        if (hint != null) Text(hint, style = t.bodySmall, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.semantics { })
    }
}
