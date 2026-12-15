package app.liferpg.core.data.neon

import app.liferpg.core.data.game.CatchUpListener
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.progress.StatsRepository
import app.liferpg.game.BoardGenerated
import app.liferpg.game.BoardGenerator
import app.liferpg.game.ChestOpened
import app.liferpg.game.ConsumableBought
import app.liferpg.game.GameClock
import app.liferpg.game.ItemUsed
import app.liferpg.game.QuestAccepted
import app.liferpg.game.QuestRerolled
import app.liferpg.game.QuestTier
import app.liferpg.game.Stat
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Neon City phase C: weekly board, quests, chests, consumables (spec § 5, § 8). All writes are ledger events. */
interface QuestRepository {
    /** Writes this week's board once (`board:<weekId>`) when a character exists and it is not vacation. */
    suspend fun ensureBoard()
    suspend fun accept(offerId: String, tier: QuestTier)
    suspend fun reroll(offerId: String)
    suspend fun openChest(chestId: String)
    suspend fun buy(itemId: String)
    suspend fun use(itemId: String, stat: Stat? = null)
}

class QuestRepositoryImpl @Inject constructor(
    private val game: GameRepository,
    private val stats: StatsRepository,
) : QuestRepository, CatchUpListener {

    override suspend fun afterCatchUp() = ensureBoard()

    override suspend fun ensureBoard() {
        val hero = game.hero.filterNotNull().first()
        val state = hero.state
        if (state.legend == null) return
        val week = GameClock.weekId(hero.today)
        if (state.board?.weekId == week) return
        if (state.vacations.any { it.contains(hero.today.toString()) }) return
        val input = stats.input()
        val board = BoardInputs.from(state, hero.today, input.habits, input.tasks) ?: return
        val content = BoardGenerator.generate(board, game.config.quest)
        val s = game.stamp()
        game.record(BoardGenerated(BoardGenerator.eventId(week), s.occurredAt, s.day, week, content.offers, content.reserve))
    }

    private suspend fun weekId() = GameClock.weekId(game.hero.filterNotNull().first().today)

    override suspend fun accept(offerId: String, tier: QuestTier) {
        val s = game.stamp(); game.record(QuestAccepted(s.id, s.occurredAt, s.day, weekId(), offerId, tier))
    }

    override suspend fun reroll(offerId: String) {
        val s = game.stamp(); game.record(QuestRerolled(s.id, s.occurredAt, s.day, weekId(), offerId))
    }

    override suspend fun openChest(chestId: String) {
        val s = game.stamp(); game.record(ChestOpened(s.id, s.occurredAt, s.day, chestId))
    }

    override suspend fun buy(itemId: String) {
        val s = game.stamp(); game.record(ConsumableBought(s.id, s.occurredAt, s.day, itemId))
    }

    override suspend fun use(itemId: String, stat: Stat?) {
        val s = game.stamp(); game.record(ItemUsed(s.id, s.occurredAt, s.day, itemId, stat))
    }
}
