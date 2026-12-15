package app.liferpg.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Colour tokens (design/HANDOFF.md §1). Names mirror tokens.json in camelCase.
 * Values come only from [LrPalette] (generated); feature code never writes hex.
 */
@Immutable
class LrColors internal constructor(private val t: Map<String, Color>, val isDark: Boolean) {
    private fun c(name: String): Color = t.getValue(name)

    val bg = c("bg")
    val surface = c("surface")
    val surface2 = c("surface-2")
    val surface3 = c("surface-3")
    val outline = c("outline")
    val text = c("text")
    val textMuted = c("text-muted")
    val textFaint = c("text-faint")
    val primary = c("primary")
    val secondary = c("secondary")
    val accent = c("accent")
    val gold = c("gold")
    val goldFill = c("gold-fill")
    val success = c("success")
    val warning = c("warning")
    val danger = c("danger")
    val violet = c("violet")
    val onPrimary = c("on-primary")
    val statStr = c("stat-str")
    val statInt = c("stat-int")
    val statDis = c("stat-dis")
    val statWlt = c("stat-wlt")
    val statWil = c("stat-wil")
    val horizonTop = c("horizon-top")
    val horizonMid = c("horizon-mid")
    val horizonGlow = c("horizon-glow")
    val gridline = c("gridline")
    val scrim = c("scrim")
    val glowPrimary = c("glow-primary")
    val glowSecondary = c("glow-secondary")
    val glowAccent = c("glow-accent")
    val glowSuccess = c("glow-success")
    val glowGold = c("glow-gold")
    val glowDanger = c("glow-danger")
    val focusRing = c("focus-ring")

    /** Light-theme drop-shadow tint for elev-1/elev-2 (dark theme has no shadows). */
    val shadow = Color(0xFF8A3B1A)

    // ---- §1.1 gradients ----
    /** primary → accent, 135°. Primary buttons, XP bar, level ring, quit counter text. */
    fun sunset(size: androidx.compose.ui.geometry.Size): Brush =
        Brush.linearGradient(listOf(primary, accent), start = Offset.Zero, end = Offset(size.width, size.height))

    /** violet → secondary, 135°. Secondary highlights, selected borders. */
    fun neonNight(size: androidx.compose.ui.geometry.Size): Brush =
        Brush.linearGradient(listOf(violet, secondary), start = Offset.Zero, end = Offset(size.width, size.height))

    /** primary → accent → gold-fill, 90°. Level-up / legendary moments only. */
    val miami: Brush get() = Brush.horizontalGradient(listOf(primary, accent, goldFill))

    /** Hero stage sky: top 0 % → mid 62 % → glow 100 % (glow at low opacity in dark). */
    val horizon: Brush
        get() = Brush.verticalGradient(
            0f to horizonTop,
            0.62f to horizonMid,
            1f to if (isDark) horizonGlow.copy(alpha = 0.55f) else horizonGlow,
        )

    /** HP rule (§1.2): success above 70, warning 30–70, danger below 30. */
    fun hp(value: Int): Color = when {
        value > 70 -> success
        value >= 30 -> warning
        else -> danger
    }

    companion object {
        val Dark = LrColors(LrPalette.dark, isDark = true)
        val Light = LrColors(LrPalette.light, isDark = false)
    }
}

/** The five hero stats (colour + icon + 3-letter label; never colour alone). */
enum class LrStat { STR, INT, DIS, WLT, WIL }

fun LrColors.stat(stat: LrStat): Color = when (stat) {
    LrStat.STR -> statStr
    LrStat.INT -> statInt
    LrStat.DIS -> statDis
    LrStat.WLT -> statWlt
    LrStat.WIL -> statWil
}

/** Module accents for hub tiles (§1.2) with their matching glow. */
enum class LrModule { NOTES, TASKS, HABITS, FINANCE, CRYPTO, STATS }

fun LrColors.module(module: LrModule): Color = when (module) {
    LrModule.NOTES -> secondary
    LrModule.TASKS -> gold
    LrModule.HABITS -> primary
    LrModule.FINANCE -> success
    LrModule.CRYPTO -> violet
    LrModule.STATS -> accent
}

/** Icon/fill variant: gold uses gold-fill (gold as text only in light). */
fun LrColors.moduleFill(module: LrModule): Color = if (module == LrModule.TASKS) goldFill else module(module)

fun LrColors.moduleGlow(module: LrModule): Color = when (module) {
    LrModule.NOTES -> glowSecondary
    LrModule.TASKS -> glowGold
    LrModule.HABITS -> glowPrimary
    LrModule.FINANCE -> glowSuccess
    LrModule.CRYPTO -> glowPrimary
    LrModule.STATS -> glowAccent
}
