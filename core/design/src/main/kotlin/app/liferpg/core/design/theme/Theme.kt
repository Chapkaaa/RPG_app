package app.liferpg.core.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/** App-level theme setting; "follow system" lives here, not in the design tokens. */
enum class ThemeMode { SYSTEM, DARK, LIGHT }

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
}

val LocalLrColors = staticCompositionLocalOf { LrColors.Dark }
val LocalLrTypography = staticCompositionLocalOf { LrTypography(ChakraPetch) }
val LocalLrMotion = staticCompositionLocalOf { LrMotion() }

/** Token access: `LifeRpgTheme.colors.primary`, `LifeRpgTheme.type.h2`, `LifeRpgTheme.shapes.hubTile` … */
object LifeRpgTheme {
    val colors: LrColors @Composable @ReadOnlyComposable get() = LocalLrColors.current
    val type: LrTypography @Composable @ReadOnlyComposable get() = LocalLrTypography.current
    val motion: LrMotion @Composable @ReadOnlyComposable get() = LocalLrMotion.current
    val shapes: LrShapes get() = LrShapes
    val spacing: LrSpacing get() = LrSpacing
    val strokes: LrStrokes get() = LrStrokes
}

/** Dark = "Miami Night" (default look), Light = "Miami Day". */
@Composable
fun LifeRpgTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) LrColors.Dark else LrColors.Light
    val language = LocalConfiguration.current.locales[0]?.language.orEmpty()
    val type = remember(language) { LrTypography(displayFamilyForLanguage(language)) }
    val motion = rememberLrMotion()

    CompositionLocalProvider(
        LocalLrColors provides colors,
        LocalLrTypography provides type,
        LocalLrMotion provides motion,
    ) {
        MaterialTheme(
            colorScheme = materialScheme(colors),
            typography = materialTypography(type),
            // Stock M3 components need corner-based shapes: same cuts expressed as CutCornerShape.
            shapes = Shapes(
                extraSmall = CutCornerShape(topEnd = 6.dp, bottomEnd = 6.dp),
                small = CutCornerShape(bottomEnd = LrShapes.cutSm),
                medium = CutCornerShape(bottomEnd = LrShapes.cutMd),
                large = CutCornerShape(topStart = LrShapes.cutLg),
                extraLarge = CutCornerShape(topStart = LrShapes.cutLg),
            ),
            content = content,
        )
    }
}

/** HANDOFF §9 mapping, so stock M3 components (date picker, menus) look on-brand. */
internal fun materialScheme(c: LrColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.primary, onPrimary = c.onPrimary,
        primaryContainer = c.surface3, onPrimaryContainer = c.text,
        secondary = c.secondary, onSecondary = c.bg,
        secondaryContainer = c.surface3, onSecondaryContainer = c.text,
        tertiary = c.accent, onTertiary = c.onPrimary,
        tertiaryContainer = c.surface3, onTertiaryContainer = c.text,
        background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text,
        surfaceVariant = c.surface2, onSurfaceVariant = c.textMuted,
        surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface,
        surfaceContainer = c.surface2, surfaceContainerHigh = c.surface3, surfaceContainerHighest = c.surface3,
        surfaceTint = c.primary, inverseSurface = c.text, inverseOnSurface = c.bg, inversePrimary = c.primary,
        outline = c.outline, outlineVariant = c.gridline,
        error = c.danger, onError = c.onPrimary,
        scrim = c.scrim,
    )
} else {
    lightColorScheme(
        primary = c.primary, onPrimary = c.onPrimary,
        primaryContainer = c.surface3, onPrimaryContainer = c.text,
        secondary = c.secondary, onSecondary = c.bg,
        secondaryContainer = c.surface3, onSecondaryContainer = c.text,
        tertiary = c.accent, onTertiary = c.onPrimary,
        tertiaryContainer = c.surface3, onTertiaryContainer = c.text,
        background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text,
        surfaceVariant = c.surface2, onSurfaceVariant = c.textMuted,
        surfaceContainerLowest = c.surface, surfaceContainerLow = c.bg,
        surfaceContainer = c.surface2, surfaceContainerHigh = c.surface3, surfaceContainerHighest = c.surface3,
        surfaceTint = c.primary, inverseSurface = c.text, inverseOnSurface = c.bg, inversePrimary = c.primary,
        outline = c.outline, outlineVariant = c.gridline,
        error = c.danger, onError = c.onPrimary,
        scrim = c.scrim,
    )
}

private fun materialTypography(t: LrTypography) = Typography(
    displaySmall = t.display, headlineMedium = t.h1, headlineSmall = t.h1,
    titleLarge = t.h1, titleMedium = t.h2, titleSmall = t.h3,
    bodyLarge = t.body, bodyMedium = t.body, bodySmall = t.bodySmall,
    labelLarge = t.button, labelMedium = t.label, labelSmall = t.label,
)
