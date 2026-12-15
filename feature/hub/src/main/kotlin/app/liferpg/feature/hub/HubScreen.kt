package app.liferpg.feature.hub

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.design.component.HeroStage
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.feature.tasks.QuickAddTaskSheet
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.liferpg.feature.hero.avatar.AvatarSpec
import app.liferpg.feature.hero.avatar.HeroAvatar
import app.liferpg.feature.hero.heroStageState
import app.liferpg.core.design.component.HubTile
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrModule
import app.liferpg.core.design.theme.LrSpacing

@Composable
fun HubScreen(
    onOpenModule: (HubModule) -> Unit,
    onOpenHero: () -> Unit,
    onLongPressModule: (HubModule) -> Unit = {},
    onOpenDailyNote: () -> Unit = {},
    viewModel: HubViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var quickAdd by rememberSaveable { mutableStateOf(false) }
    // refresh the notes index (external edits) whenever the Hub comes back
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_START) viewModel.refreshNotes() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    HubContent(state, onOpenModule, onLongPressModule, onHeroClick = onOpenHero, onQuickAddTask = { quickAdd = true }, onDailyNote = onOpenDailyNote)
    if (quickAdd) QuickAddTaskSheet(onDismiss = { quickAdd = false })
}

/**
 * HANDOFF §7: padding 16, gap 8, columns 1 : 1.3 : 1, three equal rows.
 * Left: Notes, Tasks · centre: hero stage (rows 1–2) · right: Habits, Finance ·
 * bottom: Crypto (columns 1–2) + Stats (column 3), in the thumb zone.
 * Widths are computed exactly so the wide Crypto tile lines up with the columns above.
 */
@Composable
internal fun HubContent(
    state: HubState,
    onOpenModule: (HubModule) -> Unit,
    onLongPressModule: (HubModule) -> Unit,
    onHeroClick: () -> Unit,
    onQuickAddTask: () -> Unit = {},
    onDailyNote: () -> Unit = {},
) {
    val c = LifeRpgTheme.colors
    val gap = LrSpacing.s8
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .systemBarsPadding()
            .padding(LrSpacing.screen),
    ) {
        val side: Dp = (maxWidth - gap * 2) / 3.3f
        val centre: Dp = side * 1.3f
        val row: Dp = (maxHeight - gap * 2) / 3
        val tiles = tiles(state)
        fun tile(m: HubModule, w: Dp, h: Dp) = @Composable {
            val t = tiles.getValue(m)
            HubTile(
                module = t.module,
                label = t.label,
                summary = t.summary,
                onClick = { onOpenModule(m) },
                onLongClick = if (m == HubModule.CRYPTO) ({ onLongPressModule(m) }) else null,
                onClickLabel = stringResource(R.string.hub_open_module, t.label),
                onLongClickLabel = if (m == HubModule.CRYPTO) stringResource(R.string.hub_crypto_configure) else null,
                attention = t.attention,
                contentPadding = LrSpacing.s8, // HubScreen reference uses 8 dp inside the narrow side tiles
                trailingAction = when (m) {
                    HubModule.TASKS -> ({
                        LrIconButton(LrIcon.Plus, stringResource(R.string.hub_quick_add_task), onQuickAddTask, Modifier.offset(x = 4.dp, y = (-4).dp))
                    })
                    HubModule.NOTES -> if (state.notes?.configured == true) ({
                        LrIconButton(LrIcon.Daily, stringResource(R.string.hub_daily_note), onDailyNote, Modifier.offset(x = 4.dp, y = (-4).dp))
                    }) else null
                    else -> null
                },
                modifier = Modifier.size(w, h),
            )
        }
        Column {
            Row {
                Column {
                    tile(HubModule.NOTES, side, row)()
                    Spacer(Modifier.height(gap))
                    tile(HubModule.TASKS, side, row)()
                }
                Spacer(Modifier.width(gap))
                val heroDesc = stringResource(R.string.hub_hero_open)
                val hero = state.hero
                val stageModifier = Modifier
                    .size(centre, row * 2 + gap)
                    .clickable(onClickLabel = heroDesc, role = Role.Button, onClick = onHeroClick)
                    .semantics { contentDescription = heroDesc }
                if (hero == null) {
                    Spacer(stageModifier) // engine still replaying the ledger (first frames only)
                } else {
                    HeroStage(state = heroStageState(hero), modifier = stageModifier) { phase ->
                        HeroAvatar(AvatarSpec.from(hero.view, state.equipped), phase, Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.width(gap))
                Column {
                    tile(HubModule.HABITS, side, row)()
                    Spacer(Modifier.height(gap))
                    tile(HubModule.FINANCE, side, row)()
                }
            }
            Spacer(Modifier.height(gap))
            Row {
                tile(HubModule.CRYPTO, side + gap + centre, row)()
                Spacer(Modifier.width(gap))
                tile(HubModule.STATS, side, row)()
            }
        }
    }
}

private data class TileUi(val module: LrModule, val label: String, val summary: String, val attention: Boolean = false)

@Composable
private fun tiles(state: HubState): Map<HubModule, TileUi> = mapOf(
    HubModule.NOTES to TileUi(LrModule.NOTES, stringResource(R.string.hub_tile_notes),
        state.notes?.takeIf { it.configured }?.let { n ->
            pluralStringResource(R.plurals.hub_notes_count, n.count, n.count) + " · " + stringResource(
                when {
                    n.dailyWritten -> R.string.hub_daily_written
                    n.dailyStarted -> R.string.hub_daily_started
                    else -> R.string.hub_daily_none
                },
            )
        } ?: stringResource(R.string.hub_notes_pick),
        attention = state.notes?.let { it.configured && !it.dailyWritten } == true),
    HubModule.TASKS to TileUi(LrModule.TASKS, stringResource(R.string.hub_tile_tasks),
        pluralStringResource(R.plurals.hub_tasks_open_today, state.tasksOpenToday, state.tasksOpenToday),
        attention = state.tasksOpenToday > 0),
    HubModule.HABITS to TileUi(LrModule.HABITS, stringResource(R.string.hub_tile_habits),
        if (state.habitsCount == 0) stringResource(R.string.hub_habits_none)
        else stringResource(R.string.hub_habits_summary, state.habitsDoneToday, state.habitsScheduledToday, state.bestStreakDays),
        attention = state.habitsDoneToday < state.habitsScheduledToday),
    HubModule.FINANCE to TileUi(LrModule.FINANCE, stringResource(R.string.hub_tile_finance),
        state.finance?.takeIf { it.hasAccounts }?.let { f ->
            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            stringResource(
                R.string.hub_finance_summary,
                app.liferpg.core.data.common.MoneyFormat.format(f.totalMinor, f.currency, locale = locale),
                app.liferpg.core.data.common.MoneyFormat.format(f.weekNetMinor, f.currency, app.liferpg.core.data.common.MoneyFormat.Sign.ALWAYS, locale = locale),
            )
        } ?: stringResource(R.string.hub_finance_none)),
    HubModule.CRYPTO to TileUi(LrModule.CRYPTO, stringResource(R.string.hub_tile_crypto),
        if (state.externalAppPackage == null) stringResource(R.string.hub_crypto_coming_soon) else stringResource(R.string.hub_crypto_launch)),
    HubModule.STATS to TileUi(LrModule.STATS, stringResource(R.string.hub_tile_stats),
        stringResource(R.string.hub_level_format, state.heroLevel)),
)
