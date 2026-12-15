package app.liferpg.feature.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrModule
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.moduleFill

@Composable
internal fun ModulePlaceholderScreen(module: HubModule, onBack: () -> Unit) {
    val (titleRes, phase, lrModule) = when (module) {
        HubModule.NOTES -> Triple(R.string.hub_tile_notes, 4, LrModule.NOTES)
        HubModule.HABITS -> Triple(R.string.hub_tile_habits, 2, LrModule.HABITS)
        HubModule.TASKS -> Triple(R.string.hub_tile_tasks, 2, LrModule.TASKS)
        HubModule.FINANCE -> Triple(R.string.hub_tile_finance, 3, LrModule.FINANCE)
        HubModule.CRYPTO -> Triple(R.string.hub_tile_crypto, 6, LrModule.CRYPTO)
        HubModule.STATS -> Triple(R.string.hub_tile_stats, 6, LrModule.STATS)
    }
    val c = LifeRpgTheme.colors
    LrScaffold(title = stringResource(titleRes), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(LrSpacing.s32),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            app.liferpg.core.design.icon.LrIcon(LrIcon.forModule(lrModule), null, tint = c.moduleFill(lrModule), size = 64.dp)
            Text(stringResource(R.string.hub_module_coming, phase), style = LifeRpgTheme.type.body, color = c.textMuted, textAlign = TextAlign.Center)
        }
    }
}
