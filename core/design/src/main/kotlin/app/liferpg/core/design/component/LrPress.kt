package app.liferpg.core.design.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.liferpg.core.design.theme.LifeRpgTheme

/** Interaction source + pressed flag + 0.98 press scale (dur-micro), shared by tappable components. */
internal class PressState(val interaction: MutableInteractionSource, pressedState: State<Boolean>, scaleState: State<Float>) {
    val pressed by pressedState
    val scale by scaleState
}

@Composable
internal fun rememberPressState(pressScale: Float = 0.98f): PressState {
    val interaction = remember { MutableInteractionSource() }
    val pressed = interaction.collectIsPressedAsState()
    val motion = LifeRpgTheme.motion
    val scale = animateFloatAsState(
        targetValue = if (pressed.value && !motion.reduced) pressScale else 1f,
        animationSpec = tween(motion.durMicro, easing = motion.standard),
        label = "pressScale",
    )
    return remember(interaction) { PressState(interaction, pressed, scale) }
}
