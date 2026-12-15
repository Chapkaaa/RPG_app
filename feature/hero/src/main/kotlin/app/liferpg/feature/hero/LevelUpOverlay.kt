package app.liferpg.feature.hero

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.liferpg.core.data.game.Celebration
import app.liferpg.core.design.modifier.LrElevation
import app.liferpg.core.design.modifier.lrElevation
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Level-up moment (HANDOFF §8.15): scrim, one `miami` burst over dur-emphasis, level in
 * counter-xl, title in the miami gradient, one confirm haptic. Once per level; fades only under
 * reduce motion. Auto-dismisses after ~2.6 s or on tap.
 */
@Composable
fun LevelUpOverlay(celebration: Celebration, onDone: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val m = LifeRpgTheme.motion
    val haptic = LocalHapticFeedback.current
    val burst = remember(celebration) { Animatable(0f) }
    val alpha = remember(celebration) { Animatable(0f) }
    LaunchedEffect(celebration) {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        launch { alpha.animateTo(1f, tween(m.durStandard)) }
        if (!m.reduced) burst.animateTo(1f, tween(m.durEmphasis * 2, easing = m.emphasized)) else burst.snapTo(1f)
        delay(2_200)
        alpha.animateTo(0f, tween(m.durStandard))
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha.value }
            .background(c.scrim)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDone)
            .semantics { liveRegion = LiveRegionMode.Assertive },
        contentAlignment = Alignment.Center,
    ) {
        if (!m.reduced) {
            Canvas(Modifier.size(320.dp)) {
                val p = burst.value
                val center = Offset(size.width / 2, size.height / 2)
                val brush = c.miami
                for (i in 0 until 16) {
                    val a = (i / 16f) * 2 * Math.PI
                    val inner = size.minDimension * (0.18f + 0.10f * p)
                    val outer = size.minDimension * (0.22f + 0.28f * p)
                    drawLine(
                        brush,
                        center + Offset((cos(a) * inner).toFloat(), (sin(a) * inner).toFloat()),
                        center + Offset((cos(a) * outer).toFloat(), (sin(a) * outer).toFloat()),
                        strokeWidth = 3.dp.toPx() * (1f - p * 0.6f),
                        cap = StrokeCap.Square,
                        alpha = 1f - p * 0.7f,
                    )
                }
            }
        }
        // Card behind the text: the scrim alone is too light for legibility in Miami Day.
        Column(
            Modifier
                .lrElevation(LrElevation.Level2, LrShapes.card)
                .clip(LrShapes.card)
                .background(c.surface2)
                .neonBorder(LrShapes.card, 1.dp, c.outline)
                .padding(horizontal = LrSpacing.s32, vertical = LrSpacing.s24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
        ) {
            Text(stringResource(R.string.levelup_title).uppercase(), style = t.label, color = c.text)
            Text(celebration.level.toString(), style = t.counterXl.copy(fontSize = t.counterXl.fontSize * 1.6f, lineHeight = t.counterXl.lineHeight * 1.6f), color = c.text)
            Text(stringResource(GameText.title(celebration.title)).uppercase(), style = t.display.copy(brush = c.miami))
            Text(stringResource(R.string.levelup_dismiss), style = t.bodySmall, color = c.textMuted)
        }
    }
}
