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

    // ---- Neon City (0.7)
    /** The signed character; null = not created yet (the story layer is off). */
    val legend: Legend? = null,
    /** Votes per vow id (spec § 2.5): +1 for every completion of one of the vow's habits after signing. */
    val vowVotes: Map<String, Long> = emptyMap(),
    /** Static, 0–100 (spec § 3.3). Narrative only. */
    val staticCharge: Int = 0,
    /** The open comeback quest, if any (spec § 7.2). */
    val comeback: ComebackState? = null,
    /** Day on which a comeback reward already restored HP (that day's normal recovery is skipped). */
    val comebackHpDay: String? = null,
    /** Strict misses in a row per habit since its last completion; absent = never completed (spec § 7.1). */
    val missStreaks: Map<String, Int> = emptyMap(),
    /** Closed days in a row without a positive action (after the legend). */
    val idleDays: Int = 0,
    /** Critical hits on [critDay] (daily limit). */
    val critDay: String? = null,
    val critsToday: Int = 0,
    /** Weekly quest board of the current ISO week (spec § 5). */
    val board: WeekBoard? = null,
    /** Template ids of the previous week's board (no repeat two weeks in a row). */
    val lastBoardTemplates: Set<String> = emptySet(),
    /** Quest-metric counts: current week + up to 4 closed weeks (baselines). Counted from all history. */
    val tally: WeekTally? = null,
    val pastTallies: List<WeekTally> = emptyList(),
    /** Unopened chests. */
    val chests: List<Chest> = emptyList(),
    /** Consumables and wardrobe vouchers by id ([Items]). Never below 0. */
    val inventory: Map<String, Int> = emptyMap(),
    val shards: Int = 0,
    val potionDay: String? = null,
    /** Focus scroll: +XP for [focusStat] on [focusDay]. */
    val focusDay: String? = null,
    val focusStat: Stat? = null,

    /** Stat XP ever earned (never lowered by penalties or decay); drives the district rebuild tier (spec § 3.2). */
    val statXpEver: Map<Stat, Long> = emptyMap(),
    /** Base XP (before modifiers) gained on [energyDay]; moved into [energyHistory] when that day closes. */
    val energyToday: Map<Stat, Long> = emptyMap(),
    val energyDay: String? = null,
    /** Daily base XP per stat, newest last, at most `lightWindowDays` closed days (vacation days skipped). */
    val energyHistory: Map<Stat, List<Long>> = emptyMap(),
    /** EMA of (energy / norm) in permille per stat; absent = not measured yet (counts as fully lit). */
    val lightEma: Map<Stat, Int> = emptyMap(),
    /** Consecutive closed days with light ≥ gift threshold after the legend, per stat. */
    val litDays: Map<Stat, Int> = emptyMap(),
    /** NPC gifts already given (ids), so a milestone pays once. */
    val gifts: Set<String> = emptySet(),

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
