package app.liferpg.feature.hero

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.stat
import app.liferpg.game.Difficulty
import app.liferpg.game.Stat

/**
 * Linked-stats chooser: one or more stats (XP is split equally between them). Tapping toggles a
 * stat; the last one can't be removed. Order = order of choosing (the first is the primary).
 * Colour + name, never colour alone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatPicker(selected: List<Stat>, onChange: (List<Stat>) -> Unit, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Stat.entries.forEach { s ->
            val on = s in selected
            LrFilterChip(stringResource(GameText.stat(s)), on, {
                onChange(if (on) (selected - s).ifEmpty { selected } else selected + s)
            }, dotColor = c.stat(s.toLr()))
        }
    }
}

@Composable
fun DifficultyPicker(selected: Difficulty, onSelect: (Difficulty) -> Unit, modifier: Modifier = Modifier) {
    LrSegmentedControl(Difficulty.entries.map { it to stringResource(GameText.difficulty(it)) }, selected, onSelect, modifier)
}
