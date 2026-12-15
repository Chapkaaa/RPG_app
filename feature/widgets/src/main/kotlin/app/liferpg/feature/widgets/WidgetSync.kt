package app.liferpg.feature.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.Keep
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.liferpg.core.data.di.ApplicationScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.notify.AppStartHook
import app.liferpg.core.data.notify.WidgetRefresher
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Redraws all three widgets. */
class WidgetsRefresher @Inject constructor(@param:ApplicationContext private val context: Context) : WidgetRefresher {
    override suspend fun refreshAll() {
        runCatching { HeroWidget().updateAll(context) }
        runCatching { HabitsWidget().updateAll(context) }
        runCatching { QuitWidget().updateAll(context) }
    }
}

/**
 * Widgets update on data change (hero / habits flows, debounced, while the process lives) and
 * periodically every 30 min (WorkManager) so the quit counter and "today" stay current.
 */
@OptIn(FlowPreview::class)
class WidgetsStartHook @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val game: GameRepository,
    private val habits: HabitsRepository,
    private val refresher: WidgetsRefresher,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AppStartHook {
    override fun onAppStart() {
        WidgetRefreshWorker.schedule(context)
        scope.launch {
            combine(
                game.hero.filterNotNull().map { h -> listOf(h.view.level, h.view.hp, h.view.xpIntoLevel, h.view.mood, h.view.title, h.today) },
                habits.overview.map { o -> o.today to o.cards.map { listOf(it.habit.id, it.habit.name, it.todayState, it.quitResetAt) } },
            ) { a, b -> a to b }
                .distinctUntilChanged()
                .drop(1) // first emission = state at start; the periodic job / launcher handles that
                .debounce(1_000)
                .collect { refresher.refreshAll() }
        }
    }
}

@HiltWorker
class WidgetRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val refresher: WidgetsRefresher,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { refresher.refreshAll(); return Result.success() }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("widget-refresh", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

@Keep
@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetsModule {
    @Binds @IntoSet abstract fun refresher(impl: WidgetsRefresher): WidgetRefresher
    @Binds @IntoSet abstract fun startHook(impl: WidgetsStartHook): AppStartHook
}

/** Picks the quit tracker shown by a Quit-counter widget (optional; reconfigurable by long-press). */
@dagger.hilt.android.AndroidEntryPoint
class QuitWidgetConfigActivity : ComponentActivity() {
    @Inject lateinit var habits: HabitsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // until something is picked, adding the widget is cancelled (configuration_optional skips this on Android 12+)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContent {
            LifeRpgTheme {
                val scope = rememberCoroutineScope()
                val quits by produceState(emptyList<Pair<String, String>>()) {
                    value = habits.overview.first().cards.filter { it.habit.kind == HabitKind.NEGATIVE && !it.habit.archived }.map { it.habit.id to it.habit.name }
                }
                LrScaffold(title = stringResource(R.string.widget_quit_pick), onBack = { finish() }) { pad ->
                    Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        if (quits.isEmpty()) Text(stringResource(R.string.widget_quit_none), style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.textMuted)
                        quits.forEach { (id, name) ->
                            LrListRow(name, leading = LrIcon.StatWil, onClick = {
                                scope.launch {
                                    val glanceId = GlanceAppWidgetManager(this@QuitWidgetConfigActivity).getGlanceIdBy(appWidgetId)
                                    updateAppWidgetState(this@QuitWidgetConfigActivity, PreferencesGlanceStateDefinition, glanceId) { it.toMutablePreferences().apply { set(QuitWidget.HABIT_KEY, id) } }
                                    QuitWidget().update(this@QuitWidgetConfigActivity, glanceId)
                                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                    finish()
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}
