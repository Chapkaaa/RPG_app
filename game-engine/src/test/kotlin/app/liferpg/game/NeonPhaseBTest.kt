package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Neon City phase B: vow votes, legend revision, weekly note facts. */
class NeonPhaseBTest {
    private val w = TestWorld()
    private val d = w.dayN(5)

    private fun sign(vows: List<Vow>, starting: Map<String, Long> = emptyMap()) =
        w.fire(LegendSigned(w.id(), w.at(d, 8), d.toString(), Origin.VETERAN, Stat.DIS, emptyList(), vows, 6, legendSeed = 1L, startingVotes = starting))

    @Test fun `votes start from the endowed count and grow with every completion of a vow habit`() {
        w.habit(d, name = "Sleep", hour = 7) // before signing: not a vote
        sign(listOf(Vow("v1", listOf("h-Sleep")), Vow("v2", listOf("h-Gym", "h-Run"))), mapOf("v1" to 12L))
        assertThat(w.state.vowVotes).containsExactly("v1", 12L, "v2", 0L)
        w.habit(d, name = "Sleep"); w.habit(d, name = "Gym"); w.habit(d, name = "Run"); w.habit(d, name = "Other")
        assertThat(w.state.vowVotes).containsExactly("v1", 13L, "v2", 2L)
    }

    @Test fun `revising vows keeps votes, a new vow starts from its own count`() {
        sign(listOf(Vow("v1", listOf("h-Sleep"))), mapOf("v1" to 5L))
        w.habit(d, name = "Sleep")
        w.fire(LegendRevised(w.id(), w.at(d, 20), d.toString(), vows = listOf(Vow("v1", listOf("h-Sleep", "h-Nap")), Vow("v3", listOf("h-Read"))), startingVotes = mapOf("v3" to 4L)))
        assertThat(w.state.vowVotes).containsExactly("v1", 6L, "v3", 4L)
        assertThat(w.state.legend!!.homeStat).isEqualTo(Stat.DIS)
        w.fire(LegendRevised(w.id(), w.at(d, 21), d.toString(), harmony = true))
        assertThat(w.state.legend!!.homeStat).isNull()
        w.habit(d.plusDays(1), name = "Nap")
        assertThat(w.state.vowVotes["v1"]).isEqualTo(7L)
    }

    @Test fun `weekly note facts come from the effects of one iso week`() {
        val monday = GameClock.mondayOf(d).plusWeeks(1)
        w.habit(monday, Stat.STR); w.habit(monday, Stat.STR, name = "B"); w.task(monday.plusDays(2))
        w.habit(monday.plusDays(2), Stat.STR, name = "C"); w.task(monday.plusDays(2), hour = 15)
        w.habit(monday.plusDays(7), Stat.STR, name = "next week") // ignored
        val f = WeeklyNote.compose(w.effects, monday.plusDays(4))
        assertThat(f.monday).isEqualTo(monday)
        assertThat(f.actions).isEqualTo(5)
        assertThat(f.activeDays).isEqualTo(2)
        assertThat(f.bestDay).isEqualTo(monday.plusDays(2))
        assertThat(f.bestDayActions).isEqualTo(3)
        assertThat(f.weakestStat).isEqualTo(Stat.INT) // nothing for INT, first of the zero stats
        assertThat(f.weakestStatIdleDays).isEqualTo(7)
    }

    @Test fun `empty week has no best day and no weakest stat`() {
        val f = WeeklyNote.compose(emptyList(), d)
        assertThat(f.bestDay).isNull()
        assertThat(f.weakestStat).isNull()
        assertThat(f.actions).isEqualTo(0)
    }
}
