package app.liferpg.core.data.game

import app.liferpg.game.EconomyConfig
import app.liferpg.game.Effect
import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import app.liferpg.game.HeroState
import app.liferpg.game.HeroTitle
import app.liferpg.game.HeroView
import app.liferpg.game.Levels
import app.liferpg.game.RoadmapProgress
import app.liferpg.game.StatInsight
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** What hero UI observes: the derived view plus the raw state, computed at [nowMillis]. */
data class HeroSnapshot(
    val view: HeroView,
    val state: HeroState,
    val today: LocalDate,
    val installDay: LocalDate,
    val nowMillis: Long,
    val ledgerSize: Long,
)

/** A short game toast for the tools (Neon City, spec § 1.1): live play only, never on replays. */
sealed interface GameToast {
    data class Crit(val xp: Long) : GameToast
    data object ComebackDone : GameToast
    /** Weekly quest progress "Quest: 3/5". */
    data class Quest(val progress: Long, val target: Long) : GameToast
    data object ChestDropped : GameToast
}

/** A level-up worth a one-time celebration (shown once per level, never on replays). */
data class Celebration(val level: Int, val title: HeroTitle)

/** id + timestamp + game day for a new event (debug-clock aware). */
data class EventStamp(val id: String, val occurredAt: Long, val day: String)

/**
 * Closes a game day for one feature module (Phase 2: habits emit HabitMissed / CleanDayElapsed).
 * Registered with Hilt `@IntoSet`.
 */
interface RolloverContributor {
    suspend fun eventsForClosedDay(day: LocalDate, clock: GameClock, newId: (Long) -> String): List<GameEvent>

    /** true/false if this module knows whether every scheduled habit was done; null = no opinion. */
    suspend fun allHabitsDone(day: LocalDate): Boolean? = null
}

/**
 * Runs after every catch-up, outside the ledger lock, so a module can reconcile its own events
 * (Finance: budgets kept at month end). Registered with Hilt `@IntoSet`.
 */
interface CatchUpListener {
    suspend fun afterCatchUp()
}

/** The only door to the game ledger. UI never touches Room or the engine directly. */
interface GameRepository {
    val config: EconomyConfig
    val levels: Levels
    val hero: StateFlow<HeroSnapshot?>
    val celebrations: SharedFlow<Celebration>
    /** Achievement ids unlocked just now (live play only; each id is announced once, ever). */
    val achievementUnlocks: SharedFlow<String>
    /** Neon City toasts (crit, comeback) from live play. */
    val gameToasts: SharedFlow<GameToast>

    suspend fun stamp(atMillis: Long? = null): EventStamp
    suspend fun clock(): GameClock
    suspend fun record(event: GameEvent)

    /** Undo: soft-deletes the event and replays the hero. */
    suspend fun retract(eventId: String)

    /** Records several events under one lock (one replay at most). Duplicate ids are ignored. */
    suspend fun recordAll(events: List<GameEvent>)

    /**
     * Atomically soft-deletes [retract] and records [add], then replays once. Used when a fact
     * changes history (e.g. a relapse logged in the past invalidates later clean-day rewards).
     */
    suspend fun replace(retract: Collection<String>, add: List<GameEvent>)

    /** Live ledger events of one type (`GameEvent.typeTag`) on or after [fromDay]. */
    suspend fun liveEvents(typeTag: String, fromDay: String): List<GameEvent>

    /**
     * Start of the current hero's history: install time, or the last hero reset. Modules that
     * reconcile rewards from their own data ignore facts older than this.
     */
    suspend fun epochMillis(): Long

    /** Closes every game day that ended since the last rollover (phone off, app not opened …). */
    suspend fun catchUp(): Int

    /** Recomputes the view at the current time (buff expiry etc.). */
    suspend fun refresh()

    fun recentEffects(limit: Int): Flow<List<Effect>>
    suspend fun insights(windowDays: Int): List<StatInsight>
    /** Ledger effects on or after [fromDay] (Stats screen). */
    suspend fun effectsSince(fromDay: String): List<Effect>
    suspend fun roadmap(): RoadmapProgress
    suspend fun rebuild()

    /** Debug / danger zone: wipes the ledger (install date and settings stay). */
    suspend fun resetHero()
}
