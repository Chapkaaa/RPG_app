package app.liferpg.game

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Rarity { COMMON, RARE, EPIC, LEGENDARY }

enum class AchievementGroup { HABITS, QUITTING, TASKS, NOTES, FINANCE, HERO }

/**
 * Engine counters (maintained from events, see [GameEngine]) and module metrics (from
 * [MetricsObserved]) that achievement conditions read. Keys are stable strings.
 */
object Keys {
    // counters
    const val HABIT_COMPLETED = "habit.completed"
    const val HABIT_MAX_STREAK = "habit.maxStreak"
    const val PERFECT_DAYS = "day.perfect"
    const val PERFECT_STREAK_MAX = "day.perfectStreakMax"
    const val QUIT_MAX_CLEAN = "quit.maxClean"
    const val BACK_ON_HORSE = "quit.backOnHorse"
    const val TASKS_DONE = "task.completed"
    const val CLEAN_SLATE_DAYS = "task.cleanSlateDays"
    const val NOTES_CREATED = "note.created"
    const val DAILY_STREAK = "note.dailyStreak"
    const val DAILY_LAST = "note.dailyLast"
    const val DAILY_STREAK_MAX = "note.dailyStreakMax"
    const val TX_LOGGED = "tx.logged"
    const val TX_STREAK = "tx.dayStreak"
    const val TX_LAST = "tx.dayLast"
    const val TX_STREAK_MAX = "tx.dayStreakMax"
    const val GOALS_REACHED = "fin.goals"
    const val WAS_EXHAUSTED = "hp.wasExhausted"
    const val PHOENIX = "hp.phoenix"
    const val ACTIVE_DAYS = "active.days"
    const val COMEBACKS = "neon.comebacks"

    // module metrics (latest values reported by the app)
    const val M_HABITS_ACTIVE = "habits.active"
    const val M_HABITS_STATS = "habits.activeStats"
    const val M_TASKS_OVERDUE = "tasks.overdue"
    const val M_TASKS_MAX_SUBTASKS = "tasks.maxSubtasksDone"
    const val M_TASKS_MAX_IN_LIST = "tasks.maxDoneInList"
    const val M_NOTES = "notes.count"
    const val M_LINKS = "notes.links"
    const val M_WORDS = "notes.words"
    const val M_TAGS = "notes.tags"
    const val M_ACCOUNTS = "finance.accounts"
    const val M_CURRENCIES = "finance.currencies"
    const val M_BUDGET_MONTHS = "finance.allBudgetsKeptMonths"
    const val M_SLOTS_FILLED = "wardrobe.slotsFilled"
}

/** What a condition can look at: the state after the event, plus the engine's level curve and install day. */
class AchievementContext(val state: HeroState, val levels: Levels, val installDay: LocalDate) {
    fun c(key: String): Long = state.counters[key] ?: 0
    fun m(key: String): Long = state.metrics[key] ?: 0
    val level: Int get() = levels.levelFor(state.totalXp)
    fun statLevel(s: Stat): Int = levels.levelFor(state.statXp[s] ?: 0)
}

/**
 * One achievement as data. [measure] gives the current value (also shown as progress), the
 * achievement unlocks the first time measure ≥ [target]. Names and descriptions live in the UI
 * string resources, keyed by [id].
 */
class AchievementDef(
    val id: String,
    val number: Int,
    val group: AchievementGroup,
    val rarity: Rarity,
    val target: Long,
    val hidden: Boolean = false,
    val measure: (AchievementContext) -> Long,
)

object Achievements {
    private fun def(n: Int, id: String, g: AchievementGroup, r: Rarity, target: Long, hidden: Boolean = false, m: (AchievementContext) -> Long) =
        AchievementDef(id, n, g, r, target, hidden, m)

    private const val SLOTS = 9

