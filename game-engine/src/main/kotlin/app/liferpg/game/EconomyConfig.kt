package app.liferpg.game

/**
 * EVERY number of the game economy lives here (spec §4). Rebalancing = editing these defaults;
 * the ledger is replayed, so history is re-scored with the new numbers.
 * Percentages are integers (100 = ×1.0) so the maths stays exact until the final rounding.
 */
data class EconomyConfig(
    // ---- levels (spec §4.2): cumulative XP for level L = factor · L², level = max(1, ⌊√(xp / factor)⌋)
    val levelXpFactor: Long = 40,
    val softCapLevel: Int = 50,

    // ---- base XP per difficulty
    val baseXp: Map<Difficulty, Long> = mapOf(
        Difficulty.TRIVIAL to 5, Difficulty.EASY to 10, Difficulty.MEDIUM to 20, Difficulty.HARD to 40,
    ),

    // ---- habits
    /** +2 % per previous consecutive completed period … */
    val streakBonusPercentPerPeriod: Int = 2,
    /** … capped at +50 %. */
    val streakBonusCapPercent: Int = 50,

    // ---- tasks
    val parentAllSubtasksBonusPercent: Int = 20,
    val overdueTaskPercent: Int = 50,

    // ---- notes (INT)
    val noteCreatedXp: Long = 5,
    val dailyNoteXp: Long = 10,
    val dailyNoteMinWords: Int = 50,
    /** Max base INT XP per day from notes. */
    val notesDailyCapXp: Long = 30,

    // ---- finance (WLT)
    val firstTransactionOfDayXp: Long = 5,
    val budgetKeptXp: Long = 30,
    val savingsGoalXp: Long = 100,

    // ---- credits
    val creditsPerXpPercent: Int = 50,

    // ---- anti-self-cheating daily soft cap
    val dailySoftCapXp: Long = 400,
    val overSoftCapPercent: Int = 25,

    // ---- HP / Vitality (spec §4.3)
    val hpMax: Int = 100,
    val hpStart: Int = 100,
    val missedHabitHp: Map<Difficulty, Int> = mapOf(
        Difficulty.TRIVIAL to 2, Difficulty.EASY to 4, Difficulty.MEDIUM to 8, Difficulty.HARD to 12,
    ),
    /** Linked-stat XP lost on a miss, as % of the base XP completion would have given. */
    val missedHabitStatXpPercent: Int = 50,
    val relapseHp: Map<RelapseSeverity, Int> = mapOf(RelapseSeverity.MINOR to 10, RelapseSeverity.MAJOR to 25),
    /** Relapse costs this × base XP of the habit's difficulty, on the linked stat. */
    val relapseStatXpMultiplier: Int = 5,
    val shakenDurationMillis: Long = 24L * 60 * 60 * 1000,
    val shakenXpPercent: Int = 75,
    /** +8 HP at rollover if the day had at least one positive action. */
    val hpRecoveryPerActiveDay: Int = 8,
    /** Completing a Hard habit/task gives +3 HP immediately. */
    val hardCompletionHp: Int = 3,
    val tiredBelowHp: Int = 30,
    val tiredXpPercent: Int = 85,
    val exhaustedXpPercent: Int = 50,
    val exhaustedRecoverAtHp: Int = 30,
    val energeticFromHp: Int = 70,

    // ---- inactivity decay
    /** A stat with no XP for this many days starts to decay … */
    val decayAfterDays: Int = 7,
    /** … by this % of its XP per day … */
    val decayPercentPerDay: Int = 2,
    /** … losing at most one level per this many days, never below level 1. */
    val decayWindowDays: Int = 7,

    // ---- forgiveness
    val restTokensPerWeek: Int = 1,
    /** No penalties during the first N game days after install. */
    val graceDays: Int = 3,

    // ---- negative habits: clean-day milestones (days → bonus XP; credits follow the normal rate)
    val cleanDayMilestoneXp: Map<Int, Long> = mapOf(
        1 to 10L, 3 to 20L, 7 to 40L, 14 to 60L, 30 to 100L, 60 to 150L, 90 to 200L, 180 to 300L, 365 to 500L,
    ),

    // ---- buffs
    val onFireAfterDays: Int = 7,
    val onFireXpPercent: Int = 110,

    // ---- visuals (spec §4.4): stat level thresholds that unlock avatar tiers 1..5
    val visualTierLevels: List<Int> = listOf(5, 10, 15, 20, 25),

    // ---- achievements (spec §11): reward by rarity
    /** false = unlock without XP/credits (lets rule tests measure one rule at a time). */
    val achievementRewards: Boolean = true,
    val achievementXpCommon: Long = 25,
    val achievementXpRare: Long = 75,
    val achievementXpEpic: Long = 200,
    val achievementXpLegendary: Long = 500,
    val achievementCrCommon: Long = 50,
    val achievementCrRare: Long = 150,
    val achievementCrEpic: Long = 400,
    val achievementCrLegendary: Long = 1_000,
    /** "Phoenix": back from Exhausted to this HP. */
    val phoenixHp: Int = 70,

    // ---- wardrobe slots open with hero level (follows the roadmap months)
    val slotUnlockLevels: Map<WardrobeSlot, Int> = mapOf(
        WardrobeSlot.HEAD to 1, WardrobeSlot.TORSO to 1, WardrobeSlot.LEGS to 1, WardrobeSlot.FEET to 1,
        WardrobeSlot.FACE to 10, WardrobeSlot.ACCESSORY to 10, WardrobeSlot.BACK to 13,
        WardrobeSlot.AURA to 16, WardrobeSlot.BACKGROUND to 19,
    ),

    // ---- Hero sheet roadmap (spec §4.6), data-driven
    val roadmap: List<RoadmapStep> = DefaultRoadmap,

    // ---- Neon City (0.7): forgiveness + comeback, city/Static, surprises
    val comeback: ComebackConfig = ComebackConfig(),
    val city: CityConfig = CityConfig(),
    val surprise: SurpriseConfig = SurpriseConfig(),
    val character: CharacterConfig = CharacterConfig(),
    val quest: QuestConfig = QuestConfig(),
    val consumables: ConsumableConfig = ConsumableConfig(),
) {
    fun base(d: Difficulty): Long = baseXp.getValue(d)
}

