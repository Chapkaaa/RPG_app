package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.time.LocalDate

class AchievementsTest {

    private fun world() = TestWorld(config = EconomyConfig())

    private fun TestWorld.metrics(day: LocalDate, vararg m: Pair<String, Long>) =
        fire(MetricsObserved(id(), at(day, 18), d(day), m.toMap()))

    private fun TestWorld.has(id: String) = id in state.unlocked

    /** Runs [almost] (condition just short), asserts locked, then [reach] and asserts unlocked. */
    private fun check(id: String, almost: TestWorld.() -> Unit, reach: TestWorld.() -> Unit) {
        val w = world()
        w.almost()
        assertWithMessage("$id before").that(w.has(id)).isFalse()
        w.reach()
        assertWithMessage("$id after").that(w.has(id)).isTrue()
    }

    @Test fun `catalogue has the 39 achievements with unique ids and the spec rarities`() {
        assertThat(Achievements.all).hasSize(39)
        assertThat(Achievements.all.map { it.id }.toSet()).hasSize(39)
        assertThat(Achievements.all.map { it.number }).isEqualTo((1..39).toList())
        assertThat(Achievements.all.filter { it.rarity == Rarity.LEGENDARY }.map { it.id }).containsExactly("ninety", "half_year_hero")
        assertThat(Achievements.all.filter { it.hidden }.map { it.id }).containsExactly("back_on_the_horse", "phoenix")
    }

    // ------------------------------------------------------------ habits

    @Test fun `habit achievements`() {
        val d = TestWorld().dayN(1)
        check("first_step", {}, { habit(d) })
        for ((id, n) in listOf("week_warrior" to 7, "fortnight" to 14, "iron_routine" to 30, "centurion" to 100)) {
            check(id, { habit(d, streak = n - 1) }, { habit(d.plusDays(1), streak = n) })
        }
        check("perfect_day", { rollover(d, allHabitsDone = false) }, { rollover(d.plusDays(1), allHabitsDone = true) })
        check("perfect_week", {
            for (i in 0 until 6) rollover(d.plusDays(i.toLong()), true)
            rollover(d.plusDays(6), false) // broken: streak restarts
            for (i in 7 until 13) rollover(d.plusDays(i.toLong()), true)
        }, { rollover(d.plusDays(13), true) })
        check("variety_pack", {
            metrics(d, Keys.M_HABITS_ACTIVE to 5, Keys.M_HABITS_STATS to 2)
            metrics(d, Keys.M_HABITS_ACTIVE to 4, Keys.M_HABITS_STATS to 3)
        }, { metrics(d, Keys.M_HABITS_ACTIVE to 5, Keys.M_HABITS_STATS to 3) })
    }

    // ------------------------------------------------------------ quitting

    @Test fun `quit milestones`() {
        val d = TestWorld().dayN(1)
        for ((id, n) in listOf("day_one" to 1, "three_days" to 3, "one_week_clean" to 7, "two_weeks_clean" to 14, "month_iron_will" to 30, "ninety" to 90)) {
            check(id, { if (n > 1) cleanDay(d, n - 1) }, { cleanDay(d.plusDays(1), n) })
        }
    }

    @Test fun `back on the horse needs a clean day after a relapse, three separate times`() {
        val w = world()
        val d = w.dayN(5)
        // clean days without a relapse don't count
        w.cleanDay(d, 1); w.cleanDay(d.plusDays(1), 2)
        assertThat(w.state.counters[Keys.BACK_ON_HORSE] ?: 0).isEqualTo(0)
        // relapse → two clean days: counts once
        w.relapse(d.plusDays(2)); w.cleanDay(d.plusDays(3), 1); w.cleanDay(d.plusDays(4), 2)
        // two relapses in a row → one clean day: still once
        w.relapse(d.plusDays(5)); w.relapse(d.plusDays(6)); w.cleanDay(d.plusDays(7), 1)
        assertThat(w.state.counters[Keys.BACK_ON_HORSE]).isEqualTo(2)
        assertThat(w.has("back_on_the_horse")).isFalse()
        w.relapse(d.plusDays(8))
        assertThat(w.has("back_on_the_horse")).isFalse() // a relapse alone is never rewarded
        w.cleanDay(d.plusDays(9), 1)
        assertThat(w.has("back_on_the_horse")).isTrue()
    }

    // ------------------------------------------------------------ tasks

    @Test fun `task achievements`() {
        val d = TestWorld().dayN(1)
        check("getting_things_done", { fire(SubtaskCompleted(id(), at(d), d(d), "s", "Sub", Stat.DIS, Difficulty.EASY)) }, { task(d) })
        check("ten_down", { repeat(9) { task(d) } }, { task(d) })
        check("century_of_tasks", { repeat(99) { task(d) } }, { task(d) })
        check("divide_and_conquer", { metrics(d, Keys.M_TASKS_MAX_SUBTASKS to 4) }, { metrics(d, Keys.M_TASKS_MAX_SUBTASKS to 5) })
        check("deep_project", { metrics(d, Keys.M_TASKS_MAX_IN_LIST to 9) }, { metrics(d, Keys.M_TASKS_MAX_IN_LIST to 10) })
    }

