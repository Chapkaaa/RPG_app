package app.liferpg.feature.hero

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.stat
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.Reason
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** One ledger event with everything it changed. */
data class LogEntry(val eventId: String, val occurredAt: Long, val effects: List<Effect>)

@HiltViewModel
class EconomyLogViewModel @Inject constructor(game: GameRepository) : ViewModel() {
    val entries: StateFlow<List<LogEntry>?> = game.recentEffects(LIMIT)
        .map { fx ->
            // Group consecutive effects of the same event (list is newest first, index ascending).
            val out = ArrayList<LogEntry>()
            for (e in fx) {
                val last = out.lastOrNull()
                if (last != null && last.eventId == e.eventId) out[out.lastIndex] = last.copy(effects = last.effects + e)
                else out += LogEntry(e.eventId, e.occurredAt, listOf(e))
            }
            out
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private companion object { const val LIMIT = 600 }
}

@Composable
fun EconomyLogScreen(onBack: () -> Unit, viewModel: EconomyLogViewModel = hiltViewModel()) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    LrScaffold(title = stringResource(R.string.log_title), onBack = onBack) { pad ->
        val list = entries ?: return@LrScaffold
        if (list.isEmpty()) {
            Text(stringResource(R.string.log_empty), style = LifeRpgTheme.type.body, color = c.textMuted, modifier = Modifier.padding(pad))
            return@LrScaffold
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s8),
        ) {
            items(list, key = { it.eventId }) { LogRow(it) }
        }
    }
}

/** Effects that explain the event best come first in the headline list. */
private fun Effect.isHeadline() = kind != EffectKind.LEVEL_UP && kind != EffectKind.STAT_LEVEL &&
    kind != EffectKind.BUFF_ON && kind != EffectKind.BUFF_OFF && reason != Reason.REST_TOKEN_GRANTED &&
    kind != EffectKind.STATIC && kind != EffectKind.ITEM && kind != EffectKind.CHEST // Game section (Neon City) only

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogRow(entry: LogEntry) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val shape = LrShapes.listRow
    // One headline per distinct reason+source in this event (a rollover can carry several).
    val headlines = remember(entry) {
        entry.effects.filter { it.isHeadline() }.distinctBy { it.reason to it.sourceName to it.stat.takeIf { _ -> it.reason == Reason.DECAY } }
    }
    val extras = entry.effects.filterNot { it.isHeadline() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .padding(horizontal = LrSpacing.s12, vertical = LrSpacing.s8),
        verticalArrangement = Arrangement.spacedBy(LrSpacing.s4),
    ) {
        Text(formatTime(entry.occurredAt), style = t.counterTiny, color = c.textMuted)
        (headlines.ifEmpty { extras.take(1) }).forEach { h ->
            Text(GameText.headline(h), style = t.body, color = c.text)
            val mods = h.modifiers
            if (mods.isNotEmpty()) Text(mods.map { GameText.modifier(it) }.joinToString(" · "), style = t.bodySmall, color = c.textMuted)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
            chips(entry.effects).forEach { (text, color) -> Text(text, style = t.counterTiny, color = color) }
        }
    }
}

/** Amount readouts: sign + unit, coloured by meaning (never colour alone: sign and unit are text). */
@Composable
private fun chips(effects: List<Effect>): List<Pair<String, Color>> {
    val c = LifeRpgTheme.colors
    val out = ArrayList<Pair<String, Color>>()
    val xp = effects.filter { it.kind == EffectKind.XP }.sumOf { it.amount }
    if (xp != 0L) out += stringResource(R.string.log_chip_xp, GameText.signed(xp)) to c.accent
    effects.filter { it.kind == EffectKind.STAT_XP && it.stat != null }.groupBy { it.stat!! }.forEach { (stat, list) ->
        val sum = list.sumOf { it.amount }
        if (sum != 0L) out += stringResource(R.string.log_chip_stat, stringResource(GameText.statShort(stat)), GameText.signed(sum)) to c.stat(stat.toLr())
    }
    val cr = effects.filter { it.kind == EffectKind.CREDITS }.sumOf { it.amount }
    if (cr != 0L) out += stringResource(R.string.log_chip_cr, GameText.signed(cr)) to c.gold
    val hp = effects.filter { it.kind == EffectKind.HP }.sumOf { it.amount }
    if (hp != 0L) out += stringResource(R.string.log_chip_hp, GameText.signed(hp)) to if (hp > 0) c.success else c.danger
    val tokens = effects.filter { it.kind == EffectKind.REST_TOKEN }.sumOf { it.amount }
    if (tokens != 0L) out += stringResource(R.string.log_chip_token, GameText.signed(tokens)) to c.secondary
    effects.filter { it.kind == EffectKind.LEVEL_UP }.forEach { out += stringResource(R.string.log_chip_level, it.amount.toInt()) to c.primary }
    effects.filter { it.kind == EffectKind.STAT_LEVEL && it.stat != null }.forEach {
        out += stringResource(R.string.log_chip_stat_level, stringResource(GameText.statShort(it.stat!!)), it.amount.toInt()) to c.stat(it.stat!!.toLr())
    }
    effects.filter { it.kind == EffectKind.BUFF_ON || it.kind == EffectKind.BUFF_OFF }.forEach { out += GameText.headline(it) to c.textMuted }
    return out
}
