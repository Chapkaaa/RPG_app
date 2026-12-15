package app.liferpg.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.progress.StatsPeriod
import app.liferpg.core.data.progress.StatsRepository
import app.liferpg.core.data.progress.StatsSnapshot
import app.liferpg.core.design.component.LrBar
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrTagChip
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.GameText
import app.liferpg.game.RoadmapProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Six-month plan (spec §4.6), driven by `EconomyConfig.roadmap`, never hard-coded here. */
@HiltViewModel
class RoadmapViewModel @Inject constructor(private val game: GameRepository) : ViewModel() {
    data class Ui(val progress: RoadmapProgress, val level: Int)

    val ui: StateFlow<Ui?> = game.hero.filterNotNull().map { h -> Ui(game.roadmap(), h.view.level) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

const val SEASON_DAYS = 180

@Composable
fun RoadmapScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: RoadmapViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    LrScaffold(title = stringResource(R.string.roadmap_title), onBack = onBack) { pad ->
        val u = ui ?: return@LrScaffold
        val p = u.progress
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
            Text(stringResource(R.string.roadmap_now, p.currentMonth, p.daysSinceInstall.toInt() + 1, u.level), style = t.body, color = c.textMuted)
            p.steps.forEach { st ->
                val step = st.step
                LrCardColumn(
                    spacing = LrSpacing.s8,
                    borderColor = when {
                        st.isCurrent -> c.secondary
                        st.reached -> c.success
                        else -> c.outline
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        Text(stringResource(R.string.roadmap_month, step.month), style = t.label, color = if (st.isCurrent) c.secondary else c.textMuted, modifier = Modifier.weight(1f))
                        if (st.isCurrent) LrTagChip(stringResource(R.string.roadmap_current), c.secondary)
                        if (st.reached) app.liferpg.core.design.icon.LrIcon(LrIcon.Check, stringResource(R.string.roadmap_reached), tint = c.success, size = 20.dp)
                    }
                    Text(stringResource(R.string.roadmap_target, step.targetLevel), style = t.counter, color = c.text)
                    if (st.isCurrent && !st.reached) {
                        LrBar((u.level.toFloat() / step.targetLevel).coerceIn(0f, 1f), { SolidColor(c.primary) }, height = 6.dp)
                        Text(stringResource(R.string.roadmap_progress, u.level, step.targetLevel), style = t.counterTiny, color = c.textMuted)
                    }
                    step.unlocks.forEach { un -> Text("• " + stringResource(GameText.unlock(un)), style = t.bodySmall, color = c.text) }
                }
            }
            val left = SEASON_DAYS - (p.daysSinceInstall + 1)
            if (left <= 0) LrPrimaryButton(stringResource(R.string.recap_open), { navigate(SeasonRecapRoute) }, Modifier.fillMaxWidth(), icon = LrIcon.Star)
            else Text(stringResource(R.string.recap_locked, left.toInt()), style = t.bodySmall, color = c.textMuted)
        }
    }
}

@HiltViewModel
class RecapViewModel @Inject constructor(private val stats: StatsRepository, private val game: GameRepository) : ViewModel() {
    suspend fun load(): Pair<StatsSnapshot, Int> = stats.compute(StatsPeriod.ALL) to (game.hero.value?.state?.unlocked?.size ?: 0)
}

/** "Season recap" after six months: the whole period from the stats layer. */
@Composable
fun SeasonRecapScreen(onBack: () -> Unit, viewModel: RecapViewModel = hiltViewModel()) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val data by produceState<Pair<StatsSnapshot, Int>?>(null) { value = runCatching { viewModel.load() }.getOrNull() }
    LrScaffold(title = stringResource(R.string.recap_title), onBack = onBack) { pad ->
        val (s, ach) = data ?: return@LrScaffold
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            LrCardColumn(spacing = LrSpacing.s8) {
                Text(stringResource(R.string.recap_headline), style = t.label, color = c.secondary)
                Text(stringResource(R.string.recap_level, s.levelHistory.last().second), style = t.h1, color = c.text)
                Text(stringResource(R.string.recap_summary, s.totalXpInPeriod.toInt(), ach, s.tasksCompleted, s.notesCreated), style = t.body, color = c.text)
            }
            StatsBody(s)
        }
    }
}