    @Test fun `clean slate needs seven closed days without overdue tasks, and tasks in use`() {
        val w = world()
        val d = w.dayN(1)
        // no task ever completed: an empty list doesn't count
        for (i in 0 until 10) { w.metrics(d.plusDays(i.toLong()), Keys.M_TASKS_OVERDUE to 0); w.rollover(d.plusDays(i.toLong())) }
        assertThat(w.has("clean_slate")).isFalse()
        w.task(d.plusDays(10))
        for (i in 10 until 16) { w.metrics(d.plusDays(i.toLong()), Keys.M_TASKS_OVERDUE to 0); w.rollover(d.plusDays(i.toLong())) }
        w.metrics(d.plusDays(16), Keys.M_TASKS_OVERDUE to 1); w.rollover(d.plusDays(16)) // overdue: restart
        for (i in 17 until 23) { w.metrics(d.plusDays(i.toLong()), Keys.M_TASKS_OVERDUE to 0); w.rollover(d.plusDays(i.toLong())) }
        assertThat(w.has("clean_slate")).isFalse()
        w.rollover(d.plusDays(23))
        assertThat(w.has("clean_slate")).isTrue()
    }

    // ------------------------------------------------------------ notes

    @Test fun `notes achievements`() {
        val d = TestWorld().dayN(1)
        check("first_entry", {}, { noteCreated(d) })
        check("diarist", {
            for (i in 0 until 6) dailyNote(d.plusDays(i.toLong()))
            dailyNote(d.plusDays(7)) // gap
            dailyNote(d.plusDays(8), words = 10) // too short: no streak day
            for (i in 9 until 15) dailyNote(d.plusDays(i.toLong()))
        }, { dailyNote(d.plusDays(15)) })
        check("knowledge_base", { metrics(d, Keys.M_NOTES to 49) }, { metrics(d, Keys.M_NOTES to 50) })
        check("connected", { metrics(d, Keys.M_LINKS to 24) }, { metrics(d, Keys.M_LINKS to 25) })
        check("wordsmith", { metrics(d, Keys.M_WORDS to 9_999) }, { metrics(d, Keys.M_WORDS to 10_000) })
        check("tagger", { metrics(d, Keys.M_TAGS to 9) }, { metrics(d, Keys.M_TAGS to 10) })
    }

    // ------------------------------------------------------------ finance

    @Test fun `finance achievements`() {
        val d = TestWorld().dayN(1)
        check("first_transaction", {}, { tx(d) })
        check("bookkeeper", { for (i in 0 until 6) { tx(d.plusDays(i.toLong())); tx(d.plusDays(i.toLong()), 18) } }, { tx(d.plusDays(6)) })
        check("financial_month", { for (i in 0 until 29) tx(d.plusDays(i.toLong())) }, { tx(d.plusDays(29)) })
        check("on_budget", { metrics(d, Keys.M_BUDGET_MONTHS to 0) }, { metrics(d, Keys.M_BUDGET_MONTHS to 1) })
        check("saver", {}, { fire(SavingsGoalReached(id(), at(d), d(d), "g", "Goal")) })
        check("multi_wallet", {
            metrics(d, Keys.M_ACCOUNTS to 5, Keys.M_CURRENCIES to 1)
            metrics(d, Keys.M_ACCOUNTS to 2, Keys.M_CURRENCIES to 2)
        }, { metrics(d, Keys.M_ACCOUNTS to 3, Keys.M_CURRENCIES to 2) })
    }

    // ------------------------------------------------------------ hero

    @Test fun `hero achievements`() {
        val d = TestWorld().dayN(1)
        val levels = Levels(EconomyConfig().levelXpFactor)
        fun xpEvent(w: TestWorld, xp: Long) = w.fire(AchievementUnlocked(w.id(), w.at(d), w.d(d), "debug", xp, 0))
        check("level_10", { xpEvent(this, levels.xpForLevel(10) - 1 - state.totalXp) }, { xpEvent(this, 1) })
        // without rewards so the Level 10 bonus doesn't push past the threshold
        val l20 = TestWorld(config = EconomyConfig(achievementRewards = false))
        xpEvent(l20, levels.xpForLevel(20) - 1)
        assertThat(l20.has("level_20")).isFalse()
        assertThat(l20.has("level_10")).isTrue()
        xpEvent(l20, 1)
        assertThat(l20.has("level_20")).isTrue()
        check("fully_dressed", { metrics(d, Keys.M_SLOTS_FILLED to 8) }, { metrics(d, Keys.M_SLOTS_FILLED to 9) })
        // Balanced: all five stats at level 8 (Hard habits spread over days, under the daily soft cap)
        val w = world()
        var n = 0
        fun push(s: Stat) { val day = d.plusDays((n++ / 8).toLong()); w.fire(HabitCompleted(w.id(), w.at(day), w.d(day), "h-$s", "H", s, Difficulty.HARD, 1)) }
        fun lvl(s: Stat) = levels.levelFor(w.state.statXp[s] ?: 0)
        for (s in Stat.entries.drop(1)) while (lvl(s) < 8) push(s)
        while (lvl(Stat.STR) < 7) push(Stat.STR)
        assertThat(w.has("balanced")).isFalse()
        while (lvl(Stat.STR) < 8) push(Stat.STR)
        assertThat(w.has("balanced")).isTrue()
    }

