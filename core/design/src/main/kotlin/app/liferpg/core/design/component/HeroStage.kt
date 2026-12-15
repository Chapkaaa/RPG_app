package app.liferpg.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColors
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.rememberIdlePhase
import kotlin.math.PI
import kotlin.math.sin

/** Values the stage displays; strings are already localised by the caller. */
data class HeroStageState(
    val level: Int,
    val title: String,
    val hp: Int,
    val xpIntoLevel: Long,
    val xpForNextLevel: Long,
    val hpLabel: String,
    val xpLabel: String,
    val levelLabel: String,
)

/**
 * Hub hero stage (HANDOFF §8.1): horizon sky → perspective grid → vignette → platform rings →
 * avatar → HUD (level badge, HP, XP) → title plate. Rectangular with HUD brackets; the ring pulse
 * is the Hub's single strong glow. Below 220 dp width it switches to a compact HUD.
 * Idle motion ticks at ~10 fps and stops in background / battery saver / reduce motion.
 */
@Composable
fun HeroStage(
    state: HeroStageState,
    modifier: Modifier = Modifier,
    /** Draws the hero in the slot; [phase] is the idle loop position 0..1 (read it in draw scope). */
    avatar: @Composable (phase: () -> Float) -> Unit,
) {
    val c = LifeRpgTheme.colors
    val motion = LifeRpgTheme.motion
    val phase by rememberIdlePhase(periodMs = 4_000, motion = motion, restingPhase = 0.25f)
    BoxWithConstraints(
        modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
            .background(c.horizon)
            .drawBehind { drawStageBackdrop(c) },
    ) {
        val compact = maxWidth < 220.dp
        val ringW: Dp = minOf(188.dp, maxWidth * 0.84f)
        val ringH: Dp = ringW * (44f / 188f)
        val avatarH: Dp = minOf(180.dp, maxHeight * 0.52f)
        val avatarW: Dp = avatarH * (92f / 180f)
        val ringBottom: Dp = if (compact) 44.dp else 52.dp

        // platform rings + pulse (draw only; phase read in draw scope)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = ringBottom)
                .size(ringW, ringH)
                .drawBehind {
                    val pulse = (sin(2 * PI * phase).toFloat() + 1f) / 2f
                    val glowAlpha = 0.35f + 0.65f * pulse
                    drawOval(
                        c.glowSecondary.copy(alpha = c.glowSecondary.alpha * glowAlpha),
                        topLeft = Offset(-6.dp.toPx(), -4.dp.toPx()),
                        size = Size(size.width + 12.dp.toPx(), size.height + 8.dp.toPx()),
                        style = Stroke(8.dp.toPx()),
                    )
                    drawOval(c.secondary, style = Stroke(1.5.dp.toPx()))
                    val iw = size.width * (148f / 188f); val ih = size.height * (32f / 44f)
                    drawOval(
                        c.primary.copy(alpha = 0.8f),
                        topLeft = Offset((size.width - iw) / 2f, (size.height - ih) / 2f),
                        size = Size(iw, ih),
                        style = Stroke(1.5.dp.toPx()),
                    )
                },
        )
        // avatar slot, feet on the ring centre
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = ringBottom + ringH / 2)
                .size(avatarW, avatarH),
            contentAlignment = Alignment.BottomCenter,
        ) {
            avatar { phase }
        }

        if (compact) CompactHud(state, Modifier.align(Alignment.TopCenter)) else FullHud(state, Modifier.align(Alignment.TopCenter))

        // title plate (scrim behind text: nothing else sits on the gradient)
        Text(
            state.title,
            style = LifeRpgTheme.type.label,
            // On the scrim plate: light text in both themes (Miami Day scrim is a dark violet tint).
            color = if (c.isDark) c.text else c.bg,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = LrSpacing.s12, start = LrSpacing.s8, end = LrSpacing.s8)
                .background(c.scrim)
                .padding(horizontal = LrSpacing.s8, vertical = 2.dp),
        )
    }
}

private fun DrawScope.drawStageBackdrop(c: LrColors) {
    val w = size.width; val h = size.height
    // perspective grid in the bottom 46 %
    val horizonY = h * 0.54f
    val gridColor = c.gridline
    val stroke = 1.dp.toPx()
    var y = horizonY
    var step = 6.dp.toPx()
    while (y < h) {
        drawLine(gridColor, Offset(0f, y), Offset(w, y), stroke)
        y += step
        step *= 1.35f
    }
    val vanishing = Offset(w / 2f, horizonY - h * 0.08f)
    val cols = 10
    for (i in -cols..cols) {
        val bottomX = w / 2f + i * 32.dp.toPx()
        // clip line to grid area: start at horizon
        val t = (horizonY - vanishing.y) / (h - vanishing.y)
        val startX = vanishing.x + (bottomX - vanishing.x) * t
        drawLine(gridColor, Offset(startX, horizonY), Offset(bottomX, h), stroke)
    }
    // vignette
    drawRect(
        Brush.radialGradient(
            0.55f to Color.Transparent,
            1f to c.scrim,
            center = Offset(w / 2f, h * 0.55f),
            radius = maxOf(w, h) * 0.75f,
        ),
    )
}

@Composable
private fun FullHud(s: HeroStageState, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = LrSpacing.s12, end = LrSpacing.s12, top = LrSpacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s12),
    ) {
        LevelBadge(s.level)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HudBarRow(LrIcon.Hp, s.hpLabel, "${s.hp} / 100") { LrHpBar(s.hp, height = 6.dp) }
            HudBarRow(LrIcon.Xp, s.xpLabel, "${s.xpIntoLevel} / ${s.xpForNextLevel}") {
                LrXpBar(s.xpIntoLevel.toFloat() / s.xpForNextLevel.coerceAtLeast(1), height = 6.dp)
            }
        }
    }
}

@Composable
private fun CompactHud(s: HeroStageState, modifier: Modifier) {
    val c = LifeRpgTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = LrSpacing.s8, vertical = LrSpacing.s8),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LevelBadge(s.level, size = 40.dp)
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            app.liferpg.core.design.icon.LrIcon(LrIcon.Hp, s.hpLabel, tint = c.hp(s.hp), size = 14.dp)
            LrHpBar(s.hp, Modifier.weight(1f), height = 6.dp)
            Text(s.hp.toString(), style = LifeRpgTheme.type.counterTiny, color = c.text)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            app.liferpg.core.design.icon.LrIcon(LrIcon.Xp, s.xpLabel, tint = c.accent, size = 14.dp)
            LrXpBar(s.xpIntoLevel.toFloat() / s.xpForNextLevel.coerceAtLeast(1), Modifier.weight(1f), height = 6.dp)
        }
    }
}

@Composable
private fun HudBarRow(icon: LrIcon, label: String, value: String, bar: @Composable () -> Unit) {
    val c = LifeRpgTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            app.liferpg.core.design.icon.LrIcon(icon, null, tint = c.text, size = 14.dp)
            Text(label, style = LifeRpgTheme.type.label, color = c.text, modifier = Modifier.weight(1f))
            Text(value, style = LifeRpgTheme.type.counterTiny, color = c.text)
        }
        bar()
    }
}

/** 52 dp level badge: round, 2 dp primary border, mono number. */
@Composable
fun LevelBadge(level: Int, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val c = LifeRpgTheme.colors
    Box(
        modifier
            .size(size)
            .background(c.surface, CircleShape)
            .border(2.dp, c.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(level.toString(), style = LifeRpgTheme.type.counter, color = c.text)
    }
}
