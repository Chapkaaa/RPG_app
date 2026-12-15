package app.liferpg.core.design.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.glow
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

/** Drag-board role of a finance token at this moment (HANDOFF §8.12). */
enum class LrTokenState {
    Idle,

    /** Picked up (dragging) or selected via the tap path: lift 1.1 + glow-primary. */
    Source,

    /** Valid drop target while something is dragged / selected: pulsing 3 dp secondary ring. */
    Target,

    /** The pointer is over this valid target right now (stronger, steady ring). */
    Hovered,

    /** Not a valid target for the current drag. */
    Dimmed,
}

private val TokenOuter = 76.dp
private val TokenInner = 62.dp
val LrFinanceTokenWidth = 76.dp

/**
 * Finance board token: 76 dp ring (budget progress, or a full ring for accounts / income) around a
 * 62 dp disc with the icon; amount in mono 12/16 and the name in label 11/14 underneath.
 * Gestures are attached by the caller through [circleModifier] (it covers only the disc, which is
 * also the drop-target hit area).
 */
@Composable
fun LrFinanceCircle(
    icon: LrIcon,
    iconTint: Color,
    name: String,
    amount: String,
    amountColor: Color,
    ringProgress: Float,
    ringColor: Color,
    state: LrTokenState,
    contentDescription: String,
    modifier: Modifier = Modifier,
    circleModifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
    val c = LifeRpgTheme.colors
    val m = LifeRpgTheme.motion
    val lift by animateFloatAsState(
        if (state == LrTokenState.Source) 1.1f else 1f,
        tween(if (m.reduced) 0 else m.durEmphasis, easing = m.emphasized), label = "lift",
    )
    val pulse = if (state == LrTokenState.Target && m.idleAllowed) {
        val tr = rememberInfiniteTransition(label = "drop")
        tr.animateFloat(0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "pulse").value
    } else if (state == LrTokenState.Hovered) 1f else 0f
    val alpha = if (state == LrTokenState.Dimmed) 0.45f else 1f
    Column(
        modifier.width(LrFinanceTokenWidth)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { this.contentDescription = contentDescription },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            circleModifier
                .size(TokenOuter)
                .scale(lift)
                .glow(c.glowPrimary, CircleShape, blur = 18.dp, enabled = state == LrTokenState.Source),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(TokenOuter)) {
                val stroke = (TokenOuter - TokenInner).toPx() / 2f
                val inset = stroke / 2f
                val arc = Size(size.width - stroke, size.height - stroke)
                drawArc(c.surface3.copy(alpha = alpha), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                if (ringProgress > 0f) {
                    drawArc(ringColor.copy(alpha = alpha), -90f, 360f * ringProgress.coerceIn(0f, 1f), false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Butt))
                }
                if (state == LrTokenState.Target || state == LrTokenState.Hovered) {
                    val r = TokenInner.toPx() / 2f
                    // outer glow pulse (glow-secondary), then the solid 3 dp secondary ring
                    drawCircle(c.glowSecondary, radius = r + 3.dp.toPx() + 4.dp.toPx() * pulse, style = Stroke(4.dp.toPx() * (0.4f + pulse)))
                    drawCircle(c.secondary, radius = r - 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
                }
            }
            Box(
                Modifier.size(TokenInner - 6.dp).clip(CircleShape).background(if (state == LrTokenState.Hovered) c.surface3 else c.surface),
                contentAlignment = Alignment.Center,
            ) {
                app.liferpg.core.design.icon.LrIcon(icon, null, tint = iconTint.copy(alpha = alpha), size = 26.dp)
            }
        }
        Text(
            amount, style = LifeRpgTheme.type.counterTiny, color = amountColor.copy(alpha = alpha),
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = LrSpacing.s4).clearAndSetSemantics {},
        )
        Text(
            name, style = LifeRpgTheme.type.label.copy(fontSize = 11.sp, lineHeight = 14.sp), color = c.textMuted.copy(alpha = alpha),
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** "+" token at the end of a board row (add account / income source / category). */
@Composable
fun LrFinanceAddToken(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    Column(modifier.width(LrFinanceTokenWidth), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(TokenOuter).clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(TokenOuter)) {
                drawCircle(c.outline, radius = size.minDimension / 2f - 2.dp.toPx(), style = Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
            }
            app.liferpg.core.design.icon.LrIcon(LrIcon.Plus, null, tint = c.secondary, size = 26.dp)
        }
        Text(label, style = LifeRpgTheme.type.label.copy(fontSize = 11.sp, lineHeight = 14.sp), color = c.textMuted, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = LrSpacing.s4))
    }
}

/**
 * Amount readout of the money pad (HANDOFF §8.9): counter-xl, right aligned, currency 20 sp muted.
 */
@Composable
fun LrAmountReadout(amount: String, currency: String, modifier: Modifier = Modifier, color: Color = LifeRpgTheme.colors.text) {
    val c = LifeRpgTheme.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
        BasicText(
            amount, style = LifeRpgTheme.type.counterXl.copy(color = color, textAlign = TextAlign.End), maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 40.sp),
        )
        Text(" $currency", style = TextStyle(fontFamily = LifeRpgTheme.type.counter.fontFamily, fontSize = 20.sp, lineHeight = 30.sp), color = c.textMuted)
    }
}

/**
 * Money number pad: 3 × 4 keys (min 48 dp, gap 8, mono 20/24, cut top-right + bottom-left 8).
 * [decimalSeparator] follows the locale (Ukrainian uses a comma).
 */
@Composable
fun LrMoneyPad(
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    decimalSeparator: Char,
    backspaceDescription: String,
    modifier: Modifier = Modifier,
) {
    val rows = listOf("123", "456", "789", "s0b")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                r.forEach { k ->
                    val mod = Modifier.weight(1f)
                    when (k) {
                        's' -> PadKey(decimalSeparator.toString(), decimalSeparator.toString(), onDecimal, mod)
                        'b' -> PadKey(null, backspaceDescription, onBackspace, mod, icon = LrIcon.Backspace)
                        else -> PadKey(k.toString(), k.toString(), { onDigit(k) }, mod)
                    }
                }
            }
        }
    }
}

@Composable
private fun PadKey(label: String?, description: String, onClick: () -> Unit, modifier: Modifier, icon: LrIcon? = null) {
    val c = LifeRpgTheme.colors
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = 52.dp).height(52.dp).clip(LrShapes.key).background(c.surface3)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) app.liferpg.core.design.icon.LrIcon(icon, null, tint = c.text, size = 24.dp)
        else Text(label.orEmpty(), style = LifeRpgTheme.type.counter, color = c.text)
    }
}
