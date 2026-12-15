package app.liferpg.core.design.theme

import androidx.compose.ui.graphics.Color

/**
 * User-pickable accent colours (habit colour, tag colour, list colour) are stored as token *keys*
 * so they re-theme with Miami Night / Day. Unknown keys fall back to `secondary`.
 */
object LrColorKeys {
    val Choices = listOf("primary", "secondary", "accent", "gold", "success", "violet", "warning", "danger")
}

/** Colour for fills, icons, borders and dots. */
fun LrColors.named(key: String?): Color = when (key) {
    "primary" -> primary
    "secondary" -> secondary
    "accent" -> accent
    "gold" -> goldFill
    "success" -> success
    "violet" -> violet
    "warning" -> warning
    "danger" -> danger
    else -> secondary
}

/** Same key, but the variant that is safe as *text* (gold → `gold`, violet → `text` in dark). */
fun LrColors.namedText(key: String?): Color = when (key) {
    "gold" -> gold
    "violet" -> if (isDark) text else violet
    else -> named(key)
}
