package app.liferpg.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.component.HeroStage
import app.liferpg.core.design.component.HeroStageState
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.GameText
import app.liferpg.feature.hero.avatar.AvatarSpec
import app.liferpg.feature.hero.avatar.HeroAvatar
import app.liferpg.game.Mood
import app.liferpg.game.Stat

/** Visual-only preview of any mood × stat-tier combination (does not touch the ledger). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AvatarLab() {
    var mood by rememberSaveable { mutableStateOf(Mood.ENERGETIC) }
    var tiers by rememberSaveable { mutableStateOf(IntArray(Stat.entries.size)) }
    val spec = AvatarSpec(AvatarSpec.DefaultItems, mood, Stat.entries.associateWith { tiers[it.ordinal] })
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        HeroStage(
            HeroStageState(tiers.max() * 5 + 1, stringResource(GameText.mood(mood)), if (mood == Mood.EXHAUSTED) 0 else 80, 50, 100, "HP", "XP", "LV"),
            Modifier.fillMaxWidth().height(320.dp),
        ) { phase -> HeroAvatar(spec, phase, Modifier.fillMaxWidth().height(230.dp)) }
        LrSegmentedControl(
            listOf(Mood.ENERGETIC to "ENER", Mood.NORMAL to "NORM", Mood.TIRED to "TIRED", Mood.EXHAUSTED to "EXH"),
            mood, { mood = it },
        )
        Stat.entries.forEach { stat ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(GameText.statShort(stat)), style = LifeRpgTheme.type.label, color = LifeRpgTheme.colors.text, modifier = Modifier.width(48.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0..5).forEach { t ->
                        LrFilterChip(t.toString(), tiers[stat.ordinal] == t, {
                            tiers = tiers.copyOf().also { a -> a[stat.ordinal] = t }
                        })
                    }
                }
            }
        }
    }
}
