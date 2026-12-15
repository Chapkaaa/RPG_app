package app.liferpg.feature.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.currentState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.Text
import app.liferpg.core.data.common.DeepLinks
import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.HabitCard
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.notify.HabitActions
import app.liferpg.core.design.theme.LrColors
import app.liferpg.feature.hero.GameText
import app.liferpg.feature.hero.avatar.AvatarSpec
import app.liferpg.feature.hero.avatar.renderAvatarBitmap
import app.liferpg.game.HeroView

// =============================================================================== hero

/** Hero widget (2×2): avatar thumbnail, level, HP and XP bars (6 dp). Tap → Hero screen. */
class HeroWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val game = context.widgetDeps().game()
        val wardrobe = context.widgetDeps().wardrobe()
        game.refresh()
        val night = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        provideContent {
            // collected inside the composition: the live widget session recomposes on every change
            val snap by game.hero.collectAsState()
            val view = snap?.view
            val equipped by wardrobe.equippedIds.collectAsState(null)
            val spec = view?.let { AvatarSpec.from(it, equipped) }
            val avatar = remember(spec, night) {
                spec?.let { runCatching { renderAvatarBitmap(context, it, 200, 424, if (night) LrColors.Dark else LrColors.Light) }.getOrNull() }
            }
            HeroContent(view, avatar)
        }
    }
}

@Composable
private fun HeroContent(v: HeroView?, avatar: android.graphics.Bitmap?) {
    val context = LocalContext.current
    val desc = v?.let { context.getString(R.string.widget_hero_a11y, it.level, it.hp, it.xpIntoLevel, it.xpForNextLevel) } ?: context.getString(R.string.widget_loading)
    Row(
        GlanceModifier.fillMaxSize().widgetPanel().clickable(openApp(context, DeepLinks.HERO)).semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (avatar != null) {
            Image(ImageProvider(avatar), contentDescription = null, modifier = GlanceModifier.width(44.dp).height(92.dp))
            Spacer(GlanceModifier.width(8.dp))
        }
        Column(GlanceModifier.defaultWeight()) {
            if (v == null) {
                Text(context.getString(R.string.widget_loading), style = body())
                return@Column
            }
            Text(context.getString(R.string.widget_level), style = label())
            Text(v.level.toString(), style = mono(24.sp))
            Text(context.getString(GameText.title(v.title)), style = label(Wc.text), maxLines = 1)
            Spacer(GlanceModifier.height(6.dp))
            Text("HP ${v.hp}/100", style = mono(11.sp, Wc.muted))
            LinearProgressIndicator(v.hp / 100f, GlanceModifier.fillMaxWidth().height(6.dp), color = Wc.hp(v.hp), backgroundColor = Wc.surface3)
            Spacer(GlanceModifier.height(4.dp))
            Text("XP ${v.xpIntoLevel}/${v.xpForNextLevel}", style = mono(11.sp, Wc.muted))
            LinearProgressIndicator(
                if (v.xpForNextLevel > 0) v.xpIntoLevel.toFloat() / v.xpForNextLevel else 0f,
                GlanceModifier.fillMaxWidth().height(6.dp), color = Wc.primary, backgroundColor = Wc.surface3,
            )
        }
    }
}

class HeroWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HeroWidget()
}

// =============================================================================== habits today

/** Habits today (2×2): "3 / 5", dots and a checklist; tapping an open habit completes it in place. */
class HabitsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val habits = context.widgetDeps().habits()
        provideContent {
            val o by habits.overview.collectAsState(initial = null)
            val due = o?.cards.orEmpty().filter { it.habit.kind == HabitKind.POSITIVE && !it.habit.archived && it.dueToday }
            HabitsContent(due, o?.doneToday ?: 0, o?.dueToday ?: 0)
        }
    }
}