/**
 * "Don't miss twice" (spec § 7.1, applies to everyone and to all history) and the comeback
 * quest (spec § 7.2, only after the character is created).
 */
data class ComebackConfig(
    /** First miss of a strict habit right after a done period ("crack"): this % of the normal penalty. */
    val missTwiceFirstPercent: Int = 25,
    /** The crack pauses the habit's streak instead of resetting it; the second miss in a row resets. */
    val missTwicePreservesStreak: Boolean = true,
    /** Offer a comeback quest when HP falls below this. */
    val offerBelowHp: Int = 30,
    /** … or after this many closed days in a row without any action. */
    val offerAfterInactiveDays: Int = 2,
    /** Rewards: HP now (replaces that day's normal recovery), Static, hero XP (bypasses buffs and the soft cap). */
    val rewardHp: Int = 15,
    val rewardStatic: Int = -15,
    val rewardXp: Long = 20,
)

/** Neon City state numbers (spec § 3). Static is 0–100 and only narrative: it never changes XP. */
data class CityConfig(
    val staticMax: Int = 100,
    val staticStart: Map<Origin, Int> = mapOf(
        Origin.CLEAN_SLATE to 30, Origin.AFTER_FALL to 60, Origin.NIGHT_SHIFT to 40, Origin.VETERAN to 20,
    ),
    val staticRelapse: Map<RelapseSeverity, Int> = mapOf(RelapseSeverity.MINOR to 12, RelapseSeverity.MAJOR to 25),
    val staticStrictMiss: Int = 3,
    val staticCrack: Int = 1,
    val staticIdleDay: Int = 5,
    val staticActiveDay: Int = -4,
    val staticLowHpDay: Int = 2,
    val staticLowHpBelow: Int = 30,
    val staticBossDefeated: Int = -10,
    /** Rebuild tier of a district = floor(level(statXpEver) / this) (spec § 3.2). */
    val districtLevelsPerTier: Int = 3,
    /** Light: median of the last [lightWindowDays] daily energies is the district's own norm, never below [lightFloor] base XP. */
    val lightWindowDays: Int = 28,
    val lightFloor: Long = 10,
    /** Light = EMA over this many days of (energy / norm), 0–100 %. */
    val lightEmaDays: Int = 7,
    /** Below this a district is dim (NPC worry, spec § 3.2); at or above [lightGiftAt] for [lightGiftDays] closed days in a row the NPC gives a chest. */
    val lightDimBelow: Int = 25,
    val lightGiftAt: Int = 70,
    val lightGiftDays: Int = 7,
    /** NPC gifts / anniversaries (spec § 8): vow votes, signing anniversary day, total actions. */
    val giftVowVotes: Long = 30,
    val anniversaryDay: Long = 100,
    val anniversaryActions: Long = 1_000,
)

/** Pleasant surprises (spec § 8). Deterministic: rolled from the legend seed and the event id. */
data class SurpriseConfig(
    val critPercent: Int = 6,
    /** XP multiplier of a critical hit, in % (200 = ×2). */
    val critMultiplierPercent: Int = 200,
    val critsPerDayMax: Int = 3,
    /** Chest drop from a Hard habit/task (after the legend), %. */
    val hardChestPercent: Int = 8,
    /** Loot table of a chest, cumulative bands out of 100: credits, consumable, wardrobe voucher, rest = shard. */
    val lootCreditsBand: Int = 60,
    val lootConsumableBand: Int = 85,
    val lootVoucherBand: Int = 97,
    val lootCreditsMin: Long = 50,
    val lootCreditsMax: Long = 200,
    /** Voucher rarity bands out of 100 (COMMON, RARE, rest EPIC); legendary only from shards. */
    val voucherCommonBand: Int = 60,
    val voucherRareBand: Int = 90,
    val shardsForLegendary: Int = 5,
)