    val all: List<AchievementDef> = listOf(
        // Habits
        def(1, "first_step", AchievementGroup.HABITS, Rarity.COMMON, 1) { it.c(Keys.HABIT_COMPLETED) },
        def(2, "week_warrior", AchievementGroup.HABITS, Rarity.COMMON, 7) { it.c(Keys.HABIT_MAX_STREAK) },
        def(3, "fortnight", AchievementGroup.HABITS, Rarity.RARE, 14) { it.c(Keys.HABIT_MAX_STREAK) },
        def(4, "iron_routine", AchievementGroup.HABITS, Rarity.RARE, 30) { it.c(Keys.HABIT_MAX_STREAK) },
        def(5, "centurion", AchievementGroup.HABITS, Rarity.EPIC, 100) { it.c(Keys.HABIT_MAX_STREAK) },
        def(6, "perfect_day", AchievementGroup.HABITS, Rarity.COMMON, 1) { it.c(Keys.PERFECT_DAYS) },
        def(7, "perfect_week", AchievementGroup.HABITS, Rarity.EPIC, 7) { it.c(Keys.PERFECT_STREAK_MAX) },
        def(8, "variety_pack", AchievementGroup.HABITS, Rarity.COMMON, 5) { if (it.m(Keys.M_HABITS_STATS) >= 3) it.m(Keys.M_HABITS_ACTIVE) else minOf(it.m(Keys.M_HABITS_ACTIVE), 4) },
        // Quitting
        def(9, "day_one", AchievementGroup.QUITTING, Rarity.COMMON, 1) { it.c(Keys.QUIT_MAX_CLEAN) },
        def(10, "three_days", AchievementGroup.QUITTING, Rarity.COMMON, 3) { it.c(Keys.QUIT_MAX_CLEAN) },
        def(11, "one_week_clean", AchievementGroup.QUITTING, Rarity.RARE, 7) { it.c(Keys.QUIT_MAX_CLEAN) },
        def(12, "two_weeks_clean", AchievementGroup.QUITTING, Rarity.RARE, 14) { it.c(Keys.QUIT_MAX_CLEAN) },
        def(13, "month_iron_will", AchievementGroup.QUITTING, Rarity.EPIC, 30) { it.c(Keys.QUIT_MAX_CLEAN) },
        def(14, "back_on_the_horse", AchievementGroup.QUITTING, Rarity.COMMON, 3, hidden = true) { it.c(Keys.BACK_ON_HORSE) },
        def(15, "ninety", AchievementGroup.QUITTING, Rarity.LEGENDARY, 90) { it.c(Keys.QUIT_MAX_CLEAN) },
        // Tasks
        def(16, "getting_things_done", AchievementGroup.TASKS, Rarity.COMMON, 1) { it.c(Keys.TASKS_DONE) },
        def(17, "ten_down", AchievementGroup.TASKS, Rarity.COMMON, 10) { it.c(Keys.TASKS_DONE) },
        def(18, "century_of_tasks", AchievementGroup.TASKS, Rarity.RARE, 100) { it.c(Keys.TASKS_DONE) },
        def(19, "divide_and_conquer", AchievementGroup.TASKS, Rarity.COMMON, 5) { it.m(Keys.M_TASKS_MAX_SUBTASKS) },
        def(20, "clean_slate", AchievementGroup.TASKS, Rarity.RARE, 7) { it.c(Keys.CLEAN_SLATE_DAYS) },
        def(21, "deep_project", AchievementGroup.TASKS, Rarity.RARE, 10) { it.m(Keys.M_TASKS_MAX_IN_LIST) },
        // Notes
        def(22, "first_entry", AchievementGroup.NOTES, Rarity.COMMON, 1) { it.c(Keys.NOTES_CREATED) },
        def(23, "diarist", AchievementGroup.NOTES, Rarity.RARE, 7) { it.c(Keys.DAILY_STREAK_MAX) },
        def(24, "knowledge_base", AchievementGroup.NOTES, Rarity.RARE, 50) { it.m(Keys.M_NOTES) },
        def(25, "connected", AchievementGroup.NOTES, Rarity.RARE, 25) { it.m(Keys.M_LINKS) },
        def(26, "wordsmith", AchievementGroup.NOTES, Rarity.EPIC, 10_000) { it.m(Keys.M_WORDS) },
        def(27, "tagger", AchievementGroup.NOTES, Rarity.COMMON, 10) { it.m(Keys.M_TAGS) },
        // Finance
        def(28, "first_transaction", AchievementGroup.FINANCE, Rarity.COMMON, 1) { it.c(Keys.TX_LOGGED) },
        def(29, "bookkeeper", AchievementGroup.FINANCE, Rarity.COMMON, 7) { it.c(Keys.TX_STREAK_MAX) },
        def(30, "on_budget", AchievementGroup.FINANCE, Rarity.RARE, 1) { it.m(Keys.M_BUDGET_MONTHS) },
        def(31, "saver", AchievementGroup.FINANCE, Rarity.RARE, 1) { it.c(Keys.GOALS_REACHED) },
        def(32, "multi_wallet", AchievementGroup.FINANCE, Rarity.COMMON, 3) { if (it.m(Keys.M_CURRENCIES) >= 2) it.m(Keys.M_ACCOUNTS) else minOf(it.m(Keys.M_ACCOUNTS), 2) },
        def(33, "financial_month", AchievementGroup.FINANCE, Rarity.EPIC, 30) { it.c(Keys.TX_STREAK_MAX) },
        // Hero
        def(34, "level_10", AchievementGroup.HERO, Rarity.RARE, 10) { it.level.toLong() },
        def(35, "level_20", AchievementGroup.HERO, Rarity.EPIC, 20) { it.level.toLong() },
        def(36, "fully_dressed", AchievementGroup.HERO, Rarity.RARE, SLOTS.toLong()) { it.m(Keys.M_SLOTS_FILLED) },
        def(37, "phoenix", AchievementGroup.HERO, Rarity.RARE, 1, hidden = true) { it.c(Keys.PHOENIX) },
        def(38, "balanced", AchievementGroup.HERO, Rarity.EPIC, 8) { ctx -> Stat.entries.minOf { ctx.statLevel(it) }.toLong() },
        def(39, "half_year_hero", AchievementGroup.HERO, Rarity.LEGENDARY, 120) { ctx ->
            val day = ctx.state.lastRolloverDay?.let { LocalDate.parse(it) } ?: ctx.installDay
            val days = ChronoUnit.DAYS.between(ctx.installDay, day) + 1
            val active = ctx.c(Keys.ACTIVE_DAYS)
            if (days >= 180) active else minOf(active, 119)
        },
    )

