package app.liferpg.core.data.neon

import app.liferpg.core.data.habits.DayState
import app.liferpg.core.data.habits.Habit
import app.liferpg.core.data.habits.HabitEntry
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitRules
import app.liferpg.core.data.tasks.Task
import app.liferpg.game.CharacterConfig
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.Origin
import app.liferpg.game.Stat
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The eight shadows (spec § 2.2 step 5). Ids are stable; labels are short factual names in
 * strings (owner-reviewed, see project-kit/copy/NEON_CITY_COPY_TODO.md). [keywords] (lower-case,
 * uk + en stems) highlight a shadow when a quit tracker or an often-missed habit is named like it.
 */
enum class Shadow(val id: String, val keywords: List<String>) {
    SCROLL("scroll", listOf("скрол", "соцмереж", "телефон", "інстаграм", "тікток", "youtube", "ютуб", "scroll", "phone", "social", "tiktok", "instagram")),
    DELAY("delay", listOf("відклад", "прокраст", "procrast", "delay", "later")),
    SLEEP("sleep", listOf("сон", "спати", "лягати", "ліжк", "sleep", "bed", "night")),
    SPENDING("spending", listOf("витрат", "покуп", "шопінг", "гроші", "spend", "shop", "buy", "money")),
    SUGAR("sugar", listOf("солодк", "цукор", "фастфуд", "їжа", "sugar", "sweet", "junk", "food", "snack")),
    SUBSTANCE("substance", listOf("курі", "сигарет", "вейп", "алкогол", "пиво", "вино", "smok", "cigar", "vape", "alcohol", "beer", "wine", "drink")),
    GAMES("games", listOf("ігри", "гра", "серіал", "game", "gaming", "series", "netflix")),
    CHAOS("chaos", listOf("безлад", "хаос", "прибир", "mess", "chaos", "clutter", "clean"));

    companion object {
        fun byId(id: String): Shadow? = entries.firstOrNull { it.id == id }
    }
}

/** A habit offered for a vow, with its live completions and endowed votes. */
data class VowCandidate(val habit: Habit, val doneInWindow: Int, val startingVotes: Long)

/** Everything the character-creation screens show and recommend (spec § 1.2, § 2.2). */
data class CharacterScan(
    val daysOfHistory: Int,
    val activeHabits: Int,
    val quitTrackers: Int,
    val tasksDone: Int,
    val notes: Int,
    val longestStreak: Int,
    val actions: Int,
    val strongestStat: Stat?,
    val isNewUser: Boolean,
    val recommendedOrigin: Origin,
    /** null = Harmony. */
    val recommendedClass: Stat?,
    val suggestedShadows: List<Shadow>,
    val vowCandidates: List<VowCandidate>,
    /** Every live positive habit, for search. */
    val allHabits: List<VowCandidate>,
)

object CharacterScanner {
    /** Reasons that count as an action for the history summary. */
    private val ACTION_KINDS = setOf(EffectKind.XP)

    fun scan(
        today: LocalDate,
        installDay: LocalDate,
        statXp: Map<Stat, Long>,
        habits: List<Habit>,
        entries: List<HabitEntry>,
        tasks: List<Task>,
        notes: Int,
        effects: List<Effect>,
        cfg: CharacterConfig,
    ): CharacterScan {
        val days = (ChronoUnit.DAYS.between(installDay, today) + 1).toInt().coerceAtLeast(1)
        val live = habits.filter { !it.archived }
        val positive = live.filter { it.kind == HabitKind.POSITIVE }
        val byHabit = entries.groupBy { it.habitId }
        val tasksDone = tasks.count { it.done }
        val longest = positive.maxOfOrNull { h ->
            HabitRules.streaks(h, byHabit[h.id].orEmpty().associateBy { it.day }, today).best
        } ?: 0
        val actions = effects.filter { it.kind in ACTION_KINDS && it.amount > 0 }.distinctBy { it.eventId }.size
        val strongest = statXp.filterValues { it > 0 }.maxByOrNull { it.value }?.key

        // --- origin
        val xpByDay = effects.filter { it.kind == EffectKind.XP }.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.amount } }
        fun windowXp(end: LocalDate): Long = (0 until cfg.afterFallWindowDays).sumOf { xpByDay[end.minusDays(it.toLong()).toString()] ?: 0L }
        val recent = windowXp(today)
        var bestWindow = 0L
        var d = installDay.plusDays(cfg.afterFallWindowDays - 1L)
        while (d.isBefore(today.minusDays(cfg.afterFallWindowDays.toLong()))) { bestWindow = maxOf(bestWindow, windowXp(d)); d = d.plusDays(1) }
        val origin = when {
            days > cfg.veteranMinDays || live.size > cfg.veteranMinHabits || tasksDone > cfg.veteranMinTasksDone -> Origin.VETERAN
            days >= cfg.afterFallMinDays && bestWindow > 0 && recent * 100 < bestWindow * cfg.afterFallBelowPercent -> Origin.AFTER_FALL
            else -> Origin.CLEAN_SLATE
        }

        // --- class: the strongest stat; Harmony when nothing stands out (top < 1.2 × second)
        val sorted = Stat.entries.map { it to (statXp[it] ?: 0L) }.sortedByDescending { it.second }
        val klass = when {
            sorted[0].second <= 0 -> null
            sorted[0].second * 10 < sorted[1].second * 12 -> null
            else -> sorted[0].first
        }

        // --- shadows: quit trackers and the most-missed habits named like a shadow
        val windowStart = today.minusDays(cfg.vowWindowDays.toLong())
        val missed = positive.sortedByDescending { h -> byHabit[h.id].orEmpty().count { it.state == DayState.FAILED && it.day.isAfter(windowStart) } }.take(5)
        val names = (live.filter { it.kind == HabitKind.NEGATIVE } + missed).map { it.name.lowercase() }
        val shadows = Shadow.entries.filter { s -> names.any { n -> s.keywords.any { it in n } } }.take(cfg.shadowsMax)

        // --- vows
        fun candidate(h: Habit): VowCandidate {
            val done = byHabit[h.id].orEmpty().filter { it.state == DayState.DONE }
            return VowCandidate(
                h,
                doneInWindow = done.count { it.day.isAfter(windowStart) },
                startingVotes = done.count { it.day.isAfter(today.minusDays(cfg.startingVotesDays.toLong())) }.toLong(),
            )
        }
        val all = positive.map(::candidate)
        val top = all.filter { it.doneInWindow > 0 }
            .sortedWith(compareByDescending<VowCandidate> { it.doneInWindow }.thenByDescending { klass != null && klass in it.habit.allStats() }.thenBy { it.habit.name.lowercase() })
            .take(cfg.vowCandidates)

        return CharacterScan(
            daysOfHistory = days, activeHabits = positive.size, quitTrackers = live.count { it.kind == HabitKind.NEGATIVE },
            tasksDone = tasksDone, notes = notes, longestStreak = longest, actions = actions,
            strongestStat = strongest, isNewUser = actions == 0 && positive.isEmpty(),
            recommendedOrigin = origin, recommendedClass = klass, suggestedShadows = shadows,
            vowCandidates = top, allHabits = all.sortedBy { it.habit.name.lowercase() },
        )
    }

    private fun Habit.allStats(): List<Stat> = app.liferpg.game.statsOf(stat, stats)
}
