package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** Neon City phase C: weekly board, quests, chests, inventory. */
class NeonPhaseCTest {
    private val w = TestWorld()
    private val monday = w.dayN(7) // 2026-01-12, Monday
    private val week = GameClock.weekId(monday)
    private val cfg = EconomyConfig().quest

    private fun sign(day: LocalDate = monday, seed: Long = 7L) = w.fire(
        LegendSigned(w.id(), w.at(day, 6), day.toString(), Origin.VETERAN, Stat.DIS, emptyList(), listOf(Vow("v1", listOf("h-Gym"))), 6, legendSeed = seed),
    )

    private fun input(weekId: String = week, mon: LocalDate = monday, last: Set<String> = emptySet(), tallies: List<WeekTally> = w.state.pastTallies) = BoardInput(
        weekId = weekId, monday = mon, legend = w.state.legend!!, tallies = tallies, lastWeekTemplates = last,
        usedStats = Stat.entries.toSet(), vowHabits = listOf(BoardSource("h-Gym", "Gym", listOf(Stat.STR))),
        shadowTrackers = emptyList(), oldestTask = BoardSource("t-1", "Taxes", listOf(Stat.WLT)),
    )

    private fun board(day: LocalDate = monday, content: BoardContent = BoardGenerator.generate(input(), cfg)) =
        w.fire(BoardGenerated(BoardGenerator.eventId(GameClock.weekId(day)), w.at(day, 7), day.toString(), GameClock.weekId(day), content.offers, content.reserve))

    private fun offer(templateId: String) = QuestOffer("$week:x", templateId, Stat.STR, "stat_actions:STR", listOf(2, 3, 4), listOf(Stat.STR))

    @Test fun `generator is deterministic, gives five cards with tiers and avoids last week's templates`() {
        sign()
        val a = BoardGenerator.generate(input(), cfg)
        val b = BoardGenerator.generate(input(), cfg)
        assertThat(a).isEqualTo(b)
        assertThat(a.offers).hasSize(cfg.boardOffers)
        assertThat(a.offers.map { it.offerId }.toSet()).hasSize(cfg.boardOffers)
        a.offers.forEach { o -> assertThat(o.targets).isInOrder(); assertThat(o.targets[0]).isAtLeast(cfg.boardMinTarget) }
        assertThat(a.offers.count { it.stat == null }).isAtLeast(1)
        // with history every district has several templates: none repeats next week
        val rich = listOf(WeekTally("2026-W01", Stat.entries.flatMap { listOf("stat_actions:$it" to 4, "stat_days:$it" to 3, "habit_stat:$it" to 2) }.toMap()))
        val first = BoardGenerator.generate(input(tallies = rich), cfg)
        val next = BoardGenerator.generate(input(last = first.offers.map { it.templateId }.toSet(), tallies = rich), cfg)
        assertThat(next.offers.filter { it.stat != null }.map { it.templateId }).containsNoneIn(first.offers.filter { it.stat != null }.map { it.templateId })
    }

    @Test fun `new user gets the minimum target, history raises it`() {
        sign()
        val fresh = BoardGenerator.generate(input(tallies = emptyList()), cfg)
        fresh.offers.filter { it.stat != null }.forEach { assertThat(it.targets).containsExactly(2, 3, 4).inOrder() }
        val busy = listOf(WeekTally("2026-W01", Stat.entries.associate { "stat_actions:${it.name}" to 10 }))
        val o = BoardGenerator.generate(input(tallies = busy), cfg).offers.first { it.metric.startsWith("stat_actions") }
        assertThat(o.targets).containsExactly(10, 13, 15).inOrder()
    }

    @Test fun `tally counts all history and becomes the baseline next week`() {
        repeat(3) { w.habit(w.dayN(1), Stat.STR, name = "G$it") }
        w.rollover(w.dayN(1))
        w.habit(monday, Stat.STR, name = "x") // new week rotates the tally
        assertThat(w.state.pastTallies.single().counts["stat_actions:STR"]).isEqualTo(3)
        assertThat(w.state.pastTallies.single().counts["stat_days:STR"]).isEqualTo(1)
    }

