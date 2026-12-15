package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** Neon City phase D: rebuild tiers, district light, NPC line, gifts (spec § 3.2, 3.4, 8). */
class NeonPhaseDTest {
    private val cfg = EconomyConfig(achievementRewards = false)
    private val w = TestWorld(config = cfg)
    private val c = cfg.city

    private fun sign(day: LocalDate, vows: List<Vow> = emptyList(), origin: Origin = Origin.CLEAN_SLATE) = w.fire(
        LegendSigned(w.id(), w.at(day, 6), day.toString(), origin, Stat.DIS, emptyList(), vows, 6, legendSeed = 5L),
    )

    /** One closed day: [n] habits of [stat] (uniquely named) then the rollover. */
    private fun day(d: LocalDate, n: Int, stat: Stat = Stat.STR) {
        repeat(n) { i -> w.habit(d, stat, Difficulty.MEDIUM, name = "H$stat$i") }
        w.rollover(d)
    }

    private fun light(world: TestWorld, st: Stat = Stat.STR) = (world.state.lightEma[st] ?: 1000) / 10

    @Test fun `stat xp ever never goes down, penalties and decay only lower the current xp`() {
        w.habit(w.dayN(6), Stat.STR, Difficulty.HARD, name = "A")
        val ever = w.state.statXpEver.getValue(Stat.STR)
        assertThat(ever).isEqualTo(w.state.statXp.getValue(Stat.STR))
        repeat(3) { w.relapse(w.dayN(6), RelapseSeverity.MAJOR) }
        (6..40).forEach { w.rollover(w.dayN(it)) } // idle: decay
        assertThat(w.state.statXpEver.getValue(Stat.STR)).isEqualTo(ever)
        assertThat(w.state.statXp.getValue(Stat.STR)).isAtMost(ever)
    }

    @Test fun `a veteran with two years of history has a rebuilt city on the first day`() {
        for (i in 0 until 730) {
            val d = w.dayN(i)
            w.habit(d, Stat.DIS, Difficulty.HARD, name = "Gym")
            w.habit(d, Stat.INT, Difficulty.MEDIUM, name = "Read")
            w.rollover(d)
        }
        val signDay = w.dayN(731)
        sign(signDay, origin = Origin.VETERAN)
        val view = City.districts(w.state, cfg)
        val dis = view.first { it.stat == Stat.DIS }
        assertThat(dis.tier).isEqualTo(dis.everLevel / c.districtLevelsPerTier)
        assertThat(dis.tier).isGreaterThan(0)
        assertThat(view.first { it.stat == Stat.INT }.tier).isGreaterThan(0)
        assertThat(view.first { it.stat == Stat.WLT }.tier).isEqualTo(0)
        assertThat(w.engine.replay(w.events).state.statXpEver).isEqualTo(w.state.statXpEver)
    }

    @Test fun `light is relative to the user's own norm`() {
        val heavy = TestWorld(config = cfg)
        for (i in 0 until 30) {
            repeat(1) { k -> w.habit(w.dayN(i), Stat.STR, Difficulty.MEDIUM, name = "L$k") }
            w.rollover(w.dayN(i))
            repeat(6) { k -> heavy.habit(heavy.dayN(i), Stat.STR, Difficulty.MEDIUM, name = "L$k") }
            heavy.rollover(heavy.dayN(i))
        }
        assertThat(light(w)).isEqualTo(100)
        assertThat(light(heavy)).isEqualTo(100)
        for (i in 30 until 37) {
            w.rollover(w.dayN(i)); heavy.rollover(heavy.dayN(i))
        }
        assertThat(light(w)).isEqualTo(light(heavy))
        assertThat(light(w)).isLessThan(100)
    }

    @Test fun `an idle district dims below the threshold`() {
        for (i in 0 until 10) day(w.dayN(i), 2)
        (10 until 20).forEach { w.rollover(w.dayN(it)) }
        assertThat(light(w)).isLessThan(c.lightDimBelow)
        assertThat(City.districts(w.state, cfg).first { it.stat == Stat.STR }.dim).isTrue()
    }

    @Test fun `unused stat dims from the lit start and the floor keeps tiny norms honest`() {
        for (i in 0 until 14) day(w.dayN(i), 1, Stat.STR)
        assertThat(light(w, Stat.INT)).isLessThan(c.lightDimBelow)
        assertThat(w.state.energyHistory.getValue(Stat.STR)).hasSize(14)
    }

