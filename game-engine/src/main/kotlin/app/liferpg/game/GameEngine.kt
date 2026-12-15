package app.liferpg.game

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * The game rules (spec §4.2–4.3) as a pure function: `(state, event) → (state', effects)`.
 * No clock, no I/O, no Android — the same ledger always replays to the same hero.
 *
 * Progress is hard to lose, momentum is easy to lose: total XP and hero level never decrease;
 * stat XP, HP and buffs do.
 */
class GameEngine(
    val config: EconomyConfig = EconomyConfig(),
    val installDay: LocalDate,
) {
    val levels = Levels(config.levelXpFactor)
    private val installDayStr = installDay.toString()
    /** First game day on which penalties apply. */
    private val graceEndDay = installDay.plusDays(config.graceDays.toLong()).toString()

    data class Step(val state: HeroState, val effects: List<Effect>)
    data class Projection(val state: HeroState, val effects: List<Effect>)

    fun initialState(): HeroState = HeroState(hp = config.hpStart)

    /** Full replay. Events are sorted by [EventKey]; the input order does not matter. */
    fun replay(events: Iterable<GameEvent>, from: HeroState = initialState()): Projection {
        var s = from
        val all = ArrayList<Effect>()
        for (e in events.sortedBy { it.key }) {
            val step = apply(s, e)
            s = step.state
            all += step.effects
        }
        return Projection(s, all)
    }

    /** True if [event] can be applied on top of [state] without reordering (else: full replay). */
    fun canAppend(state: HeroState, event: GameEvent): Boolean = state.lastKey == null || event.key > state.lastKey

    fun apply(state: HeroState, event: GameEvent): Step {
        val b = Builder(state, event)
        b.touchWeek()
        b.rotateQuestWeek()
        when (event) {
            is HabitCompleted -> b.habitCompleted(event)
            is HabitMissed -> b.habitMissed(event)
            is HabitSkipped -> b.note(Reason.HABIT_SKIPPED, sourceId = event.habitId, sourceName = event.habitName)
            is Relapse -> b.relapse(event)
            is CleanDayElapsed -> b.cleanDay(event)
            is TaskCompleted -> { b.inc(Keys.TASKS_DONE); b.task(event.taskId, event.title, statsOf(event.stat, event.stats), event.difficulty, event.overdue, event.allSubtasksDone, Reason.TASK_COMPLETED) }
            is SubtaskCompleted -> b.task(event.taskId, event.title, statsOf(event.stat, event.stats), event.difficulty, event.overdue, event.allSubtasksDone, Reason.SUBTASK_COMPLETED)
            is NoteCreated -> { b.inc(Keys.NOTES_CREATED); b.noteCreated(event) }
            is DailyNoteWritten -> {
                if (event.words >= config.dailyNoteMinWords) b.dayStreak(Keys.DAILY_STREAK, Keys.DAILY_LAST, Keys.DAILY_STREAK_MAX)
                b.dailyNote(event)
            }
            is TransactionLogged -> { b.inc(Keys.TX_LOGGED); b.dayStreak(Keys.TX_STREAK, Keys.TX_LAST, Keys.TX_STREAK_MAX); b.transaction() }
            is BudgetKept -> b.gainXp(config.budgetKeptXp, Stat.WLT, Reason.BUDGET_KEPT, event.categoryId, event.categoryName)
            is SavingsGoalReached -> { b.inc(Keys.GOALS_REACHED); b.gainXp(config.savingsGoalXp, Stat.WLT, Reason.SAVINGS_GOAL, event.goalId, event.goalName) }
            is DayRollover -> b.rollover(event)
            is AchievementUnlocked -> b.achievement(event)
            is ItemPurchased -> b.purchase(event)
            is VacationScheduled -> b.vacation(event)
            is VacationCancelled -> b.cancelVacation(event)
            is RestTokenApplied -> b.manualToken(event)
            is MetricsObserved -> b.metrics.putAll(event.metrics)
            is LegendSigned -> b.legendSigned(event)
            is LegendRevised -> b.legendRevised(event)
            is BoardGenerated -> b.boardGenerated(event)
            is QuestAccepted -> b.questAccepted(event)
            is QuestRerolled -> b.questRerolled(event)
            is ChestOpened -> b.chestOpened(event)
            is ConsumableBought -> b.consumableBought(event)
            is ItemUsed -> b.itemUsed(event)
        }
        if (event is PositiveAction) {
            if (b.lastPositiveDay != event.day) b.inc(Keys.ACTIVE_DAYS)
            b.lastPositiveDay = event.day
            b.tryCompleteComeback()
        }
        return b.finish()
    }

    // ------------------------------------------------------------------ view

    fun view(state: HeroState, nowMillis: Long, today: String): HeroView {
        val (into, next) = levels.progress(state.totalXp)
        val level = levels.levelFor(state.totalXp)
        return HeroView(
            level = level,
            totalXp = state.totalXp,
            xpIntoLevel = into,
            xpForNextLevel = next,
            title = HeroTitle.forLevel(level),
            hp = state.hp,
            credits = state.credits,
            mood = mood(state),
            buffs = activeBuffs(state, nowMillis).map { ActiveBuff(it, buffPercent(it), if (it == Buff.SHAKEN) state.shakenUntil else null) },
            stats = Stat.entries.associateWith { stat ->
                val xp = state.statXp[stat] ?: 0
                val (sInto, sNext) = levels.progress(xp)
                val sLevel = levels.levelFor(xp)
                StatView(xp, sLevel, sInto, sNext, visualTier(sLevel))
            },
            restTokens = state.restTokens,
            onVacation = state.vacations.any { it.contains(today) },
        )
    }

    fun mood(state: HeroState): Mood = when {
        state.exhausted -> Mood.EXHAUSTED
        state.hp < config.tiredBelowHp -> Mood.TIRED
        state.hp >= config.energeticFromHp -> Mood.ENERGETIC
        else -> Mood.NORMAL
    }

    fun visualTier(statLevel: Int): Int = config.visualTierLevels.count { statLevel >= it }

    fun activeBuffs(state: HeroState, atMillis: Long): Set<Buff> = buildSet {
        if (atMillis < state.shakenUntil) add(Buff.SHAKEN)
        if (state.exhausted) add(Buff.EXHAUSTED) else if (state.hp < config.tiredBelowHp) add(Buff.TIRED)
        if (state.allHabitsStreak >= config.onFireAfterDays) add(Buff.ON_FIRE)
    }

    fun buffPercent(b: Buff): Int = when (b) {
        Buff.SHAKEN -> config.shakenXpPercent
        Buff.TIRED -> config.tiredXpPercent
        Buff.EXHAUSTED -> config.exhaustedXpPercent
        Buff.ON_FIRE -> config.onFireXpPercent
    }

    /** Why penalties are off on [day], or null if they apply. */
    fun penaltyPause(state: HeroState, day: String): Reason? = when {
        day < graceEndDay -> Reason.PENALTY_GRACE
        state.vacations.any { it.contains(day) } -> Reason.PENALTY_VACATION
        else -> null
    }

    // ------------------------------------------------------------------ builder

    private inner class Builder(private val orig: HeroState, private val event: GameEvent) {
        var totalXp = orig.totalXp
        val statXp = orig.statXp.toMutableMap()
        var hp = orig.hp
        var credits = orig.credits
        var exhausted = orig.exhausted
        var shakenUntil = orig.shakenUntil
        var allHabitsStreak = orig.allHabitsStreak
        var restTokens = orig.restTokens
        var restTokenWeek = orig.restTokenWeek
        var lastRolloverDay = orig.lastRolloverDay
        var xpDay = orig.xpDay
        var xpToday = orig.xpToday
        var notesDay = orig.notesDay
        var notesBaseToday = orig.notesBaseToday
        var lastDailyNoteDay = orig.lastDailyNoteDay
        var lastTransactionRewardDay = orig.lastTransactionRewardDay
        var lastPositiveDay = orig.lastPositiveDay
        val statLastGainDay = orig.statLastGainDay.toMutableMap()
        val decayWindows = orig.decayWindows.toMutableMap()
        val pendingMisses = orig.pendingMisses.toMutableList()
        val refundable = orig.refundableMisses.toMutableList()
        val vacations = orig.vacations.toMutableList()
        val counters = orig.counters.toMutableMap()
        val metrics = orig.metrics.toMutableMap()
        val unlocked = orig.unlocked.toMutableMap()
        val relapsed = orig.relapsedHabits.toMutableSet()
        var legend = orig.legend
        val vowVotes = orig.vowVotes.toMutableMap()
        var staticCharge = orig.staticCharge
        var comeback = orig.comeback
        var comebackHpDay = orig.comebackHpDay
        val missStreaks = orig.missStreaks.toMutableMap()
        var idleDays = orig.idleDays
        var critDay = orig.critDay
        var critsToday = orig.critsToday
        val statXpEver = orig.statXpEver.toMutableMap()
        var energyToday = orig.energyToday
        var energyDay = orig.energyDay
        val energyHistory = orig.energyHistory.toMutableMap()
        val lightEma = orig.lightEma.toMutableMap()
        val litDays = orig.litDays.toMutableMap()
        val gifts = orig.gifts.toMutableSet()
        var board = orig.board
        var lastBoardTemplates = orig.lastBoardTemplates
        var tally = orig.tally
        val pastTallies = orig.pastTallies.toMutableList()
        val chests = orig.chests.toMutableList()
        val inventory = orig.inventory.toMutableMap()
        var shards = orig.shards
        var potionDay = orig.potionDay
        var focusDay = orig.focusDay
        var focusStat = orig.focusStat
        /** One crit roll per event, even when the event credits XP more than once. */
        private var critRolled = false
        val effects = ArrayList<Effect>()

        fun inc(key: String, by: Long = 1) { counters[key] = (counters[key] ?: 0) + by }
        fun max(key: String, v: Long) { if (v > (counters[key] ?: 0)) counters[key] = v }

        /** Consecutive-day streak in counters ([cur], [last] = epoch day, [best]). */
        fun dayStreak(cur: String, last: String, best: String) {
            val d = LocalDate.parse(event.day).toEpochDay()
            val prev = counters[last]
            if (prev == d) return
            counters[cur] = if (prev == d - 1) (counters[cur] ?: 0) + 1 else 1
            counters[last] = d
            max(best, counters[cur] ?: 0)
        }

        private fun snapshot() = orig.copy(
            totalXp = totalXp, statXp = statXp.toMap(), hp = hp, credits = credits, exhausted = exhausted,
            shakenUntil = shakenUntil, allHabitsStreak = allHabitsStreak, restTokens = restTokens,
            restTokenWeek = restTokenWeek, lastRolloverDay = lastRolloverDay, xpDay = xpDay, xpToday = xpToday,
            notesDay = notesDay, notesBaseToday = notesBaseToday, lastDailyNoteDay = lastDailyNoteDay,
            lastTransactionRewardDay = lastTransactionRewardDay, lastPositiveDay = lastPositiveDay,
            statLastGainDay = statLastGainDay.toMap(), decayWindows = decayWindows.toMap(),
            pendingMisses = pendingMisses.toList(), refundableMisses = refundable.takeLast(MAX_REFUNDABLE),
            vacations = vacations.toList(), counters = counters.toMap(), metrics = metrics.toMap(),
            unlocked = unlocked.toMap(), relapsedHabits = relapsed.toSet(),
            legend = legend, vowVotes = vowVotes.toMap(), staticCharge = staticCharge, comeback = comeback, comebackHpDay = comebackHpDay,
            missStreaks = missStreaks.toMap(), idleDays = idleDays, critDay = critDay, critsToday = critsToday,
            board = board, lastBoardTemplates = lastBoardTemplates, tally = tally, pastTallies = pastTallies.toList(),
            chests = chests.toList(), inventory = inventory.filterValues { it > 0 }, shards = shards, potionDay = potionDay,
            focusDay = focusDay, focusStat = focusStat,
            statXpEver = statXpEver.toMap(), energyToday = energyToday, energyDay = energyDay,
            energyHistory = energyHistory.toMap(), lightEma = lightEma.toMap(), litDays = litDays.toMap(), gifts = gifts.toSet(),
            lastKey = event.key, eventCount = orig.eventCount + 1,
        )

        fun emit(
            kind: EffectKind, reason: Reason, amount: Long, stat: Stat? = null, buff: Buff? = null,
            sourceId: String? = null, sourceName: String? = null, value: Long? = null,
            modifiers: List<Modifier> = emptyList(), day: String = event.day,
        ) {
            effects += Effect(event.id, effects.size, day, event.occurredAt, kind, reason, amount, stat, buff, sourceId, sourceName, value, modifiers)
        }

        fun note(reason: Reason, sourceId: String? = null, sourceName: String? = null, value: Long? = null, day: String = event.day) =
            emit(EffectKind.NOTE, reason, 0, sourceId = sourceId, sourceName = sourceName, value = value, day = day)

        // ---- weekly rest token
        fun touchWeek() {
            val week = GameClock.weekId(LocalDate.parse(event.day))
            val current = restTokenWeek
            if (current == null || week > current) {
                restTokenWeek = week
                if (restTokens < config.restTokensPerWeek) {
                    val granted = config.restTokensPerWeek - restTokens
                    restTokens = config.restTokensPerWeek
                    emit(EffectKind.REST_TOKEN, Reason.REST_TOKEN_GRANTED, granted.toLong())
                }
            }
        }

        // ---- XP pipeline: base × rule modifiers × buffs → daily soft cap → round
        fun gainXp(
            base: Long, stat: Stat?, reason: Reason, sourceId: String?, sourceName: String?,
            value: Long? = null, ruleModifiers: List<Modifier> = emptyList(),
            /** More stats besides [stat] (multi-stat habits and tasks). */
            extraStats: List<Stat> = emptyList(),
        ): Long {
            if (base <= 0) return 0
            addEnergy(base, (listOfNotNull(stat) + extraStats).distinct())
            val mods = ruleModifiers.toMutableList()
            var raw = base.toDouble()
            ruleModifiers.forEach { raw = raw * it.percent / 100.0 }
            if (focusDay == event.day && focusStat != null && (focusStat == stat || focusStat in extraStats)) {
                mods += Modifier(ModifierCode.FOCUS, config.consumables.focusXpPercent)
                raw = raw * config.consumables.focusXpPercent / 100.0
            }
            if (rollCrit()) {
                mods += Modifier(ModifierCode.CRIT, config.surprise.critMultiplierPercent)
                raw = raw * config.surprise.critMultiplierPercent / 100.0
            }
            if (event.occurredAt < shakenUntil) {
                mods += Modifier(ModifierCode.SHAKEN, config.shakenXpPercent); raw = raw * config.shakenXpPercent / 100.0
            }
            if (exhausted) {
                mods += Modifier(ModifierCode.EXHAUSTED, config.exhaustedXpPercent); raw = raw * config.exhaustedXpPercent / 100.0
            } else if (hp < config.tiredBelowHp) {
                mods += Modifier(ModifierCode.TIRED, config.tiredXpPercent); raw = raw * config.tiredXpPercent / 100.0
            }
            if (allHabitsStreak >= config.onFireAfterDays) {
                mods += Modifier(ModifierCode.ON_FIRE, config.onFireXpPercent); raw = raw * config.onFireXpPercent / 100.0
            }
            if (xpDay != event.day) { xpDay = event.day; xpToday = 0 }
            val remaining = (config.dailySoftCapXp - xpToday).coerceAtLeast(0).toDouble()
            if (raw > remaining) {
                mods += Modifier(ModifierCode.SOFT_CAP, config.overSoftCapPercent)
                raw = remaining + (raw - remaining) * config.overSoftCapPercent / 100.0
            }
            val xp = raw.roundToLong()
            if (xp <= 0) return 0
            totalXp += xp
            xpToday += xp
            val targets = (listOfNotNull(stat) + extraStats).distinct()
            emit(EffectKind.XP, reason, xp, targets.firstOrNull(), sourceId = sourceId, sourceName = sourceName, value = value, modifiers = mods)
            // several stats: the XP is split equally between them (remainder to the first)
            targets.zip(splitEvenly(xp, targets.size)).forEach { (st, share) ->
                if (share <= 0) return@forEach
                statXp[st] = (statXp[st] ?: 0) + share
                statXpEver[st] = (statXpEver[st] ?: 0) + share
                statLastGainDay[st] = maxOf(statLastGainDay[st] ?: event.day, event.day)
                decayWindows.remove(st)
                emit(EffectKind.STAT_XP, reason, share, st, sourceId = sourceId, sourceName = sourceName, value = value)
            }
            if (!exhausted) {
                val cr = (xp * config.creditsPerXpPercent / 100.0).roundToLong()
                if (cr > 0) {
                    credits += cr
                    emit(EffectKind.CREDITS, reason, cr, sourceId = sourceId, sourceName = sourceName)
                }
            }
            return xp
        }

        fun changeHp(delta: Int, reason: Reason, sourceId: String? = null, sourceName: String? = null, day: String = event.day) {
            val next = (hp + delta).coerceIn(0, config.hpMax)
            if (next != hp) {
                emit(EffectKind.HP, reason, (next - hp).toLong(), sourceId = sourceId, sourceName = sourceName, day = day)
                hp = next
            }
            if (hp == 0) { exhausted = true; counters[Keys.WAS_EXHAUSTED] = 1 }
            if (counters[Keys.WAS_EXHAUSTED] == 1L && hp >= config.phoenixHp) { counters[Keys.PHOENIX] = 1; counters[Keys.WAS_EXHAUSTED] = 0 }
            if (exhausted && hp >= config.exhaustedRecoverAtHp) exhausted = false
            if (delta < 0 && hp < config.comeback.offerBelowHp) offerComeback(ComebackTrigger.LOW_HP, closingDay = event is DayRollover)
        }

        fun loseStatXp(stat: Stat, amount: Long, reason: Reason, sourceId: String?, sourceName: String?, value: Long? = null, day: String = event.day): Long {
            val current = statXp[stat] ?: 0
            val lost = minOf(current, amount).coerceAtLeast(0)
            if (lost > 0) {
                statXp[stat] = current - lost
                emit(EffectKind.STAT_XP, reason, -lost, stat, sourceId = sourceId, sourceName = sourceName, value = value, day = day)
            }
            return lost
        }

        /** Takes [amount] split equally across [stats]; returns what each stat actually lost. */
        fun loseSplit(stats: List<Stat>, amount: Long, reason: Reason, sourceId: String?, sourceName: String?, day: String = event.day): Map<Stat, Long> =
            stats.zip(splitEvenly(amount, stats.size)).associate { (st, share) -> st to loseStatXp(st, share, reason, sourceId, sourceName, day = day) }

        /** gainXp for a stat list: the first is the primary, the rest share the XP. */
        fun gainXpFor(base: Long, stats: List<Stat>, reason: Reason, sourceId: String?, sourceName: String?, value: Long? = null, ruleModifiers: List<Modifier> = emptyList()): Long =
            gainXp(base, stats.firstOrNull(), reason, sourceId, sourceName, value, ruleModifiers, stats.drop(1))

        // ---- habits
        fun habitCompleted(e: HabitCompleted) {
            missStreaks[e.habitId] = 0
            legend?.vows?.forEach { v -> if (e.habitId in v.habitIds) vowVotes[v.vowId] = (vowVotes[v.vowId] ?: 0) + 1 }
            inc(Keys.HABIT_COMPLETED)
            max(Keys.HABIT_MAX_STREAK, e.streak.toLong())
            val bonus = minOf(config.streakBonusCapPercent, config.streakBonusPercentPerPeriod * (e.streak - 1).coerceAtLeast(0))
            val mods = if (bonus > 0) listOf(Modifier(ModifierCode.STREAK, 100 + bonus)) else emptyList()
            gainXpFor(config.base(e.difficulty), statsOf(e.stat, e.stats), Reason.HABIT_COMPLETED, e.habitId, e.habitName, e.streak.toLong(), mods)
            if (e.difficulty == Difficulty.HARD) { changeHp(config.hardCompletionHp, Reason.HARD_COMPLETION, e.habitId, e.habitName); rollHardChest() }
        }

        fun habitMissed(e: HabitMissed) {
            val miss = PendingMiss(e.id, e.occurredAt, e.day, e.habitId, e.habitName, e.stat, e.difficulty, e.explicit, e.stats)
            val closed = lastRolloverDay
            if (closed != null && e.day <= closed) settleMisses(e.day, listOf(miss)) else pendingMisses += miss
        }

        /** "Don't miss twice": the first miss right after a completion is a crack (reduced penalty). */
        private fun isCrack(m: PendingMiss) = missStreaks[m.habitId] == 0
        private fun crackScale(v: Long, m: PendingMiss): Long =
            if (isCrack(m)) (v * config.comeback.missTwiceFirstPercent + 50) / 100 else v
        private fun missHp(m: PendingMiss) = crackScale(config.missedHabitHp.getValue(m.difficulty).toLong(), m).toInt()
        private fun missXp(m: PendingMiss) = crackScale(config.base(m.difficulty) * config.missedHabitStatXpPercent / 100, m)

        fun settleMisses(day: String, misses: List<PendingMiss>) {
            if (misses.isEmpty()) return
            val pause = penaltyPause(snapshot(), day)
            if (pause != null) {
                misses.forEach { note(pause, it.habitId, it.habitName, day = day) }
                return
            }
            // The weekly rest token cancels the most expensive miss of the day.
            val sorted = misses.sortedWith(compareByDescending<PendingMiss> { missHp(it) }.thenByDescending { missXp(it) }.thenBy { it.eventId })
            sorted.forEachIndexed { i, m ->
                val reason = if (m.explicit) Reason.HABIT_FAILED else Reason.HABIT_MISSED
                if (i == 0 && restTokens > 0) {
                    restTokens -= 1
                    emit(EffectKind.REST_TOKEN, Reason.REST_TOKEN_USED, -1, sourceId = m.habitId, sourceName = m.habitName, day = day)
                    return@forEachIndexed
                }
                if ((inventory[Items.FREEZE] ?: 0) > 0) {
                    takeItem(Items.FREEZE, Reason.STREAK_FREEZE_USED, day)
                    note(Reason.STREAK_FREEZE_USED, m.habitId, m.habitName, day = day)
                    return@forEachIndexed
                }
                // always logged, even when HP/stat are already at 0 and nothing else changes
                note(reason, m.habitId, m.habitName, day = day)
                val crack = isCrack(m)
                val hpLoss = missHp(m)
                val xpLoss = missXp(m)
                if (crack) note(Reason.MISS_CRACK, m.habitId, m.habitName, value = config.comeback.missTwiceFirstPercent.toLong(), day = day)
                missStreaks[m.habitId]?.let { missStreaks[m.habitId] = it + 1 }
                changeHp(-hpLoss, reason, m.habitId, m.habitName, day)
                val lostBy = loseSplit(statsOf(m.stat, m.stats), xpLoss, reason, m.habitId, m.habitName, day = day)
                refundable += AppliedMiss(m.eventId, day, hpLoss, m.stat, lostBy.values.sum(), m.habitName, if (lostBy.size > 1) lostBy else emptyMap())
                addStatic(if (crack) config.city.staticCrack else config.city.staticStrictMiss, reason, m.habitId, m.habitName, day)
                if (missStreaks[m.habitId] == 2) offerComeback(ComebackTrigger.MISSED_TWICE, closingDay = true)
            }
        }

        fun relapse(e: Relapse) {
            relapsed += e.habitId
            val pause = penaltyPause(snapshot(), e.day)
            if (pause != null) { note(pause, e.habitId, e.habitName); return }
            note(Reason.RELAPSE, e.habitId, e.habitName)
            offerComeback(ComebackTrigger.RELAPSE, closingDay = false) // before HP, so the trigger reads "relapse"
            changeHp(-config.relapseHp.getValue(e.severity), Reason.RELAPSE, e.habitId, e.habitName)
            loseSplit(statsOf(e.stat, e.stats), config.base(e.difficulty) * config.relapseStatXpMultiplier, Reason.RELAPSE, e.habitId, e.habitName)
            shakenUntil = maxOf(shakenUntil, e.occurredAt + config.shakenDurationMillis)
            addStatic(config.city.staticRelapse.getValue(e.severity), Reason.RELAPSE, e.habitId, e.habitName)
        }

        fun cleanDay(e: CleanDayElapsed) {
            max(Keys.QUIT_MAX_CLEAN, e.cleanDays.toLong())
            if (relapsed.remove(e.habitId)) inc(Keys.BACK_ON_HORSE)
            gainXpFor(config.base(e.difficulty), statsOf(e.stat, e.stats), Reason.CLEAN_DAY, e.habitId, e.habitName, e.cleanDays.toLong())
            config.cleanDayMilestoneXp[e.cleanDays]?.let { bonus ->
                gainXpFor(bonus, statsOf(e.stat, e.stats), Reason.CLEAN_MILESTONE, e.habitId, e.habitName, e.cleanDays.toLong())
            }
        }

        // ---- tasks
        fun task(id: String, title: String, stats: List<Stat>, d: Difficulty, overdue: Boolean, parentBonus: Boolean, reason: Reason) {
            val mods = buildList {
                if (parentBonus) add(Modifier(ModifierCode.PARENT_BONUS, 100 + config.parentAllSubtasksBonusPercent))
                if (overdue) add(Modifier(ModifierCode.OVERDUE, config.overdueTaskPercent))
            }
            gainXpFor(config.base(d), stats, reason, id, title, ruleModifiers = mods)
            if (d == Difficulty.HARD) { changeHp(config.hardCompletionHp, Reason.HARD_COMPLETION, id, title); rollHardChest() }
        }

        // ---- notes
        private fun notesAllowance(want: Long): Long {
            if (notesDay != event.day) { notesDay = event.day; notesBaseToday = 0 }
            return minOf(want, (config.notesDailyCapXp - notesBaseToday).coerceAtLeast(0))
        }

        fun noteCreated(e: NoteCreated) {
            val grant = notesAllowance(config.noteCreatedXp)
            if (grant <= 0) { note(Reason.NOTES_CAP_REACHED, e.noteId, e.title); return }
            notesBaseToday += grant
            gainXp(grant, Stat.INT, Reason.NOTE_CREATED, e.noteId, e.title)
        }

        fun dailyNote(e: DailyNoteWritten) {
            if (e.words < config.dailyNoteMinWords) { note(Reason.DAILY_NOTE_TOO_SHORT, e.noteId, value = e.words.toLong()); return }
            if (lastDailyNoteDay == e.day) return // once per day
            val grant = notesAllowance(config.dailyNoteXp)
            lastDailyNoteDay = e.day
            if (grant <= 0) { note(Reason.NOTES_CAP_REACHED, e.noteId); return }
            notesBaseToday += grant
            gainXp(grant, Stat.INT, Reason.DAILY_NOTE, e.noteId, null, e.words.toLong())
        }

        // ---- finance
        fun transaction() {
            if (lastTransactionRewardDay == event.day) return
            lastTransactionRewardDay = event.day
            gainXp(config.firstTransactionOfDayXp, Stat.WLT, Reason.FIRST_TRANSACTION, null, null)
        }

        // ---- day rollover
        fun rollover(e: DayRollover) {
            val day = e.day
            // 1. misses of this day (and any older ones still pending)
            val due = pendingMisses.filter { it.day <= day }
            pendingMisses.removeAll(due)
            due.groupBy { it.day }.toSortedMap().forEach { (d, list) -> settleMisses(d, list) }
            // 2. HP recovery for an active day (a comeback reward already restored HP today)
            if (lastPositiveDay == day && comebackHpDay != day) changeHp(config.hpRecoveryPerActiveDay, Reason.HP_RECOVERY)
            // 3. inactivity decay
            decay(day)
            // 4. all-habits streak (On fire)
            when (e.allHabitsDone) {
                true -> { allHabitsStreak += 1; inc(Keys.PERFECT_DAYS) }
                false -> allHabitsStreak = 0
                null -> Unit
            }
            max(Keys.PERFECT_STREAK_MAX, allHabitsStreak.toLong())
            // 5. "Clean Slate": a closed day with no overdue task (only once tasks are in use)
            if (metrics[Keys.M_TASKS_OVERDUE] == 0L && (counters[Keys.TASKS_DONE] ?: 0) > 0) inc(Keys.CLEAN_SLATE_DAYS)
            else counters[Keys.CLEAN_SLATE_DAYS] = 0
            // 6. Neon City: district light of the day (history too), then Static, comeback, gifts
            closeLight(day)
            closeCityDay(day)
            lastRolloverDay = maxOf(lastRolloverDay ?: day, day)
        }

        // ---- Neon City (0.7): legend, Static, comeback, crits

        /** Story-layer rules run only with a character and outside vacation (DECISIONS 0.7 N4, N13). */
        private fun storyOn(day: String = event.day) = legend != null && !onVacation(day)
        private fun onVacation(day: String) = vacations.any { it.contains(day) }

        fun legendSigned(e: LegendSigned) {
            legend = Legend(
                origin = e.origin, homeStat = e.homeStat, shadows = e.shadows, vows = e.vows,
                horizonMonths = e.horizonMonths, address = e.address, heroName = e.heroName,
                seed = e.legendSeed, signedDay = e.day, signedAt = e.occurredAt, quickStart = e.quickStart,
            )
            vowVotes.clear()
            e.vows.forEach { v -> vowVotes[v.vowId] = (e.startingVotes[v.vowId] ?: 0).coerceAtLeast(0) }
            val start = config.city.staticStart.getValue(e.origin).coerceIn(0, config.city.staticMax)
            emit(EffectKind.STATIC, Reason.LEGEND_SIGNED, (start - staticCharge).toLong(), value = start.toLong())
            staticCharge = start
            idleDays = 0
            comeback = null
            note(Reason.LEGEND_SIGNED)
        }

        fun legendRevised(e: LegendRevised) {
            val lg = legend ?: return
            val vows = e.vows ?: lg.vows
            legend = lg.copy(
                homeStat = if (e.harmony) null else e.homeStat ?: lg.homeStat,
                shadows = e.shadows ?: lg.shadows,
                vows = vows,
                horizonMonths = e.horizonMonths ?: lg.horizonMonths,
                address = e.address ?: lg.address,
                heroName = e.heroName ?: lg.heroName,
            )
            vows.forEach { v -> if (v.vowId !in vowVotes) vowVotes[v.vowId] = (e.startingVotes[v.vowId] ?: 0).coerceAtLeast(0) }
            note(Reason.LEGEND_SIGNED)
        }

        fun addStatic(delta: Int, reason: Reason, sourceId: String? = null, sourceName: String? = null, day: String = event.day) {
            if (delta == 0 || !storyOn(day)) return
            val next = (staticCharge + delta).coerceIn(0, config.city.staticMax)
            if (next == staticCharge) return
            emit(EffectKind.STATIC, reason, (next - staticCharge).toLong(), sourceId = sourceId, sourceName = sourceName, value = next.toLong(), day = day)
            staticCharge = next
        }

        /**
         * Offers the comeback quest if none is open. [closingDay] = offered while closing a day,
         * so the user gets the whole next game day; otherwise the quest runs until today closes.
         */
        fun offerComeback(trigger: ComebackTrigger, closingDay: Boolean) {
            if (!storyOn() || comeback != null) return
            val expires = if (closingDay) LocalDate.parse(event.day).plusDays(1).toString() else event.day
            comeback = ComebackState(event.occurredAt, event.day, expires, trigger)
            emit(EffectKind.NOTE, Reason.COMEBACK_OFFERED, 0, value = trigger.ordinal.toLong())
        }

        /** Any positive action inside the window completes the comeback quest (spec § 7.2). */
        fun tryCompleteComeback() {
            val cb = comeback ?: return
            if (event.occurredAt <= cb.offeredAt || event.day > cb.expiresAfterDay) return
            comeback = null
            inc(Keys.COMEBACKS)
            note(Reason.COMEBACK_COMPLETED, value = cb.trigger.ordinal.toLong())
            if (shakenUntil > event.occurredAt) shakenUntil = event.occurredAt
            changeHp(config.comeback.rewardHp, Reason.COMEBACK_COMPLETED)
            comebackHpDay = event.day
            addStatic(config.comeback.rewardStatic, Reason.COMEBACK_COMPLETED)
            val xp = config.comeback.rewardXp
            if (xp > 0) { totalXp += xp; emit(EffectKind.XP, Reason.COMEBACK_COMPLETED, xp) }
        }

        private fun closeCityDay(day: String) {
            val lg = legend ?: return
            if (day < lg.signedDay) return
            if (onVacation(day)) return // vacation: Static frozen, no offers (N13)
            val active = lastPositiveDay == day
            if (active) {
                idleDays = 0
                addStatic(config.city.staticActiveDay, Reason.STATIC_ACTIVE_DAY, day = day)
            } else {
                idleDays += 1
                addStatic(config.city.staticIdleDay, Reason.STATIC_IDLE_DAY, day = day)
            }
            if (hp < config.city.staticLowHpBelow) addStatic(config.city.staticLowHpDay, Reason.STATIC_LOW_HP, day = day)
            comeback?.let { if (day >= it.expiresAfterDay) { comeback = null; note(Reason.COMEBACK_EXPIRED, value = it.trigger.ordinal.toLong(), day = day) } }
            if (idleDays >= config.comeback.offerAfterInactiveDays) offerComeback(ComebackTrigger.INACTIVE_DAYS, closingDay = true)
            if (hp < config.comeback.offerBelowHp) offerComeback(ComebackTrigger.LOW_HP, closingDay = true)
            closeGifts(day, lg.signedDay)
        }

        // ---- Neon City phase D: district energy / light, NPC gifts

        private fun addEnergy(base: Long, targets: List<Stat>) {
            if (targets.isEmpty()) return
            if (energyDay != event.day) { energyToday = emptyMap(); energyDay = event.day }
            val m = energyToday.toMutableMap()
            targets.zip(splitEvenly(base, targets.size)).forEach { (st, share) -> m[st] = (m[st] ?: 0) + share }
            energyToday = m
        }

        /** Median of a non-empty list (mean of the two middle values, rounded down). */
        private fun median(v: List<Long>): Long { val s = v.sorted(); return (s[(s.size - 1) / 2] + s[s.size / 2]) / 2 }

        /** Closes the day's energy into the 28-day buffer and moves each stat's light (spec § 3.2). Vacation days are skipped. */
        private fun closeLight(day: String) {
            val today = if (energyDay == day) energyToday else emptyMap()
            energyToday = emptyMap(); energyDay = null
            if (onVacation(day)) return
            val c = config.city
            for (st in Stat.entries) {
                val e = today[st] ?: 0
                val hist = (energyHistory[st].orEmpty() + e).takeLast(c.lightWindowDays)
                energyHistory[st] = hist
                val norm = maxOf(median(hist), c.lightFloor)
                val ratio = minOf(e * 1000 / norm, 1000L).toInt()
                val prev = lightEma[st] ?: 1000
                lightEma[st] = (ratio * 2 + prev * (c.lightEmaDays - 1)) / (c.lightEmaDays + 1)
            }
        }

        /** Light of a stat in percent; unmeasured counts as fully lit. */
        private fun lightOf(st: Stat): Int = (lightEma[st] ?: 1000) / 10

        private fun giveGift(id: String, name: String) {
            if (!gifts.add(id)) return
            note(Reason.NPC_GIFT, id, name)
            dropChest("chest:gift:$id")
        }

        /** Milestone gifts and anniversaries (spec § 8): a chest each, once, deterministic ids. */
        private fun closeGifts(day: String, signedDay: String) {
            val c = config.city
            for (st in Stat.entries) {
                litDays[st] = if (lightOf(st) >= c.lightGiftAt) (litDays[st] ?: 0) + 1 else 0
                if ((litDays[st] ?: 0) >= c.lightGiftDays) giveGift("light:${st.name}", st.name)
            }
            legend?.vows?.forEach { v -> if ((vowVotes[v.vowId] ?: 0) >= c.giftVowVotes) giveGift("votes:${v.vowId}", v.vowId) }
            val signed = LocalDate.parse(signedDay)
            val d = LocalDate.parse(day)
            if (java.time.temporal.ChronoUnit.DAYS.between(signed, d) >= c.anniversaryDay) giveGift("day:${c.anniversaryDay}", "day")
            val years = java.time.temporal.ChronoUnit.YEARS.between(signed, d)
            if (years >= 1 && signed.plusYears(years) == d) giveGift("birthday:$years", "birthday")
            val actions = (counters[Keys.HABIT_COMPLETED] ?: 0) + (counters[Keys.TASKS_DONE] ?: 0) + (counters[Keys.NOTES_CREATED] ?: 0) + (counters[Keys.TX_LOGGED] ?: 0)
            if (actions >= c.anniversaryActions) giveGift("actions:${c.anniversaryActions}", "actions")
        }

        /** Rolls the event's critical hit once (positive actions after the legend only). */
        private fun rollCrit(): Boolean {
            if (critRolled) return false
            critRolled = true
            val lg = legend ?: return false
            if (event !is PositiveAction || event.occurredAt < lg.signedAt) return false
            if (critDay != event.day) { critDay = event.day; critsToday = 0 }
            if (critsToday >= config.surprise.critsPerDayMax) return false
            if (!GameRng.of(lg.seed, event.id, "crit").chance(config.surprise.critPercent)) return false
            critsToday += 1
            note(Reason.CRITICAL_HIT)
            return true
        }

        private fun decay(day: String) {
            val d = LocalDate.parse(day)
            val paused = penaltyPause(snapshot(), day) != null
            for (stat in Stat.entries) {
                if (paused) {
                    // vacation / grace freeze the idle counter
                    statLastGainDay[stat] = maxOf(statLastGainDay[stat] ?: day, day)
                    continue
                }
                val last = LocalDate.parse(statLastGainDay[stat] ?: installDayStr)
                val idle = ChronoUnit.DAYS.between(last, d)
                if (idle <= config.decayAfterDays) continue
                val xp = statXp[stat] ?: 0
                if (xp <= 0) continue
                var window = decayWindows[stat]
                if (window == null || ChronoUnit.DAYS.between(LocalDate.parse(window.startDay), d) >= config.decayWindowDays) {
                    window = DecayWindow(day, levels.levelFor(xp))
                    decayWindows[stat] = window
                }
                val floor = levels.xpForLevel(window.startLevel - 1)
                val loss = (xp * config.decayPercentPerDay + 99) / 100 // ceil, at least 1
                val target = maxOf(floor, xp - loss)
                if (target < xp) loseStatXp(stat, xp - target, Reason.DECAY, null, null, value = idle)
            }
        }

        // ---- Neon City (0.7) phase C: weekly board, quests, chests, inventory

        /** New ISO week: close the tally and drop last week's board (no penalty, spec § 5.1). */
        fun rotateQuestWeek() {
            val week = GameClock.weekId(LocalDate.parse(event.day))
            val t = tally
            if (t == null) tally = WeekTally(week)
            else if (week > t.weekId) {
                pastTallies += t
                while (pastTallies.size > config.quest.baselineWeeks) pastTallies.removeAt(0)
                tally = WeekTally(week)
            }
            val bd = board ?: return
            if (week <= bd.weekId) return
            bd.accepted.filterValues { !it.done }.keys.forEach { note(Reason.QUEST_EXPIRED, it) }
            lastBoardTemplates = bd.offers.map { it.templateId }.toSet()
            board = null
        }

        fun boardGenerated(e: BoardGenerated) {
            if (!storyOn() || legend == null) return
            if (e.weekId != GameClock.weekId(LocalDate.parse(e.day))) return
            if (board?.weekId == e.weekId) return
            board = WeekBoard(e.weekId, e.offers, e.reserve)
            note(Reason.BOARD_GENERATED, sourceName = e.weekId, value = e.offers.size.toLong())
        }

        fun questAccepted(e: QuestAccepted) {
            val bd = board
            val offer = bd?.offers?.firstOrNull { it.offerId == e.offerId }
            val ok = bd != null && offer != null && bd.weekId == e.weekId && e.offerId !in bd.accepted &&
                bd.accepted.size < config.quest.acceptMax && BoardGenerator.canAccept(e.day, config.quest)
            if (!ok) { note(Reason.QUEST_REJECTED, e.offerId); return }
            board = bd!!.copy(accepted = bd.accepted + (e.offerId to AcceptedQuest(e.tier, offer!!.target(e.tier))))
            note(Reason.QUEST_ACCEPTED, e.offerId, offer.templateId, value = e.tier.ordinal.toLong())
        }

        fun questRerolled(e: QuestRerolled) {
            val bd = board
            val i = bd?.offers?.indexOfFirst { it.offerId == e.offerId } ?: -1
            val ok = bd != null && bd.weekId == e.weekId && i >= 0 && e.offerId !in bd.accepted &&
                bd.rerollsUsed < config.quest.rerollsPerWeek + bd.extraRerolls && bd.rerollsUsed < bd.reserve.size &&
                BoardGenerator.canAccept(e.day, config.quest)
            if (!ok) { note(Reason.QUEST_REJECTED, e.offerId); return }
            val next = bd!!.reserve[bd.rerollsUsed]
            board = bd.copy(offers = bd.offers.toMutableList().also { it[i] = next }, rerollsUsed = bd.rerollsUsed + 1)
            note(Reason.QUEST_REROLLED, next.offerId, next.templateId)
        }

        /** Counts this event for the tally (all history) and for accepted quests (after acceptance, N8). */
        private fun countQuests() {
            val hits = QuestMetrics.hits(event, legend, config.dailyNoteMinWords)
            if (hits.isEmpty()) return
            tally?.let { t ->
                val counts = t.counts.toMutableMap()
                val days = t.lastDay.toMutableMap()
                hits.distinct().forEach { k ->
                    if (k.startsWith("vow:")) return@forEach
                    if (QuestMetrics.isDayKey(k)) { if (days[k] == event.day) return@forEach; days[k] = event.day }
                    counts[k] = (counts[k] ?: 0) + 1
                }
                tally = t.copy(counts = counts, lastDay = days)
            }
            val bd = board ?: return
            if (!storyOn()) return
            var changed = false
            val accepted = bd.accepted.mapValues { (offerId, q) ->
                if (q.done) return@mapValues q
                val offer = bd.offers.firstOrNull { it.offerId == offerId } ?: return@mapValues q
                var next = q
                if (offer.metric == QuestMetrics.VOW_EACH) {
                    val seen = q.seen + hits.filter { it.startsWith("vow:") }
                    if (seen.size != q.seen.size) next = q.copy(seen = seen, progress = seen.size)
                } else if (offer.metric in hits) {
                    if (QuestMetrics.isDayKey(offer.metric) || offer.templateId.endsWith("_days")) {
                        if (q.lastDay != event.day) next = q.copy(progress = q.progress + 1, lastDay = event.day)
                    } else next = q.copy(progress = q.progress + 1)
                }
                if (next === q) return@mapValues q
                changed = true
                emit(EffectKind.NOTE, Reason.QUEST_PROGRESS, minOf(next.progress, next.target).toLong(), sourceId = offerId, sourceName = offer.templateId, value = next.target.toLong())
                if (next.progress >= next.target) next = next.copy(done = true).also { completeQuest(bd.weekId, offer, it) }
                next
            }
            if (!changed) return
            var nb = bd.copy(accepted = accepted)
            if (!nb.weeklyChest && nb.accepted.size >= config.quest.acceptMax && nb.accepted.values.all { it.done }) {
                nb = nb.copy(weeklyChest = true)
                note(Reason.WEEKLY_CHEST, sourceName = nb.weekId)
                dropChest("chest:${nb.weekId}:week")
            }
            board = nb
        }

        /** Quest reward (N9): XP to the district stat(s), past the soft cap and without buffs. */
        private fun completeQuest(weekId: String, offer: QuestOffer, q: AcceptedQuest) {
            val tier = q.tier.ordinal
            note(Reason.QUEST_COMPLETED, offer.offerId, offer.templateId, value = tier.toLong())
            val xp = config.quest.tierXp.getOrElse(tier) { 0 }
            if (xp > 0) {
                totalXp += xp
                emit(EffectKind.XP, Reason.QUEST_COMPLETED, xp, offer.rewardStats.firstOrNull(), sourceId = offer.offerId, sourceName = offer.templateId)
                offer.rewardStats.zip(splitEvenly(xp, offer.rewardStats.size)).forEach { (st, share) ->
                    if (share <= 0) return@forEach
                    statXp[st] = (statXp[st] ?: 0) + share
                    statXpEver[st] = (statXpEver[st] ?: 0) + share
                    statLastGainDay[st] = maxOf(statLastGainDay[st] ?: event.day, event.day)
                    decayWindows.remove(st)
                    emit(EffectKind.STAT_XP, Reason.QUEST_COMPLETED, share, st, sourceId = offer.offerId)
                }
            }
            val cr = config.quest.tierCredits.getOrElse(tier) { 0 }
            if (cr > 0) { credits += cr; emit(EffectKind.CREDITS, Reason.QUEST_COMPLETED, cr, sourceId = offer.offerId) }
            val lg = legend ?: return
            if (q.tier == QuestTier.GOLD) {
                val chestId = "chest:$weekId:${offer.offerId}:gold"
                if (GameRng.of(lg.seed, chestId, "gold_chest").chance(config.quest.goldChestPercent)) dropChest(chestId)
            }
        }

        private fun rollHardChest() {
            val lg = legend ?: return
            if (!storyOn() || event.occurredAt < lg.signedAt) return
            val chestId = "chest:${event.id}"
            if (GameRng.of(lg.seed, chestId, "hard_chest").chance(config.surprise.hardChestPercent)) dropChest(chestId)
        }

        private fun dropChest(chestId: String) {
            if (chests.any { it.chestId == chestId }) return
            chests += Chest(chestId, event.day)
            emit(EffectKind.CHEST, Reason.CHEST_DROPPED, 1, sourceId = chestId)
        }

        fun chestOpened(e: ChestOpened) {
            val lg = legend
            val chest = chests.firstOrNull { it.chestId == e.chestId }
            if (lg == null || chest == null) { note(Reason.ITEM_REFUSED, e.chestId); return }
            chests.remove(chest)
            emit(EffectKind.CHEST, Reason.CHEST_OPENED, -1, sourceId = e.chestId)
            val sp = config.surprise
            val rng = GameRng.of(lg.seed, e.chestId, "loot")
            val roll = rng.nextInt(100)
            when {
                roll < sp.lootCreditsBand -> lootCredits(sp.lootCreditsMin + rng.nextInt((sp.lootCreditsMax - sp.lootCreditsMin + 1).toInt()), e.chestId)
                roll < sp.lootConsumableBand -> {
                    val item = Items.CONSUMABLES[rng.nextInt(Items.CONSUMABLES.size)]
                    val max = config.consumables.maxHeld[item]
                    if (max != null && (inventory[item] ?: 0) >= max) lootCredits(config.consumables.overflowCredits, e.chestId)
                    else giveItem(item, Reason.LOOT, e.chestId)
                }
                roll < sp.lootVoucherBand -> {
                    val r = rng.nextInt(100)
                    val rarity = when { r < sp.voucherCommonBand -> Rarity.COMMON; r < sp.voucherRareBand -> Rarity.RARE; else -> Rarity.EPIC }
                    giveItem(Items.voucher(rarity), Reason.LOOT, e.chestId)
                }
                else -> {
                    shards += 1
                    emit(EffectKind.ITEM, Reason.LOOT, 1, sourceId = SHARD, sourceName = e.chestId, value = shards.toLong())
                    if (shards >= sp.shardsForLegendary) {
                        shards -= sp.shardsForLegendary
                        emit(EffectKind.ITEM, Reason.LOOT, -sp.shardsForLegendary.toLong(), sourceId = SHARD, value = shards.toLong())
                        giveItem(Items.voucher(Rarity.LEGENDARY), Reason.LOOT, e.chestId)
                    }
                }
            }
        }

        private fun lootCredits(cr: Long, chestId: String) {
            credits += cr
            emit(EffectKind.CREDITS, Reason.LOOT, cr, sourceId = chestId)
        }

        private fun giveItem(item: String, reason: Reason, source: String? = null) {
            inventory[item] = (inventory[item] ?: 0) + 1
            emit(EffectKind.ITEM, reason, 1, sourceId = item, sourceName = source, value = inventory[item]!!.toLong())
        }

        /** Takes one; false (nothing changes) when there is none: the inventory never goes below 0 (N12). */
        private fun takeItem(item: String, reason: Reason, day: String = event.day): Boolean {
            val have = inventory[item] ?: 0
            if (have <= 0) return false
            inventory[item] = have - 1
            emit(EffectKind.ITEM, reason, -1, sourceId = item, value = (have - 1).toLong(), day = day)
            return true
        }

        fun consumableBought(e: ConsumableBought) {
            val price = config.consumables.prices[e.itemId]
            val max = config.consumables.maxHeld[e.itemId]
            when {
                price == null || legend == null -> note(Reason.ITEM_REFUSED, e.itemId)
                max != null && (inventory[e.itemId] ?: 0) >= max -> note(Reason.ITEM_REFUSED, e.itemId)
                price > credits -> note(Reason.NOT_ENOUGH_CREDITS, e.itemId, value = price)
                else -> {
                    credits -= price
                    emit(EffectKind.CREDITS, Reason.ITEM_BOUGHT, -price, sourceId = e.itemId)
                    giveItem(e.itemId, Reason.ITEM_BOUGHT)
                }
            }
        }

        fun itemUsed(e: ItemUsed) {
            val ok = when (e.itemId) {
                Items.POTION -> potionDay != e.day
                Items.FOCUS -> e.stat != null && focusDay != e.day
                Items.REROLL -> board != null
                else -> false // the streak freeze works by itself; vouchers go through the wardrobe
            }
            if (!ok || !takeItem(e.itemId, Reason.ITEM_USED)) { note(Reason.ITEM_REFUSED, e.itemId); return }
            when (e.itemId) {
                Items.POTION -> { potionDay = e.day; changeHp(config.consumables.potionHp, Reason.ITEM_USED, e.itemId) }
                Items.FOCUS -> { focusDay = e.day; focusStat = e.stat; note(Reason.ITEM_USED, e.itemId, value = e.stat!!.ordinal.toLong()) }
                Items.REROLL -> board = board?.let { it.copy(extraRerolls = it.extraRerolls + 1) }
            }
        }

        // ---- misc
        fun achievement(e: AchievementUnlocked) {
            if (e.xp > 0) {
                totalXp += e.xp
                emit(EffectKind.XP, Reason.ACHIEVEMENT, e.xp, sourceId = e.achievementId)
            }
            if (e.credits > 0) {
                credits += e.credits
                emit(EffectKind.CREDITS, Reason.ACHIEVEMENT, e.credits, sourceId = e.achievementId)
            }
        }

        fun purchase(e: ItemPurchased) {
            e.voucher?.let { r ->
                if ((inventory[Items.voucher(r)] ?: 0) <= 0) { note(Reason.ITEM_REFUSED, e.itemId); return }
                takeItem(Items.voucher(r), Reason.ITEM_PURCHASED)
                note(Reason.ITEM_PURCHASED, e.itemId)
                return
            }
            if (e.price > credits) { note(Reason.NOT_ENOUGH_CREDITS, e.itemId, value = e.price); return }
            credits -= e.price
            emit(EffectKind.CREDITS, Reason.ITEM_PURCHASED, -e.price, sourceId = e.itemId)
        }

        fun vacation(e: VacationScheduled) {
            val (from, to) = if (e.from <= e.to) e.from to e.to else e.to to e.from
            vacations += DayRange(from, to)
            note(Reason.VACATION_SCHEDULED, sourceName = "$from..$to")
        }

        fun cancelVacation(e: VacationCancelled) {
            val (from, to) = if (e.from <= e.to) e.from to e.to else e.to to e.from
            if (vacations.remove(DayRange(from, to))) note(Reason.VACATION_CANCELLED, sourceName = "$from..$to")
        }

        fun manualToken(e: RestTokenApplied) {
            val target = refundable.firstOrNull { it.eventId == e.targetEventId }
            if (target == null || restTokens <= 0) { note(Reason.REST_TOKEN_NONE, e.targetEventId); return }
            restTokens -= 1
            refundable.remove(target)
            emit(EffectKind.REST_TOKEN, Reason.REST_TOKEN_USED, -1, sourceName = target.habitName)
            changeHp(target.hp, Reason.REST_TOKEN_USED, sourceName = target.habitName)
            target.lostByStat.ifEmpty { mapOf(target.stat to target.statXp) }.forEach { (st, amount) ->
                if (amount <= 0) return@forEach
                statXp[st] = (statXp[st] ?: 0) + amount
                emit(EffectKind.STAT_XP, Reason.REST_TOKEN_USED, amount, st, sourceName = target.habitName)
            }
        }

        // ---- level / buff diffs, then the new state
        /**
         * Unlocks every achievement whose condition now holds and that isn't unlocked yet (an id
         * is never unlocked twice). Rewards can level the hero up, which can unlock more: loop.
         */
        private fun evaluateAchievements() {
            repeat(3) {
                val ctx = AchievementContext(snapshot(), levels, installDay)
                val newly = Achievements.all.filter { it.id !in unlocked && it.measure(ctx) >= it.target }
                if (newly.isEmpty()) return
                for (a in newly) {
                    unlocked[a.id] = event.day
                    emit(EffectKind.ACHIEVEMENT, Reason.ACHIEVEMENT, a.number.toLong(), sourceId = a.id, value = a.rarity.ordinal.toLong())
                    val xp = if (config.achievementRewards) Achievements.xp(config, a.rarity) else 0
                    val cr = if (config.achievementRewards) Achievements.credits(config, a.rarity) else 0
                    if (xp > 0) { totalXp += xp; emit(EffectKind.XP, Reason.ACHIEVEMENT, xp, sourceId = a.id) }
                    if (cr > 0) { credits += cr; emit(EffectKind.CREDITS, Reason.ACHIEVEMENT, cr, sourceId = a.id) }
                }
            }
        }

        fun finish(): Step {
            countQuests()
            evaluateAchievements()
            val next = snapshot()
            val levelBefore = levels.levelFor(orig.totalXp)
            val levelAfter = levels.levelFor(next.totalXp)
            if (levelAfter > levelBefore) emit(EffectKind.LEVEL_UP, Reason.LEVEL_UP, levelAfter.toLong(), value = levelBefore.toLong())
            for (stat in Stat.entries) {
                val a = levels.levelFor(orig.statXp[stat] ?: 0)
                val b2 = levels.levelFor(next.statXp[stat] ?: 0)
                if (a != b2) emit(EffectKind.STAT_LEVEL, Reason.STAT_LEVEL_CHANGED, b2.toLong(), stat, value = a.toLong())
            }
            val before = activeBuffs(orig, event.occurredAt)
            val after = activeBuffs(next, event.occurredAt)
            (after - before).forEach { emit(EffectKind.BUFF_ON, Reason.BUFF_CHANGED, 0, buff = it) }
            (before - after).forEach { emit(EffectKind.BUFF_OFF, Reason.BUFF_CHANGED, 0, buff = it) }
            return Step(next, effects)
        }
    }

    companion object {
        private const val MAX_REFUNDABLE = 50
        /** Effect sourceId for legendary shards. */
        const val SHARD = "shard"
    }
}