    @Test fun `progress counts only after acceptance, completion pays the district past the soft cap`() {
        sign()
        board(content = BoardContent(listOf(offer("str_actions")), emptyList()))
        w.habit(monday, Stat.STR, name = "before") // not counted
        w.fire(QuestAccepted(w.id(), w.at(monday, 13), monday.toString(), week, "$week:x", QuestTier.BRONZE))
        w.habit(monday, Stat.STR, name = "a", hour = 14)
        assertThat(w.state.board!!.accepted.getValue("$week:x").progress).isEqualTo(1)
        val strBefore = w.stat(Stat.STR)
        val fx = w.habit(monday, Stat.STR, name = "b", hour = 15)
        assertThat(fx.single { it.kind == EffectKind.XP && it.reason == Reason.QUEST_COMPLETED }.amount).isEqualTo(30)
        assertThat(fx.filter { it.reason == Reason.QUEST_COMPLETED }.credits()).isEqualTo(20)
        assertThat(w.stat(Stat.STR) - strBefore).isEqualTo(30 + fx.filter { it.reason == Reason.HABIT_COMPLETED }.statXp(Stat.STR))
        assertThat(w.state.board!!.accepted.getValue("$week:x").done).isTrue()
        // more actions don't pay twice
        assertThat(w.habit(monday, Stat.STR, name = "c", hour = 16).none { it.reason == Reason.QUEST_COMPLETED }).isTrue()
    }

    @Test fun `accepting closes after thursday, at most three, unfinished quests vanish without penalty`() {
        sign()
        val offers = (0 until 5).map { offer("t$it").copy(offerId = "$week:$it") }
        board(content = BoardContent(offers, emptyList()))
        val friday = monday.plusDays(4)
        w.fire(QuestAccepted(w.id(), w.at(friday), friday.toString(), week, "$week:0", QuestTier.GOLD))
        assertThat(w.state.board!!.accepted).isEmpty()
        (0 until 4).forEach { w.fire(QuestAccepted(w.id(), w.at(monday, 8 + it), monday.toString(), week, "$week:$it", QuestTier.BRONZE)) }
        assertThat(w.state.board!!.accepted).hasSize(3)
        val hp = w.hp()
        val fx = w.habit(monday.plusDays(7), Stat.INT, name = "next week")
        assertThat(w.state.board).isNull()
        assertThat(fx.count { it.reason == Reason.QUEST_EXPIRED }).isEqualTo(3)
        assertThat(fx.filter { it.reason == Reason.QUEST_EXPIRED }.hp()).isEqualTo(0)
        assertThat(w.hp()).isAtLeast(hp)
    }

    @Test fun `reroll swaps an unaccepted card for the reserve, once a week, more with an item`() {
        sign()
        board(content = BoardContent(listOf(offer("a")), listOf(offer("r1").copy(offerId = "$week:r1"), offer("r2").copy(offerId = "$week:r2"))))
        w.fire(QuestRerolled(w.id(), w.at(monday, 8), monday.toString(), week, "$week:x"))
        assertThat(w.state.board!!.offers.single().offerId).isEqualTo("$week:r1")
        w.fire(QuestRerolled(w.id(), w.at(monday, 9), monday.toString(), week, "$week:r1"))
        assertThat(w.state.board!!.offers.single().offerId).isEqualTo("$week:r1")
    }

    @Test fun `three completed quests drop the weekly chest, its loot is stable on replay`() {
        sign()
        val offers = (0 until 3).map { offer("t$it").copy(offerId = "$week:$it", targets = listOf(1, 2, 3)) }
        board(content = BoardContent(offers, emptyList()))
        offers.forEach { w.fire(QuestAccepted(w.id(), w.at(monday, 8), monday.toString(), week, it.offerId, QuestTier.BRONZE)) }
        val fx = w.habit(monday, Stat.STR, name = "one")
        assertThat(fx.count { it.reason == Reason.QUEST_COMPLETED && it.kind == EffectKind.NOTE }).isEqualTo(3)
        assertThat(fx.any { it.reason == Reason.WEEKLY_CHEST }).isTrue()
        val chest = w.state.chests.single().chestId
        val open = w.fire(ChestOpened(w.id(), w.at(monday, 20), monday.toString(), chest))
        assertThat(w.state.chests).isEmpty()
        val replay = w.engine.replay(w.events.sortedBy { it.key })
        assertThat(replay.state.inventory).isEqualTo(w.state.inventory)
        assertThat(replay.state.credits).isEqualTo(w.state.credits)
        assertThat(open.any { it.reason == Reason.LOOT }).isTrue()
        // opening it again does nothing
        assertThat(w.fire(ChestOpened(w.id(), w.at(monday, 21), monday.toString(), chest)).single().reason).isEqualTo(Reason.ITEM_REFUSED)
    }

