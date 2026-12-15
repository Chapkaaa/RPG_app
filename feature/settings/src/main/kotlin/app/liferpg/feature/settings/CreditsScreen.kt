package app.liferpg.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing

/** In-app mirror of CREDITS.md. Names, authors and licence titles are proper nouns (not translated). */
private data class Credit(val name: String, val author: String, val license: String, val source: String)

private val credits = listOf(
    Credit("Chakra Petch", "The Chakra Petch Project Authors", "SIL Open Font License 1.1", "github.com/m4rc1e/Chakra-Petch"),
    Credit("Exo 2", "The Exo 2 Project Authors", "SIL Open Font License 1.1", "github.com/googlefonts/Exo-2.0"),
    Credit("Inter", "The Inter Project Authors", "SIL Open Font License 1.1", "github.com/rsms/inter"),
    Credit("JetBrains Mono", "The JetBrains Mono Project Authors", "SIL Open Font License 1.1", "github.com/JetBrains/JetBrainsMono"),
    Credit("Lucide icons", "Lucide Icons and Contributors", "ISC License", "lucide.dev"),
)

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    LrScaffold(title = stringResource(R.string.settings_credits), onBack = onBack) { padding ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(padding),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s12),
        ) {
            Text(stringResource(R.string.settings_credits_intro), style = t.body, color = c.textMuted)
            credits.forEach { cr ->
                LrCardColumn(Modifier.fillMaxWidth(), spacing = LrSpacing.s4) {
                    Text(cr.name, style = t.h3, color = c.text)
                    Text(cr.author, style = t.bodySmall, color = c.textMuted)
                    Text(cr.license, style = t.bodySmall, color = c.secondary)
                    Text(cr.source, style = t.counterTiny, color = c.textMuted)
                }
            }
            Text(stringResource(R.string.settings_credits_own_art), style = t.bodySmall, color = c.textMuted)
        }
    }
}
