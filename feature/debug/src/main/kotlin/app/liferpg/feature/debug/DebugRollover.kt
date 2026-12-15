package app.liferpg.feature.debug

import android.content.Context
import androidx.core.content.edit
import app.liferpg.core.data.game.RolloverContributor
import app.liferpg.game.Difficulty
import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import app.liferpg.game.HabitMissed
import app.liferpg.game.Stat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Debug switches that shape fast-forwarded days (stored synchronously; off by default). */
@Singleton
class DebugFlags @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("debug_panel", Context.MODE_PRIVATE)
    var allHabitsDone: Boolean
        get() = prefs.getBoolean("all_done", false)
        set(v) = prefs.edit { putBoolean("all_done", v) }
    var autoMiss: Boolean
        get() = prefs.getBoolean("auto_miss", false)
        set(v) = prefs.edit { putBoolean("auto_miss", v) }
}

/**
 * Stands in for the habits module (Phase 2) while testing: when enabled, every closed day
 * reports "all habits done" (On fire) and/or a missed Medium habit (HP and STR degradation).
 */
class DebugRolloverContributor @Inject constructor(private val flags: DebugFlags) : RolloverContributor {
    override suspend fun eventsForClosedDay(day: LocalDate, clock: GameClock, newId: (Long) -> String): List<GameEvent> {
        if (!flags.autoMiss) return emptyList()
        val t = clock.closingStamp(day)
        return listOf(HabitMissed(newId(t), t, day.toString(), "debug-habit", "Debug habit", Stat.STR, Difficulty.MEDIUM))
    }

    override suspend fun allHabitsDone(day: LocalDate): Boolean? = if (flags.allHabitsDone) true else null
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DebugModule {
    @Binds @IntoSet
    abstract fun rollover(impl: DebugRolloverContributor): app.liferpg.core.data.game.RolloverContributor
}
