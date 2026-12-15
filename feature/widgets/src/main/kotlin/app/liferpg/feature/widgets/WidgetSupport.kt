package app.liferpg.feature.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GColorProvider
import app.liferpg.core.design.theme.LrColors
import app.liferpg.core.data.common.DeepLinks
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.notify.HabitActions
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Glance widgets are not Hilt components: they reach the repositories through this entry point. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun game(): GameRepository
    fun habits(): HabitsRepository
    fun actions(): HabitActions
    fun wardrobe(): app.liferpg.core.data.wardrobe.WardrobeRepository
}

fun Context.widgetDeps(): WidgetEntryPoint = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/**
 * Token colours for widgets: day / night pairs from the same palette as the app, so the widget
 * follows the system theme (HANDOFF §8.16). Backgrounds use colour resources (values-night).
 */
object Wc {
    private val d = LrColors.Light
    private val n = LrColors.Dark
    val surface = ColorProvider(day = d.surface, night = n.surface)
    val surface3 = ColorProvider(day = d.surface3, night = n.surface3)
    val text = ColorProvider(day = d.text, night = n.text)
    val muted = ColorProvider(day = d.textMuted, night = n.textMuted)
    val primary = ColorProvider(day = d.primary, night = n.primary)
    val secondary = ColorProvider(day = d.secondary, night = n.secondary)
    val success = ColorProvider(day = d.success, night = n.success)
    val warning = ColorProvider(day = d.warning, night = n.warning)
    val danger = ColorProvider(day = d.danger, night = n.danger)

    /** HANDOFF HP rule: success above 70, warning 30–70, danger below 30. */
    fun hp(hp: Int) = when {
        hp > 70 -> success
        hp >= 30 -> warning
        else -> danger
    }
}

/** Mono numbers (Glance can only use system fonts: monospace stands in for JetBrains Mono). */
fun mono(size: TextUnit = 20.sp, color: GColorProvider = Wc.text) =
    TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)

/** `label` style: small caps-like caption (uppercased by the caller). */
fun label(color: GColorProvider = Wc.muted) = TextStyle(color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)

fun body(color: GColorProvider = Wc.text, size: TextUnit = 14.sp) = TextStyle(color = color, fontSize = size)

/** Flat surface + 1 dp outline with the 4/4/14/4 corner approximation of the chamfer. */
fun GlanceModifier.widgetPanel(pad: Dp = 12.dp): GlanceModifier = background(ImageProvider(R.drawable.lrw_bg)).padding(pad)

/** Opens the app on [route] (DeepLinks). */
fun openApp(context: Context, route: String): Action = actionStartActivity(
    Intent().setClassName(context, DeepLinks.MAIN_ACTIVITY).putExtra(DeepLinks.EXTRA, route)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
)

/** "14 d 03 h" (days + hours); the widget refreshes on a schedule, so minutes would mislead. */
fun daysHours(ms: Long, d: String, h: String): String {
    val totalH = ms.coerceAtLeast(0) / 3_600_000
    return "${totalH / 24} $d ${(totalH % 24).toString().padStart(2, '0')} $h"
}