    val byId: Map<String, AchievementDef> = all.associateBy { it.id }

    fun xp(config: EconomyConfig, r: Rarity): Long = when (r) {
        Rarity.COMMON -> config.achievementXpCommon
        Rarity.RARE -> config.achievementXpRare
        Rarity.EPIC -> config.achievementXpEpic
        Rarity.LEGENDARY -> config.achievementXpLegendary
    }

    fun credits(config: EconomyConfig, r: Rarity): Long = when (r) {
        Rarity.COMMON -> config.achievementCrCommon
        Rarity.RARE -> config.achievementCrRare
        Rarity.EPIC -> config.achievementCrEpic
        Rarity.LEGENDARY -> config.achievementCrLegendary
    }

    /** Progress for the UI: current value clamped to the target. */
    fun progress(def: AchievementDef, ctx: AchievementContext): Pair<Long, Long> = def.measure(ctx).coerceIn(0, def.target) to def.target
}

/**
 * Current values of module-side facts (habits, tasks, notes, finance, wardrobe) reported by the
 * app when they change and at every day rollover. The engine keeps the latest value per key.
 */
@Serializable @SerialName("metrics")
data class MetricsObserved(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val metrics: Map<String, Long>,
) : GameEvent

/** Wardrobe slots (spec §4.5); the level each one opens at is in [EconomyConfig.slotUnlockLevels]. */
enum class WardrobeSlot { HEAD, FACE, TORSO, LEGS, FEET, ACCESSORY, BACK, AURA, BACKGROUND }
