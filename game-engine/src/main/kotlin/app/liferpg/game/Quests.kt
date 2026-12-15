package app.liferpg.game

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.ceil

/** Risk tier picked when a quest is accepted (spec § 5.2). */
@Serializable
enum class QuestTier { BRONZE, SILVER, GOLD }

/**
 * One card of the weekly board. [metric] is what the quest counts (see [QuestMetrics]);
 * [targets] holds the Bronze/Silver/Gold targets; [rewardStats] receive the XP (N9).
 * [sourceName] is a habit/task name for wild cards (shown as data, not prose).
 */
@Serializable
data class QuestOffer(
    val offerId: String,
    val templateId: String,
    val stat: Stat? = null,
    val metric: String,
    val targets: List<Int>,
    val rewardStats: List<Stat>,
    val sourceId: String? = null,
    val sourceName: String? = null,
) {
    fun target(tier: QuestTier): Int = targets.getOrElse(tier.ordinal) { targets.last() }
}

/** The board of one ISO week, written once by the app (N6) with the id `board:<weekId>`. */
@Serializable @SerialName("board_generated")
data class BoardGenerated(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val weekId: String,
    val offers: List<QuestOffer>,
    /** Replacement cards for rerolls, taken in order. */
    val reserve: List<QuestOffer> = emptyList(),
) : GameEvent

@Serializable @SerialName("quest_accepted")
data class QuestAccepted(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val weekId: String,
    val offerId: String,
    val tier: QuestTier,
) : GameEvent

@Serializable @SerialName("quest_rerolled")
data class QuestRerolled(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val weekId: String,
    val offerId: String,
) : GameEvent

/** Opens a chest from the inventory; its content is `rng(chestId)` (spec § 8). */
@Serializable @SerialName("chest_opened")
data class ChestOpened(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val chestId: String,
) : GameEvent

/** Buys a consumable (spec § 8.1) for its [ConsumableConfig] price. */
@Serializable @SerialName("consumable_bought")
data class ConsumableBought(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val itemId: String,
) : GameEvent

/** Uses a consumable. [stat] is the target of a focus scroll. */
@Serializable @SerialName("item_used")
data class ItemUsed(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val itemId: String,
    val stat: Stat? = null,
) : GameEvent

/** Consumable ids (inventory keys). */
object Items {
    const val FREEZE = "streak_freeze"
    const val POTION = "potion"
    const val FOCUS = "focus_scroll"
    const val REROLL = "board_reroll"
    val CONSUMABLES = listOf(FREEZE, POTION, FOCUS, REROLL)

    /** Wardrobe voucher of a rarity: redeemed for one free wardrobe item of that rarity. */
    fun voucher(r: Rarity) = "voucher.${r.name}"
}

@Serializable
data class AcceptedQuest(
    val tier: QuestTier,
    val target: Int,
    val progress: Int = 0,
    val done: Boolean = false,
    /** Last day counted, for "days with …" metrics. */
    val lastDay: String? = null,
    /** Distinct keys seen, for "each vow" quests. */
    val seen: Set<String> = emptySet(),
)

@Serializable
data class WeekBoard(
    val weekId: String,
    val offers: List<QuestOffer>,
    val reserve: List<QuestOffer> = emptyList(),
    val accepted: Map<String, AcceptedQuest> = emptyMap(),
    val rerollsUsed: Int = 0,
    val extraRerolls: Int = 0,
    val weeklyChest: Boolean = false,
)

/** Counts of quest metrics in one ISO week; feeds the next boards' baselines. */
@Serializable
data class WeekTally(val weekId: String, val counts: Map<String, Int> = emptyMap(), val lastDay: Map<String, String> = emptyMap())

@Serializable
data class Chest(val chestId: String, val day: String)

/**
 * What an event counts for (spec § 5.3). Keys: `stat_actions:<S>`, `stat_days:<S>`, `habit_stat:<S>`,
 * `hard_stat:<S>`, `habit:<id>`, `task:<id>`, `clean:<id>`, `vow:<vowId>`, `notes`, `daily_notes`,
 * `tasks_done`, `tasks_on_time`, `tx_days`, `clean_days`, `active_days`, `perfect_days`.
 * Keys in [DAY_KEYS] count at most once per game day.
 */
object QuestMetrics {
    const val VOW_EACH = "vow_each"

    fun isDayKey(key: String) = key.startsWith("stat_days:") || key == "tx_days" || key == "active_days" || key == "perfect_days"

