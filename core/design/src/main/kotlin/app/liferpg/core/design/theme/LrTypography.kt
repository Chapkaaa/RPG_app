package app.liferpg.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.liferpg.core.design.R

private fun variable(res: Int, vararg weights: FontWeight): FontFamily = FontFamily(
    weights.map { w -> Font(res, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))) },
)

/** Chakra Petch — Latin display (no Cyrillic glyphs). */
val ChakraPetch = FontFamily(
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
    Font(R.font.chakra_petch_bold, FontWeight.Bold),
)

/** Exo 2 — display font for Cyrillic (owner-confirmed). */
val Exo2 = variable(R.font.exo2_variable, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/** Inter — body/UI; covers Ukrainian. */
val Inter = variable(R.font.inter_variable, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)

/** JetBrains Mono — every counter and readout, tabular figures. */
val JetBrainsMono = variable(R.font.jetbrains_mono_variable, FontWeight.Normal, FontWeight.Medium, FontWeight.Bold)

private val CyrillicLanguages = setOf("uk", "ru", "be", "bg")

/** Display family for the UI locale: Exo 2 for Cyrillic languages, Chakra Petch otherwise. */
fun displayFamilyForLanguage(language: String): FontFamily = if (language in CyrillicLanguages) Exo2 else ChakraPetch

/** For user text of unknown script (note titles, tags): Exo 2 if it contains any Cyrillic char. */
fun displayFamilyFor(text: String): FontFamily = if (text.any { it in 'Ѐ'..'ӿ' }) Exo2 else ChakraPetch

private const val TNUM = "tnum"

/** Type scale (HANDOFF §3.2). Display styles switch family by locale; nothing else changes. */
@Immutable
class LrTypography(val displayFamily: FontFamily) {
    val display = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp)
    val h1 = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp)
    val h2 = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 26.sp)
    val h3 = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)

    /** Tile labels / section headers, sentence case (no uppercase since 0.6.1). */
    val label = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)

    /** Buttons: display 600, 14 sp, uppercase, +0.08em. */
    val button = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)

    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)
    val bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val chip = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)

    val counterXl = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = 40.sp, lineHeight = 44.sp, fontFeatureSettings = TNUM)
    val counter = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 24.sp, fontFeatureSettings = TNUM)

    /** Tile mini-summaries (mono 14/18). */
    val counterSmall = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, fontFeatureSettings = TNUM)

    /** Axis / value labels in charts, bar readouts (mono 11–12). */
    val counterTiny = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = TNUM)
}