    @Test fun `phoenix needs a real exhaustion and a recovery to 70`() {
        // recovering to 70 without ever hitting 0 does nothing
        val calm = world()
        repeat(3) { calm.relapse(calm.dayN(5), RelapseSeverity.MAJOR) }
        for (i in 6 until 20) { calm.habit(calm.dayN(i)); calm.rollover(calm.dayN(i)) }
        assertThat(calm.state.hp).isAtLeast(70)
        assertThat(calm.has("phoenix")).isFalse()

        val w = world()
        repeat(5) { w.relapse(w.dayN(5), RelapseSeverity.MAJOR) }
        assertThat(w.hp()).isEqualTo(0)
        assertThat(w.state.exhausted).isTrue()
        // +8 per active day: 30 (no longer exhausted) is not enough
        var day = 6
        while (w.hp() < 60) { w.habit(w.dayN(day)); w.rollover(w.dayN(day)); day++ }
        assertThat(w.state.exhausted).isFalse()
        assertThat(w.has("phoenix")).isFalse()
        while (w.hp() < 70) { w.habit(w.dayN(day)); w.rollover(w.dayN(day)); day++ }
        assertThat(w.has("phoenix")).isTrue()
    }

    @Test fun `half-year hero needs 180 days and 120 active days`() {
        val w = world()
        // 130 active days, but only 150 days in
        for (i in 0 until 130) { w.habit(w.dayN(i)); w.rollover(w.dayN(i)) }
        for (i in 130 until 150) w.rollover(w.dayN(i))
        assertThat(w.has("half_year_hero")).isFalse()
        for (i in 150 until 178) w.rollover(w.dayN(i))
        assertThat(w.has("half_year_hero")).isFalse()
        w.rollover(w.dayN(179)) // day 180
        assertThat(w.has("half_year_hero")).isTrue()

        val lazy = world()
        for (i in 0 until 200) { if (i % 2 == 0) lazy.habit(lazy.dayN(i)); lazy.rollover(lazy.dayN(i)) }
        assertThat(lazy.state.counters[Keys.ACTIVE_DAYS]).isEqualTo(100)
        assertThat(lazy.has("half_year_hero")).isFalse()
    }

    // ------------------------------------------------------------ rewards and idempotency

    @Test fun `unlocks once with the rarity reward, never again, and survive replay unchanged`() {
        val w = world()
        val d = w.dayN(1)
        w.habit(d, diff = Difficulty.TRIVIAL)
        val firstStep = w.effects.filter { it.kind == EffectKind.ACHIEVEMENT && it.sourceId == "first_step" }
        assertThat(firstStep).hasSize(1)
        val cfg = EconomyConfig()
        assertThat(w.effects.filter { it.reason == Reason.ACHIEVEMENT && it.kind == EffectKind.CREDITS && it.sourceId == "first_step" }.single().amount)
            .isEqualTo(cfg.achievementCrCommon)
        val xpBefore = w.state.totalXp
        repeat(5) { w.habit(d.plusDays(it.toLong() + 1), diff = Difficulty.TRIVIAL) }
        assertThat(w.effects.count { it.kind == EffectKind.ACHIEVEMENT && it.sourceId == "first_step" }).isEqualTo(1)
        assertThat(w.state.totalXp - xpBefore).isEqualTo(5 * cfg.base(Difficulty.TRIVIAL)) // no second reward
        // full replay of the same events gives the same unlocks and the same hero
        val replay = w.engine.replay(w.events)
        assertThat(replay.state.unlocked).isEqualTo(w.state.unlocked)
        assertThat(replay.state.totalXp).isEqualTo(w.state.totalXp)
    }

    @Test fun `metrics keep the latest value per key`() {
        val w = world()
        val d = w.dayN(1)
        w.metrics(d, Keys.M_NOTES to 3, Keys.M_TAGS to 2)
        w.metrics(d, Keys.M_NOTES to 4)
        assertThat(w.state.metrics).containsExactly(Keys.M_NOTES, 4L, Keys.M_TAGS, 2L)
    }
}