@Composable
private fun HabitsContent(due: List<HabitCard>, done: Int, total: Int) {
    val context = LocalContext.current
    Column(GlanceModifier.fillMaxSize().widgetPanel(10.dp).semantics { contentDescription = context.getString(R.string.widget_habits_a11y, done, total) }) {
        Row(GlanceModifier.fillMaxWidth().clickable(openApp(context, DeepLinks.HABITS)), verticalAlignment = Alignment.CenterVertically) {
            Text(context.getString(R.string.widget_habits_title), style = label(), modifier = GlanceModifier.defaultWeight())
            Text("$done / $total", style = mono(18.sp))
        }
        // up to five dots: done = success, open = surface-3 (never colour alone: the count is above)
        Row(GlanceModifier.padding(top = 4.dp, bottom = 6.dp)) {
            repeat(total.coerceAtMost(5)) { i ->
                Box(GlanceModifier.size(8.dp).background(if (i < done) Wc.success else Wc.surface3)) {}
                Spacer(GlanceModifier.width(4.dp))
            }
        }
        if (due.isEmpty()) {
            Text(context.getString(R.string.widget_habits_none), style = body(Wc.muted, 13.sp))
        } else {
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(due, itemId = { it.habit.id.hashCode().toLong() }) { card ->
                    val isDone = card.todayState == DayState.DONE || card.todayState == DayState.SKIPPED
                    val action = if (isDone) openApp(context, DeepLinks.HABITS)
                    else actionRunCallback<CompleteHabitAction>(actionParametersOf(CompleteHabitAction.KEY to card.habit.id))
                    Row(
                        GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(action)
                            .semantics {
                                contentDescription = context.getString(if (isDone) R.string.widget_habit_done_a11y else R.string.widget_habit_open_a11y, card.habit.name)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(ImageProvider(if (isDone) R.drawable.lrw_check_on else R.drawable.lrw_check_off), contentDescription = null, modifier = GlanceModifier.size(20.dp))
                        Spacer(GlanceModifier.width(8.dp))
                        Text(card.habit.name, style = body(if (isDone) Wc.muted else Wc.text), maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Widget tap → the same [HabitActions.complete] as the app button (same event, same XP). */
class CompleteHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[KEY] ?: return
        context.widgetDeps().actions().complete(id, HabitActions.Source.WIDGET)
    }

    companion object {
        val KEY = ActionParameters.Key<String>("habit_id")
    }
}

class HabitsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitsWidget()
}

// =============================================================================== quit counter

/** Quit counter (4×2) for a chosen quit tracker (configurable; defaults to the first one). */
class QuitWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val habits = context.widgetDeps().habits()
        provideContent {
            val chosen = currentState(HABIT_KEY)
            val o by habits.overview.collectAsState(initial = null)
            val quits = o?.cards.orEmpty().filter { it.habit.kind == HabitKind.NEGATIVE && !it.habit.archived && it.quit != null }
            val card = quits.firstOrNull { it.habit.id == chosen } ?: quits.firstOrNull()
            QuitContent(card, System.currentTimeMillis(), loading = o == null)
        }
    }

    companion object {
        val HABIT_KEY: Preferences.Key<String> = stringPreferencesKey("quit_habit_id")
    }
}

@Composable
private fun QuitContent(card: HabitCard?, renderedAt: Long, loading: Boolean) {
    val context = LocalContext.current
    val d = context.getString(R.string.widget_unit_d)
    val h = context.getString(R.string.widget_unit_h)
    if (card == null) {
        if (loading) { Box(GlanceModifier.fillMaxSize().widgetPanel()) { Text(context.getString(R.string.widget_loading), style = body(Wc.muted)) }; return }
        Box(GlanceModifier.fillMaxSize().widgetPanel().clickable(openApp(context, DeepLinks.HABITS)), contentAlignment = Alignment.CenterStart) {
            Text(context.getString(R.string.widget_quit_none), style = body(Wc.muted))
        }
        return
    }
    val q = card.quit!!
    // the counter moved on since the overview was computed: add the elapsed time
    val current = q.currentMillis
    val counter = daysHours(current, d, h)
    val best = daysHours(maxOf(q.bestMillis, current), d, h)
    val words = context.getString(R.string.widget_quit_a11y, card.habit.name, current / 86_400_000, (current / 3_600_000) % 24)
    Column(
        GlanceModifier.fillMaxSize().widgetPanel().clickable(openApp(context, DeepLinks.habit(card.habit.id))).semantics { contentDescription = words },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(context.getString(R.string.widget_clean_for, card.habit.name), style = label(), maxLines = 1)
        Text(counter, style = mono(24.sp, Wc.primary), maxLines = 1)
        Row(GlanceModifier.fillMaxWidth()) {
            Text(context.getString(R.string.widget_best, best), style = body(Wc.muted, 12.sp), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
            Text(
                context.getString(R.string.widget_updated, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(renderedAt))),
                style = body(Wc.muted, 11.sp), maxLines = 1,
            )
        }
    }
}

class QuitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuitWidget()
}
