package app.liferpg.core.data.neon

import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.progress.StatsRepository
import app.liferpg.game.Address
import app.liferpg.game.LegendSigned
import app.liferpg.game.Origin
import app.liferpg.game.Stat
import app.liferpg.game.Vow
import app.liferpg.game.WeeklyNote
import app.liferpg.game.WeeklyNoteFacts
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.security.SecureRandom
import javax.inject.Inject

/** What the user picked on the character-creation screens. Each vow is a list of habit ids. */
data class CharacterDraft(
    val origin: Origin,
    /** null = Harmony. */
    val homeStat: Stat?,
    val shadows: List<String>,
    val vows: List<List<String>>,
    val horizonMonths: Int,
    val address: Address,
    val heroName: String,
    val quickStart: Boolean,
)

/** Neon City character: history scan, signing, weekly note (spec § 1.2, § 2). */
interface CharacterRepository {
    suspend fun scan(): CharacterScan

    /** The draft "Quick start" fills in: every recommendation, top vows, 6 months. */
    fun quickDraft(scan: CharacterScan): CharacterDraft

    /** Records [LegendSigned] (once; signing again is ignored while a character exists). */
    suspend fun sign(draft: CharacterDraft)

    /** Facts of the last closed ISO week, or null before the character's first full week. */
    suspend fun lastWeekNote(): WeeklyNoteFacts?
}

class CharacterRepositoryImpl @Inject constructor(
    private val game: GameRepository,
    private val stats: StatsRepository,
) : CharacterRepository {
    private val cfg get() = game.config.character

    override suspend fun scan(): CharacterScan {
        val input = stats.input()
        return CharacterScanner.scan(
            today = input.today, installDay = input.installDay, statXp = input.statXpNow,
            habits = input.habits, entries = input.entries, tasks = input.tasks, notes = input.notes.size,
            effects = input.effects, cfg = cfg,
        )
    }

    override fun quickDraft(scan: CharacterScan) = CharacterDraft(
        origin = scan.recommendedOrigin,
        homeStat = scan.recommendedClass,
        shadows = scan.suggestedShadows.map { it.id },
        vows = scan.vowCandidates.take(cfg.vowsMax).map { listOf(it.habit.id) },
        horizonMonths = cfg.horizonMonths.getOrElse(1) { cfg.horizonMonths.first() },
        address = Address.NEUTRAL,
        heroName = "",
        quickStart = true,
    )

    override suspend fun sign(draft: CharacterDraft) {
        val hero = game.hero.filterNotNull().first()
        if (hero.state.legend != null) return
        val scan = scan()
        val votesByHabit = scan.allHabits.associate { it.habit.id to it.startingVotes }
        val vows = draft.vows.filter { it.isNotEmpty() }.take(cfg.vowsMax).map { ids -> Vow(Ids.newId(), ids.distinct()) }
        val s = game.stamp()
        game.record(
            LegendSigned(
                id = s.id, occurredAt = s.occurredAt, day = s.day,
                origin = draft.origin, homeStat = draft.homeStat,
                shadows = draft.shadows.take(cfg.shadowsMax), vows = vows,
                horizonMonths = draft.horizonMonths, address = draft.address, heroName = draft.heroName.trim(),
                legendSeed = SecureRandom().nextLong(), quickStart = draft.quickStart,
                startingVotes = vows.associate { v -> v.vowId to v.habitIds.sumOf { votesByHabit[it] ?: 0L } },
            ),
        )
    }

    override suspend fun lastWeekNote(): WeeklyNoteFacts? {
        val hero = game.hero.filterNotNull().first()
        val legend = hero.state.legend ?: return null
        val lastSunday = hero.today.minusDays(hero.today.dayOfWeek.value.toLong())
        val monday = lastSunday.minusDays(6)
        if (monday.toString() < legend.signedDay) return null
        return WeeklyNote.compose(game.effectsSince(monday.toString()), monday)
    }
}