    fun hits(e: GameEvent, legend: Legend?, dailyNoteMinWords: Int): List<String> = buildList {
        fun stats(primary: Stat, all: List<Stat>) = statsOf(primary, all).forEach { add("stat_actions:$it"); add("stat_days:$it") }
        when (e) {
            is HabitCompleted -> {
                stats(e.stat, e.stats)
                statsOf(e.stat, e.stats).forEach { add("habit_stat:$it"); if (e.difficulty == Difficulty.HARD) add("hard_stat:$it") }
                add("habit:${e.habitId}"); add("active_days")
                legend?.vows?.forEach { v -> if (e.habitId in v.habitIds) add("vow:${v.vowId}") }
            }
            is TaskCompleted -> {
                stats(e.stat, e.stats)
                if (e.difficulty == Difficulty.HARD) statsOf(e.stat, e.stats).forEach { add("hard_stat:$it") }
                add("tasks_done"); if (!e.overdue) add("tasks_on_time"); add("task:${e.taskId}"); add("active_days")
            }
            is SubtaskCompleted -> {
                stats(e.stat, e.stats)
                add("tasks_done"); if (!e.overdue) add("tasks_on_time"); add("active_days")
            }
            is NoteCreated -> { stats(Stat.INT, emptyList()); add("notes"); add("active_days") }
            is DailyNoteWritten -> if (e.words >= dailyNoteMinWords) { stats(Stat.INT, emptyList()); add("daily_notes"); add("active_days") }
            is TransactionLogged -> { stats(Stat.WLT, emptyList()); add("tx_days"); add("active_days") }
            is BudgetKept -> { stats(Stat.WLT, emptyList()); add("active_days") }
            is SavingsGoalReached -> { stats(Stat.WLT, emptyList()); add("active_days") }
            is CleanDayElapsed -> { stats(e.stat, e.stats); add("clean_days"); add("clean:${e.habitId}") }
            is DayRollover -> if (e.allHabitsDone == true) add("perfect_days")
            else -> Unit
        }
    }
}

/** A quest template of the bank (spec § 5.3). [metric] may contain `{S}` (the stat) or `{id}` (a source). */
data class QuestTemplate(val id: String, val stat: Stat?, val metric: String, val dayCap: Boolean = false, val fixedTarget: Int? = null)

data class BoardContent(val offers: List<QuestOffer>, val reserve: List<QuestOffer>)

/** Candidate sources from the app for wild cards (live data, recorded into the board event). */
data class BoardSource(val id: String, val name: String, val stats: List<Stat>)

data class BoardInput(
    val weekId: String,
    val monday: LocalDate,
    val legend: Legend,
    /** Up to the last 4 closed weeks. */
    val tallies: List<WeekTally>,
    val lastWeekTemplates: Set<String>,
    /** Stats that have at least one live habit or open task. */
    val usedStats: Set<Stat>,
    val vowHabits: List<BoardSource>,
    val shadowTrackers: List<BoardSource>,
    val oldestTask: BoardSource?,
)

/** Pure, deterministic board generator (N6). Same input → same board. */
object BoardGenerator {
    val TEMPLATES: List<QuestTemplate> = buildList {
        Stat.entries.forEach { s ->
            add(QuestTemplate("${s.name.lowercase()}_actions", s, "stat_actions:{S}"))
            add(QuestTemplate("${s.name.lowercase()}_days", s, "stat_days:{S}", dayCap = true))
            add(QuestTemplate("${s.name.lowercase()}_habits", s, "habit_stat:{S}"))
        }
        add(QuestTemplate("str_hard", Stat.STR, "hard_stat:{S}"))
        add(QuestTemplate("int_notes", Stat.INT, "notes"))
        add(QuestTemplate("int_daily_notes", Stat.INT, "daily_notes", dayCap = true))
        add(QuestTemplate("dis_on_time", Stat.DIS, "tasks_on_time"))
        add(QuestTemplate("dis_tasks", Stat.DIS, "tasks_done"))
        add(QuestTemplate("dis_perfect_days", Stat.DIS, "perfect_days", dayCap = true))
        add(QuestTemplate("wlt_tx_days", Stat.WLT, "tx_days", dayCap = true))
        add(QuestTemplate("wil_clean_days", Stat.WIL, "clean_days"))
        add(QuestTemplate("wild_vow_habit", null, "habit:{id}"))
        add(QuestTemplate("wild_vow_each", null, QuestMetrics.VOW_EACH))
        add(QuestTemplate("wild_shadow_clean", null, "clean:{id}", dayCap = true))
        add(QuestTemplate("wild_oldest_task", null, "task:{id}", fixedTarget = 1))
        add(QuestTemplate("wild_active_days", null, "active_days", dayCap = true))
    }

    fun generate(input: BoardInput, cfg: QuestConfig): BoardContent {
        val rng = GameRng.of(input.legend.seed, input.weekId, "board")
        val avg = { key: String ->
            val weeks = input.tallies.takeLast(cfg.baselineWeeks)
            if (weeks.isEmpty()) 0.0 else weeks.sumOf { it.counts[key] ?: 0 }.toDouble() / weeks.size
        }
        val nightShift = input.legend.origin == Origin.NIGHT_SHIFT &&
            java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(input.legend.signedDay), input.monday) < cfg.nightShiftDays