/** Weekly quest board (spec § 5). Tier lists are Bronze, Silver, Gold. */
data class QuestConfig(
    val boardOffers: Int = 5,
    val reserveOffers: Int = 3,
    val acceptMax: Int = 3,
    val rerollsPerWeek: Int = 1,
    /** ISO day of week (1 = Monday) until which cards can be accepted, inclusive. */
    val acceptUntilDayOfWeek: Int = 4,
    val baselineWeeks: Int = 4,
    val boardMinTarget: Int = 2,
    val tierPercent: List<Int> = listOf(100, 125, 150),
    val tierMinIncrement: List<Int> = listOf(0, 1, 2),
    val tierXp: List<Long> = listOf(30, 60, 100),
    val tierCredits: List<Long> = listOf(20, 45, 80),
    val goldChestPercent: Int = 35,
    /** Night shift origin: targets at this % for the first days after signing (spec § 2.3). */
    val nightShiftTargetPercent: Int = 80,
    val nightShiftDays: Int = 28,
)

/** Consumables (spec § 8.1): prices in CR, holding limits, effects. */
data class ConsumableConfig(
    val prices: Map<String, Long> = mapOf(Items.FREEZE to 300, Items.POTION to 200, Items.FOCUS to 250, Items.REROLL to 150),
    /** Most that can be held; buying past it is refused, a chest gives credits instead. */
    val maxHeld: Map<String, Int> = mapOf(Items.FREEZE to 2),
    val potionHp: Int = 20,
    val focusXpPercent: Int = 110,
    /** Credits a chest gives instead of an item already at its limit. */
    val overflowCredits: Long = 100,
)

/** Character creation (spec § 1.2, § 2.2): thresholds for recommendations and vows. */
data class CharacterConfig(
    /** "Veteran" is recommended above any of these. */
    val veteranMinDays: Int = 60,
    val veteranMinHabits: Int = 30,
    val veteranMinTasksDone: Int = 500,
    /** "After the fall": the last 14 days earned less than this % of the best 14-day stretch (with ≥ [afterFallMinDays] of history). */
    val afterFallWindowDays: Int = 14,
    val afterFallBelowPercent: Int = 50,
    val afterFallMinDays: Int = 30,
    /** Vow suggestions: the N most-done live habits over the window. */
    val vowCandidates: Int = 10,
    val vowWindowDays: Int = 28,
    val vowsMax: Int = 3,
    /** Endowed progress: completions in the last N days count as starting votes. */
    val startingVotesDays: Int = 30,
    val shadowsMax: Int = 2,
    val horizonMonths: List<Int> = listOf(3, 6, 12),
    val holdToSignMillis: Long = 2_000,
)

/** Unlock labels on the roadmap; UI localises them. */
enum class Unlock {
    SLOTS_TORSO_LEGS_FEET, FIRST_RARE_ITEM, FIRST_VISUAL_TIER,
    SLOTS_FACE_ACCESSORY, TITLE_OPERATIVE, STREAK_30_MILESTONE,
    SLOT_BACK, FIRST_EPIC_ITEM, SECOND_VISUAL_TIERS,
    SLOT_AURA, TITLE_VETERAN_COSMETIC,
    SLOT_BACKGROUND, TITLE_ELITE, LEGENDARY_GEAR,
    FULL_WARDROBE, SEASON_RECAP,
}

data class RoadmapStep(val month: Int, val targetLevel: Int, val unlocks: List<Unlock>)

val DefaultRoadmap: List<RoadmapStep> = listOf(
    RoadmapStep(1, 9, listOf(Unlock.SLOTS_TORSO_LEGS_FEET, Unlock.FIRST_RARE_ITEM, Unlock.FIRST_VISUAL_TIER)),
    RoadmapStep(2, 12, listOf(Unlock.SLOTS_FACE_ACCESSORY, Unlock.TITLE_OPERATIVE, Unlock.STREAK_30_MILESTONE)),
    RoadmapStep(3, 15, listOf(Unlock.SLOT_BACK, Unlock.FIRST_EPIC_ITEM, Unlock.SECOND_VISUAL_TIERS)),
    RoadmapStep(4, 18, listOf(Unlock.SLOT_AURA, Unlock.TITLE_VETERAN_COSMETIC)),
    RoadmapStep(5, 20, listOf(Unlock.SLOT_BACKGROUND, Unlock.TITLE_ELITE, Unlock.LEGENDARY_GEAR)),
    RoadmapStep(6, 22, listOf(Unlock.FULL_WARDROBE, Unlock.SEASON_RECAP)),
)
