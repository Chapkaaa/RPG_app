package app.liferpg.core.design.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Durations, easings and the reduce-motion switch (HANDOFF §6.3–6.4). */
@Immutable
data class LrMotion(
    /** System animator scale is 0 → replace motion with fades / jumps. */
    val reduced: Boolean = false,
    /** Battery saver on → no idle animation. */
    val powerSave: Boolean = false,
) {
    val durMicro = 120
    val durStandard = 220
    val durEmphasis = 360
    val standard: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    val emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1.2f)

    /** Idle loops (breathing, ring pulse) are allowed only when neither flag is set. */
    val idleAllowed: Boolean get() = !reduced && !powerSave

    /** Duration to use for a value transition: 0 under reduced motion (values jump). */
    fun standardOrZero(): Int = if (reduced) 0 else durStandard
}

@Composable
internal fun rememberLrMotion(): LrMotion {
    val context = LocalContext.current
    var powerSave by remember { mutableStateOf(context.isPowerSave()) }
    var reduced by remember { mutableStateOf(context.isReducedMotion()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { powerSave = c.isPowerSave() }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    // Animator scale can change in developer settings while we are backgrounded: re-read on resume.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { reduced = context.isReducedMotion() }
    }
    return remember(powerSave, reduced) { LrMotion(reduced = reduced, powerSave = powerSave) }
}

private fun Context.isPowerSave(): Boolean = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

private fun Context.isReducedMotion(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * A slow idle phase in 0..1 for loops ≤ 6 s (breathing, ring pulse). Ticks at ~10 fps instead of
 * every vsync, stops when the app is not STARTED, on battery saver and under reduce motion
 * (then it holds [restingPhase]). Read the value inside draw/graphicsLayer lambdas to avoid
 * recomposition.
 */
@Composable
fun rememberIdlePhase(periodMs: Long, motion: LrMotion, restingPhase: Float = 0f): State<Float> {
    val phase = remember { mutableFloatStateOf(restingPhase) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, motion.idleAllowed, periodMs) {
        if (!motion.idleAllowed) {
            phase.floatValue = restingPhase
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var t = (restingPhase * periodMs).toLong()
            while (true) {
                delay(IDLE_TICK_MS)
                t = (t + IDLE_TICK_MS) % periodMs
                phase.floatValue = t.toFloat() / periodMs
            }
        }
    }
    return phase
}

private const val IDLE_TICK_MS = 100L
