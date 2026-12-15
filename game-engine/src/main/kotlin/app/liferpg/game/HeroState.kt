package app.liferpg.game

import kotlinx.serialization.Serializable

/**
 * Everything the rules need to process the next event. Derived from the ledger by replay and
 * cached as a snapshot; never edited directly. All days are ISO game-day strings.
 */
@Serializable
data class HeroState(
    val totalXp: Long = 0,
    val statXp: Map<Stat, Long> = Stat.entries.associateWith { 0L },
    val hp: Int,
    val credits: Long = 0,

    /** Latched at HP 0, cleared when HP ≥ exhaustedRecoverAtHp. */
    val exhausted: Boolean = false,
    /** XP gains with occurredAt before this are ×shaken. */
    val shakenUntil: Long = 0,
    /** Consecutive closed days with all scheduled habits done. */
    val allHabitsStreak: Int = 0,

    val restTokens: Int = 0,
    val restTokenWeek: String? = null,

    /** Last game day closed by a DayRollover. */
    val lastRolloverDay: String? = null,

    /** Daily soft-cap bookkeeping. */
    val xpDay: String? = null,
    val xpToday: Long = 0,
    /** Notes INT cap bookkeeping (base XP). */
    val notesDay: String? = null,
    val notesBaseToday: Long = 0,
    val lastDailyNoteDay: String? = null,
    val lastTransactionRewardDay: String? = null,
    /** Last game day with a positive action (for HP recovery). */
    val lastPositiveDay: String? = null,

    /** Last game day each stat gained XP (inactivity decay). */
    val statLastGainDay: Map<Stat, String> = emptyMap(),
    /** Decay window per stat: start day + level at start (max one level lost per window). */
    val decayWindows: Map<Stat, DecayWindow> = emptyMap(),

    /** Misses waiting for their day's rollover (rest token picks the most expensive). */
    val pendingMisses: List<PendingMiss> = emptyList(),
    /** Recent applied miss penalties, refundable with a manual rest token. */
    val refundableMisses: List<AppliedMiss> = emptyList(),

    val vacations: List<DayRange> = emptyList(),

    /** Achievement counters maintained from events ([Keys]). */
    val counters: Map<String, Long> = emptyMap(),
    /** Latest module metrics ([MetricsObserved]). */
    val metrics: Map<String, Long> = emptyMap(),
    /** Unlocked achievements: id → game day. An id is never unlocked twice. */
    val unlocked: Map<String, String> = emptyMap(),
    /** Quit habits with a relapse not yet followed by a clean day ("Back on the Horse"). */
    val relapsedHabits: Set<String> = emptySet(),

    /** Last processed event; a new event sorting before it forces a full replay. */
    val lastKey: EventKey? = null,
    val eventCount: Long = 0,
)

@Serializable
data class DecayWindow(val startDay: String, val startLevel: Int)

@Serializable
data class PendingMiss(
    val eventId: String,
    val occurredAt: Long,
    val day: String,
    val habitId: String,
    val habitName: String,
    val stat: Stat,
    val difficulty: Difficulty,
    val explicit: Boolean,
    val stats: List<Stat> = emptyList(),
)

@Serializable
data class AppliedMiss(
    val eventId: String, val day: String, val hp: Int, val stat: Stat, val statXp: Long, val habitName: String,
    /** Stat XP lost per stat when the habit counts for several; empty = all of [statXp] from [stat]. */
    val lostByStat: Map<Stat, Long> = emptyMap(),
)

@Serializable
data class DayRange(val from: String, val to: String) {
    fun contains(day: String): Boolean = day >= from && day <= to
}

/** Read-only view for UI: levels, progress, mood, buffs, tiers. */
data class HeroView(
    val level: Int,
    val totalXp: Long,
    val xpIntoLevel: Long,
    val xpForNextLevel: Long,
    val title: HeroTitle,
    val hp: Int,
    val credits: Long,
    val mood: Mood,
    val buffs: List<ActiveBuff>,
    val stats: Map<Stat, StatView>,
    val restTokens: Int,
    val onVacation: Boolean,
)

data class ActiveBuff(val buff: Buff, val xpPercent: Int, val untilMillis: Long?)

data class StatView(val xp: Long, val level: Int, val xpIntoLevel: Long, val xpForNextLevel: Long, val visualTier: Int)