    @Test fun `loot table hits every band over many chests`() {
        sign()
        val kinds = HashSet<String>()
        repeat(200) { i ->
            val s = w.engine.apply(w.state.copy(chests = listOf(Chest("c$i", monday.toString()))), ChestOpened("o$i", w.at(monday, 22), monday.toString(), "c$i"))
            s.effects.filter { it.reason == Reason.LOOT }.forEach { e -> kinds += if (e.kind == EffectKind.ITEM) (e.sourceId ?: "").substringBefore('.') else e.kind.name }
        }
        assertThat(kinds).containsAtLeast("CREDITS", "voucher", GameEngine.SHARD)
        assertThat(kinds.intersect(Items.CONSUMABLES.toSet())).isNotEmpty()
    }

    @Test fun `consumables - buy, limits, potion once a day, using what you lack is refused`() {
        sign()
        w.fire(AchievementUnlocked(w.id(), w.at(monday, 7), monday.toString(), "rich", xp = 0, credits = 2_000))
        assertThat(w.fire(ItemUsed(w.id(), w.at(monday, 8), monday.toString(), Items.POTION)).single().reason).isEqualTo(Reason.ITEM_REFUSED)
        repeat(3) { w.fire(ConsumableBought(w.id(), w.at(monday, 9), monday.toString(), Items.FREEZE)) }
        assertThat(w.state.inventory[Items.FREEZE]).isEqualTo(2)
        w.fire(ConsumableBought(w.id(), w.at(monday, 10), monday.toString(), Items.POTION))
        w.fire(ConsumableBought(w.id(), w.at(monday, 10), monday.toString(), Items.POTION))
        w.drainHpTo(50, monday)
        w.fire(ItemUsed(w.id(), w.at(monday, 11), monday.toString(), Items.POTION))
        assertThat(w.hp()).isEqualTo(70)
        w.fire(ItemUsed(w.id(), w.at(monday, 12), monday.toString(), Items.POTION))
        assertThat(w.state.inventory[Items.POTION]).isEqualTo(1)
    }

    @Test fun `streak freeze cancels a miss after the rest token`() {
        sign()
        w.fire(AchievementUnlocked(w.id(), w.at(monday, 7), monday.toString(), "rich", xp = 0, credits = 1_000))
        w.fire(ConsumableBought(w.id(), w.at(monday, 9), monday.toString(), Items.FREEZE))
        val day = monday.plusDays(1)
        w.habit(monday, Stat.STR, name = "A"); w.habit(monday, Stat.STR, name = "B")
        w.miss(day, name = "A"); w.miss(day, name = "B")
        val fx = w.rollover(day)
        assertThat(fx.count { it.reason == Reason.REST_TOKEN_USED }).isEqualTo(1)
        assertThat(fx.any { it.reason == Reason.STREAK_FREEZE_USED }).isTrue()
        assertThat(fx.none { it.reason == Reason.HABIT_MISSED }).isTrue()
        assertThat(w.state.inventory[Items.FREEZE]).isNull()
    }

    @Test fun `focus scroll adds xp to one stat for the day`() {
        sign()
        w.fire(AchievementUnlocked(w.id(), w.at(monday, 7), monday.toString(), "rich", xp = 0, credits = 1_000))
        w.fire(ConsumableBought(w.id(), w.at(monday, 8), monday.toString(), Items.FOCUS))
        w.fire(ItemUsed(w.id(), w.at(monday, 8), monday.toString(), Items.FOCUS, Stat.INT))
        val fx = w.noteCreated(monday)
        assertThat(fx.single { it.kind == EffectKind.XP }.modifiers.map { it.code }).contains(ModifierCode.FOCUS)
        assertThat(w.habit(monday, Stat.STR).single { it.kind == EffectKind.XP }.modifiers.map { it.code }).doesNotContain(ModifierCode.FOCUS)
    }

    @Test fun `voucher claims a wardrobe item without credits, no voucher is refused`() {
        sign()
        val cr = w.state.credits
        w.fire(ItemPurchased(w.id(), w.at(monday, 9), monday.toString(), "hat", 500, voucher = Rarity.RARE))
        assertThat(w.state.credits).isEqualTo(cr)
        val s = w.engine.apply(w.state.copy(inventory = mapOf(Items.voucher(Rarity.RARE) to 1)), ItemPurchased("p", w.at(monday, 10), monday.toString(), "hat", 500, voucher = Rarity.RARE))
        assertThat(s.state.inventory).isEmpty()
        assertThat(s.state.credits).isEqualTo(cr)
    }

    @Test fun `no board before the legend or on vacation`() {
        board(content = BoardContent(listOf(offer("a")), emptyList()))
        assertThat(w.state.board).isNull()
        sign()
        w.fire(VacationScheduled(w.id(), w.at(monday, 6, 30), monday.toString(), monday.toString(), monday.plusDays(6).toString()))
        board(content = BoardContent(listOf(offer("a")), emptyList()))
        assertThat(w.state.board).isNull()
    }
}
