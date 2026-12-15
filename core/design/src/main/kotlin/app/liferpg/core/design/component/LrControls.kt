package app.liferpg.core.design.component

import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.focusRing
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing

/** 24 dp chamfered checkbox in a 48 dp target; check = success fill, pop (0.6→1) + short haptic. */
@Composable
fun LrCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LifeRpgTheme.colors
    val m = LifeRpgTheme.motion
    val haptic = LocalHapticFeedback.current
    val press = rememberPressState()
    val pop = remember { Animatable(1f) }
    LaunchedEffect(checked) {
        if (checked && !m.reduced) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, tween(m.durMicro, easing = m.emphasized))
        }
    }
    Box(
        modifier
            .size(LrSpacing.touchMin)
            .toggleable(
                value = checked,
                interactionSource = press.interaction,
                indication = null,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = {
                    haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    onCheckedChange(it)
                },
            )
            .then(if (contentDescription != null) Modifier.semanticsDescription(contentDescription) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val shape = LrShapes.checkbox
        Box(
            Modifier
                .size(24.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(shape)
                .background(if (checked) c.success else c.bg)
                .neonBorder(shape, 1.5.dp, if (!enabled) c.textFaint else if (checked) c.success else c.textMuted)
                .focusRing(press.interaction, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) app.liferpg.core.design.icon.LrIcon(LrIcon.Check, null, tint = c.onPrimary, size = 18.dp)
        }
    }
}

/** 52 × 28 toggle: off = surface-3 track + text-muted thumb; on = sunset track + on-primary thumb (position too). */
@Composable
fun LrToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LifeRpgTheme.colors
    val m = LifeRpgTheme.motion
    val haptic = LocalHapticFeedback.current
    val press = rememberPressState()
    val thumbX by animateDpAsState(if (checked) 28.dp else 4.dp, tween(m.standardOrZero(), easing = m.standard), label = "thumb")
    Box(
        modifier
            .heightIn(min = LrSpacing.touchMin)
            .widthIn(min = LrSpacing.touchMin)
            .toggleable(
                value = checked,
                interactionSource = press.interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = {
                    haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    onCheckedChange(it)
                },
            )
            .then(if (contentDescription != null) Modifier.semanticsDescription(contentDescription) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val shape = LrShapes.toggle
        Box(
            Modifier
                .size(52.dp, 28.dp)
                .clip(shape)
                .drawBehind { if (checked && enabled) drawRect(c.sunset(size)) else drawRect(c.surface3) }
                .focusRing(press.interaction, shape),
        ) {
            Box(
                Modifier
                    .offset { IntOffset(thumbX.roundToPx(), 4.dp.roundToPx()) }
                    .size(20.dp)
                    .clip(LrShapes.toggleThumb)
                    .background(if (!enabled) c.textFaint else if (checked) c.onPrimary else c.textMuted),
            )
        }
    }
}

/**
 * Segmented control (2–4 options): segments ≥ 48 dp tall and ≥ 72 dp wide, 2 dp gaps,
 * uppercase label text; selected = surface-3 + 2 dp secondary underline + text.
 * Segments share the width equally and wrap their label onto two lines rather than clip.
 */
@Composable
fun <T> LrSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LifeRpgTheme.colors
    val haptic = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(LrShapes.segmented)
            .background(c.surface2)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val press = rememberPressState()
            Box(
                Modifier
                    .weight(1f)
                    .widthIn(min = 72.dp)
                    .heightIn(min = LrSpacing.touchMin)
                    .fillMaxHeight()
                    // iOS-style: the selected option is a raised pill on a quiet track
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .background(if (isSelected) (if (c.isDark) c.surface3 else c.surface) else if (press.pressed) c.surface3 else androidx.compose.ui.graphics.Color.Transparent)
                    .focusRing(press.interaction, LrShapes.segmented)
                    .selectable(
                        selected = isSelected,
                        interactionSource = press.interaction,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(value)
                            }
                        },
                    )
                    .padding(horizontal = LrSpacing.s4, vertical = LrSpacing.s8),
                contentAlignment = Alignment.Center,
            ) {
                // one line, never broken inside a word ("Звичайни-й"): the font steps down to fit instead.
                // (Not FitWordsText: it is a SubcomposeLayout and this Row asks for intrinsic sizes.)
                androidx.compose.foundation.text.BasicText(
                    label,
                    style = LifeRpgTheme.type.label.copy(color = if (isSelected) c.text else c.textMuted, textAlign = TextAlign.Center),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = LifeRpgTheme.type.label.fontSize),
                )
            }
        }
    }
}