        fun targets(t: QuestTemplate, key: String): List<Int> {
            t.fixedTarget?.let { f -> return List(3) { f } }
            if (t.metric == QuestMetrics.VOW_EACH) { val n = input.legend.vows.size.coerceAtLeast(1); return List(3) { n } }
            var base = avg(key)
            if (nightShift) base = base * cfg.nightShiftTargetPercent / 100.0
            val cap = if (t.dayCap) 7 else Int.MAX_VALUE
            val bronze = maxOf(ceil(base * cfg.tierPercent[0] / 100.0).toInt(), cfg.boardMinTarget).coerceAtMost(cap)
            val silver = maxOf(ceil(base * cfg.tierPercent[1] / 100.0).toInt(), bronze + cfg.tierMinIncrement[1]).coerceAtMost(cap)
            val gold = maxOf(ceil(base * cfg.tierPercent[2] / 100.0).toInt(), bronze + cfg.tierMinIncrement[2]).coerceAtMost(cap)
            return listOf(bronze, silver, gold)
        }

        fun offer(t: QuestTemplate, n: Int, src: BoardSource? = null): QuestOffer {
            val metric = t.metric.replace("{S}", t.stat?.name ?: "").replace("{id}", src?.id ?: "")
            val reward = t.stat?.let { listOf(it) } ?: src?.stats?.ifEmpty { null } ?: Stat.entries.toList()
            return QuestOffer("${input.weekId}:$n", t.id, t.stat, metric, targets(t, metric), reward, src?.id, src?.name)
        }

        /** Stat templates with data (or the generic "actions" one for a used stat). */
        fun statPool(s: Stat): List<QuestTemplate> = TEMPLATES.filter { it.stat == s }.filter { t ->
            val key = t.metric.replace("{S}", s.name)
            t.id.endsWith("_actions") || avg(key) > 0.0
        }

        fun wildPool(): List<Pair<QuestTemplate, BoardSource?>> = buildList {
            TEMPLATES.filter { it.stat == null }.forEach { t ->
                when (t.id) {
                    "wild_vow_habit" -> input.vowHabits.forEach { add(t to it) }
                    "wild_vow_each" -> if (input.legend.vows.size >= 2) add(t to null)
                    "wild_shadow_clean" -> input.shadowTrackers.forEach { add(t to it) }
                    "wild_oldest_task" -> input.oldestTask?.let { add(t to it) }
                    else -> add(t to null)
                }
            }
        }

        fun <T> pick(list: List<T>, avoid: (T) -> Boolean): T? {
            val fresh = list.filterNot(avoid)
            val from = fresh.ifEmpty { list }
            return if (from.isEmpty()) null else from[rng.nextInt(from.size)]
        }

        val offers = ArrayList<QuestOffer>()
        val usedTemplates = HashSet<String>()
        var n = 0
        // Districts: skip unused stats; when all five are used, drop the one with the largest recent share.
        val used = Stat.entries.filter { it in input.usedStats }
        val districts = if (used.size >= cfg.boardOffers) {
            val strongest = used.maxWith(compareBy<Stat> { avg("stat_actions:${it.name}") }.thenBy { -it.ordinal })
            used - strongest
        } else used
        for (s in districts.take(cfg.boardOffers - 1)) {
            val t = pick(statPool(s)) { it.id in input.lastWeekTemplates } ?: continue
            offers += offer(t, n++); usedTemplates += t.id
        }
        val wild = wildPool().toMutableList()
        while (offers.size < cfg.boardOffers && wild.isNotEmpty()) {
            val (t, src) = pick(wild) { it.first.id in input.lastWeekTemplates || it.first.id in usedTemplates } ?: break
            wild.remove(t to src)
            offers += offer(t, n++, src); usedTemplates += t.id
        }
        // Reserve for rerolls: other templates, any stat or wild.
        val reserve = ArrayList<QuestOffer>()
        val restStat = Stat.entries.filter { it in input.usedStats }.flatMap { s -> statPool(s) }.filter { it.id !in usedTemplates }.toMutableList()
        repeat(cfg.reserveOffers) {
            val t = pick(restStat) { it.id in input.lastWeekTemplates } ?: return@repeat
            restStat.remove(t)
            reserve += offer(t, n++)
        }
        return BoardContent(offers, reserve)
    }

    /** Thursday inclusive by default (spec § 5.1). */
    fun canAccept(day: String, cfg: QuestConfig): Boolean = LocalDate.parse(day).dayOfWeek.value <= cfg.acceptUntilDayOfWeek

    /** Deterministic id of a week's board event (N7). */
    fun eventId(weekId: String) = "board:$weekId"
}

