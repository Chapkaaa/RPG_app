package app.liferpg.game

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * "Why did I grow" (spec §4.4): per stat, over the last [windowDays], the level change, the net
 * XP and the top source (habit / task / note …) with its count and latest streak.
 * Example rendering: "Strength +3 this month — Push-ups, 14 days in a row".
 */
data class StatInsight(
    val stat: Stat,
    val windowDays: Int,
    val levelDelta: Int,
    val netXp: Long,
    val topSourceName: String?,
    val topSourceReason: Reason?,
    val topSourceCount: Int,
    /** Latest streak of the top source if it is a habit (from HABIT_COMPLETED effects). */
    val topSourceStreak: Long?,
)

object Insights {
    /**
     * @param effects any effects (older ones are ignored); typically the last [windowDays] of the ledger.
     * @param currentStatXp stat XP now (to derive the level at the window start).
     */
    fun compute(
        effects: List<Effect>,
        today: LocalDate,
        windowDays: Int,
        currentStatXp: Map<Stat, Long>,
        levels: Levels,
    ): List<StatInsight> {
        val from = today.minusDays(windowDays.toLong() - 1).toString()
        val inWindow = effects.filter { it.kind == EffectKind.STAT_XP && it.day >= from && it.day <= today.toString() }
        return Stat.entries.map { stat ->
            val mine = inWindow.filter { it.stat == stat }
            val net = mine.sumOf { it.amount }
            val now = currentStatXp[stat] ?: 0
            val levelDelta = levels.levelFor(now) - levels.levelFor((now - net).coerceAtLeast(0))
            val bySource = mine.filter { it.amount > 0 && it.sourceName != null }
                .groupBy { (it.sourceId ?: it.sourceName) to it.reason }
            val top = bySource.maxByOrNull { (_, list) -> list.sumOf { it.amount } }
            val topList = top?.value.orEmpty()
            val streak = topList.filter { it.reason == Reason.HABIT_COMPLETED }.maxByOrNull { it.occurredAt }?.value
            StatInsight(
                stat = stat,
                windowDays = windowDays,
                levelDelta = levelDelta,
                netXp = net,
                topSourceName = topList.firstOrNull()?.sourceName,
                topSourceReason = top?.key?.second,
                topSourceCount = topList.size,
                topSourceStreak = streak,
            )
        }
    }
}

/** Where the hero is on the six-month roadmap (spec §4.6). */
data class RoadmapProgress(
    /** 1-based month since install (capped at the last step). */
    val currentMonth: Int,
    val daysSinceInstall: Long,
    val steps: List<RoadmapStepState>,
)

data class RoadmapStepState(val step: RoadmapStep, val reached: Boolean, val isCurrent: Boolean)

object Roadmap {
    fun progress(config: EconomyConfig, installDay: LocalDate, today: LocalDate, heroLevel: Int): RoadmapProgress {
        val days = ChronoUnit.DAYS.between(installDay, today).coerceAtLeast(0)
        val month = (days / 30 + 1).toInt().coerceAtMost(config.roadmap.maxOf { it.month })
        return RoadmapProgress(
            currentMonth = month,
            daysSinceInstall = days,
            steps = config.roadmap.map { RoadmapStepState(it, reached = heroLevel >= it.targetLevel, isCurrent = it.month == month) },
        )
    }
}
