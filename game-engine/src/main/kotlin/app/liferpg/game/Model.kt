package app.liferpg.game

import kotlinx.serialization.Serializable

/** The five hero stats (spec §4.1). */
@Serializable
enum class Stat { STR, INT, DIS, WLT, WIL }

/** Difficulty picked per habit/task; maps to base XP in [EconomyConfig.baseXp]. */
@Serializable
enum class Difficulty { TRIVIAL, EASY, MEDIUM, HARD }

/** Severity set on a negative habit; maps to HP loss in [EconomyConfig.relapseHp]. */
@Serializable
enum class RelapseSeverity { MINOR, MAJOR }

/** Hero mood from HP (spec §4.4): energetic ≥ 70, tired < 30, exhausted after hitting 0 until ≥ 30. */
enum class Mood { ENERGETIC, NORMAL, TIRED, EXHAUSTED }

/** Titles by hero level (spec §4.4). UI localises. */
enum class HeroTitle(val fromLevel: Int) {
    ROOKIE(1), RUNNER(5), OPERATIVE(10), VETERAN(15), ELITE(20), LEGEND(25);

    companion object {
        fun forLevel(level: Int): HeroTitle = entries.last { level >= it.fromLevel }
    }
}

/** Active modifiers shown on the Hero sheet. */
@Serializable
enum class Buff {
    /** Debuff for 24 h after a relapse: XP gains ×0.75. */
    SHAKEN,
    /** HP < 30: XP ×0.85. */
    TIRED,
    /** HP hit 0: XP ×0.5, no credits, until HP ≥ 30. */
    EXHAUSTED,
    /** 7-day all-habits-done streak: XP ×1.10. */
    ON_FIRE,
}