    @Test fun `buffer is capped at the window`() {
        for (i in 0 until 40) day(w.dayN(i), 1)
        assertThat(w.state.energyHistory.getValue(Stat.STR)).hasSize(c.lightWindowDays)
    }

    @Test fun `vacation freezes light and the buffer`() {
        for (i in 0 until 10) day(w.dayN(i), 2)
        val before = w.state
        w.fire(VacationScheduled(w.id(), w.at(w.dayN(10), 8), w.dayN(10).toString(), w.dayN(11).toString(), w.dayN(17).toString()))
        (11..17).forEach { w.rollover(w.dayN(it)) }
        assertThat(w.state.lightEma).isEqualTo(before.lightEma)
        assertThat(w.state.energyHistory).isEqualTo(before.energyHistory)
    }

    @Test fun `no character, no line`() {
        assertThat(City.npcLine(w.state, cfg)).isNull()
    }

    @Test fun `comeback after a relapse is the Warden, comeback beats worry and praise`() {
        for (i in 0 until 6) day(w.dayN(i), 2)
        sign(w.dayN(6))
        w.state = w.state.copy(
            comeback = ComebackState(0, w.dayN(7).toString(), w.dayN(8).toString(), ComebackTrigger.RELAPSE),
            lightEma = mapOf(Stat.STR to 100, Stat.INT to 900),
        )
        val line = City.npcLine(w.state, cfg)!!
        assertThat(line.kind).isEqualTo(NpcKind.COMEBACK)
        assertThat(line.key).isEqualTo(City.WARDEN_AFTER_RELAPSE)
        assertThat(line.stat).isEqualTo(Stat.WIL)
    }

    @Test fun `worry names the dimmest district, then praise the brightest, priority fixed`() {
        sign(w.dayN(6))
        w.state = w.state.copy(lightEma = mapOf(Stat.STR to 200, Stat.INT to 100, Stat.DIS to 900))
        assertThat(City.npcLine(w.state, cfg)).isEqualTo(NpcLine(Stat.INT, NpcKind.WORRY, "npc.int.worry"))
        w.state = w.state.copy(lightEma = mapOf(Stat.STR to 800, Stat.DIS to 950))
        assertThat(City.npcLine(w.state, cfg)).isEqualTo(NpcLine(Stat.DIS, NpcKind.PRAISE, "npc.dis.praise"))
        w.state = w.state.copy(lightEma = mapOf(Stat.STR to 500))
        assertThat(City.npcLine(w.state, cfg)).isNull()
    }

    @Test fun `nothing is gifted before the character exists`() {
        for (i in 0 until 12) day(w.dayN(i), 2)
        assertThat(w.state.chests).isEmpty()
        assertThat(w.state.gifts).isEmpty()
    }

    @Test fun `a district lit for a full week after signing pays one chest, once`() {
        sign(w.dayN(0))
        for (i in 1..20) day(w.dayN(i), 2)
        val gift = w.state.gifts.filter { it.startsWith("light:") }
        assertThat(gift).containsExactly("light:STR")
        assertThat(w.state.chests.map { it.chestId }).contains("chest:gift:light:STR")
        assertThat(w.state.chests.count { it.chestId == "chest:gift:light:STR" }).isEqualTo(1)
    }

    @Test fun `vow votes day 100 and 1000 actions pay once each`() {
        sign(w.dayN(0), vows = listOf(Vow("v1", listOf("h-HSTR0"))))
        for (i in 1..105) day(w.dayN(i), 1)
        assertThat(w.state.gifts).containsAtLeast("votes:v1", "day:100")
        assertThat(w.state.gifts).doesNotContain("actions:1000")
        val ids = w.state.chests.map { it.chestId }
        assertThat(ids.toSet()).hasSize(ids.size)
        val actions = EconomyConfig().city.anniversaryActions
        repeat((actions - 105).toInt() + 5) { w.habit(w.dayN(106), Stat.WIL, Difficulty.EASY, name = "Many$it") }
        w.rollover(w.dayN(106))
        assertThat(w.state.gifts).contains("actions:1000")
    }

    @Test fun `gifts are replay-stable`() {
        sign(w.dayN(0))
        for (i in 1..20) day(w.dayN(i), 2)
        val replay = w.engine.replay(w.events).state
        assertThat(replay.gifts).isEqualTo(w.state.gifts)
        assertThat(replay.chests).isEqualTo(w.state.chests)
        assertThat(replay.lightEma).isEqualTo(w.state.lightEma)
    }
}
