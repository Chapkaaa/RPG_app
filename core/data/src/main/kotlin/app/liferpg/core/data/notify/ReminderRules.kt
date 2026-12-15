package app.liferpg.core.data.notify

import app.liferpg.core.data.habits.HabitCard
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsOverview
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.habits.ScheduleType
import app.liferpg.core.data.habits.StreakUnit
import app.liferpg.core.data.settings.NotificationPrefs
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/**
 * When and whether to notify (spec §10). Pure, so every rule is unit-tested; the Android side
 * (alarms, WorkManager, channels) only asks these questions.
 */
object ReminderRules {

    const val LOW_HP = 30
    const val STREAK_AT_RISK_MIN = 3
    val QUIT_MILESTONES = listOf(1, 3, 7, 14, 30, 60, 90, 180, 365)
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Quiet window [start, end) in minutes after midnight; may wrap past midnight (23:00–08:00). */
    fun inQuiet(minute: Int, p: NotificationPrefs): Boolean {
        if (!p.quietHours || p.quietStartMinutes == p.quietEndMinutes) return false
        val s = p.quietStartMinutes
        val e = p.quietEndMinutes
        return if (s < e) minute in s until e else minute >= s || minute < e
    }

    fun minuteOf(t: ZonedDateTime): Int = t.hour * 60 + t.minute

    /** Next time-of-day [minute] strictly after [now] (today or tomorrow). */
    fun next(minute: Int, now: ZonedDateTime): ZonedDateTime {
        val today = now.truncatedTo(ChronoUnit.DAYS).plusMinutes(minute.toLong())
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** Next [dayOfWeek] (1 = Monday) at [minute], strictly after [now]. */
    fun nextWeekly(dayOfWeek: Int, minute: Int, now: ZonedDateTime): ZonedDateTime {
        val dow = DayOfWeek.of(dayOfWeek.coerceIn(1, 7))
        val candidate = now.truncatedTo(ChronoUnit.DAYS).with(TemporalAdjusters.nextOrSame(dow)).plusMinutes(minute.toLong())
        return if (candidate.isAfter(now)) candidate else candidate.plusWeeks(1)
    }

    /** Positive habits still open today (due, nothing logged). */
    fun habitsLeft(o: HabitsOverview): List<HabitCard> =
        o.cards.filter { it.habit.kind == HabitKind.POSITIVE && !it.habit.archived && it.dueToday && it.todayState == null }

    /** Open habits whose day streak (≥ 3) breaks if today is missed. */
    fun atRisk(o: HabitsOverview): List<HabitCard> =
        habitsLeft(o).filter { it.streak.unit == StreakUnit.DAYS && it.streak.current >= STREAK_AT_RISK_MIN }

    /** A habit reminder fires only if the habit is still open today and quiet hours allow it. */
    fun shouldRemind(card: HabitCard?, p: NotificationPrefs, minuteNow: Int): Boolean {
        if (!p.habitReminders || card == null) return false
        val h = card.habit
        if (h.kind != HabitKind.POSITIVE || h.archived || h.reminderMinutes == null) return false
        if (card.todayState != null) return false
        val open = when {
            card.dueToday -> true
            // N per week / month: remind while the period's target isn't met yet
            card.periodProgress != null -> card.periodProgress.first < card.periodProgress.second
            // "log when I do it": the user asked for this reminder time explicitly
            else -> h.schedule == ScheduleType.OPTIONAL
        }
        if (!open) return false
        return !inQuiet(minuteNow, p) || h.reminderIgnoresQuiet
    }

    /** Generated notifications (check-in, streak, milestones, HP, summary) always respect quiet hours. */
    fun allowedNow(minuteNow: Int, p: NotificationPrefs): Boolean = !inQuiet(minuteNow, p)

    /** Next quit milestone after [now] for a counter started at [startMillis]: (days, at). */
    fun nextMilestone(startMillis: Long, now: Long): Pair<Int, Long>? =
        QUIT_MILESTONES.map { it to startMillis + it * DAY_MS }.firstOrNull { it.second > now }

    /** The milestone reached in (from, to], if any (largest one). */
    fun milestoneBetween(startMillis: Long, from: Long, to: Long): Int? =
        QUIT_MILESTONES.lastOrNull { val at = startMillis + it * DAY_MS; at in (from + 1)..to }

    /** Low-HP warning only when HP *drops* below 30 (once until it recovers to 30+). */
    fun lowHpCrossed(previous: Int?, hp: Int): Boolean = hp < LOW_HP && (previous == null || previous >= LOW_HP)
}

/**
 * The one way to complete a habit from anywhere: the in-app button, the Habits widget and the
 * "Mark done" notification action all call this, so they create the same engine event
 * (`HabitCompleted` through [HabitsRepository.markDone]) and give the same XP.
 */
class HabitActions @Inject constructor(
    private val habits: HabitsRepository,
    private val refreshers: Set<@JvmSuppressWildcards WidgetRefresher>,
) {
    enum class Source { APP, WIDGET, NOTIFICATION }

    /** Marks [habitId] done today. [source] only tells where the tap came from (never changes the reward). */
    suspend fun complete(habitId: String, @Suppress("UNUSED_PARAMETER") source: Source) {
        habits.markDone(habitId)
        refreshers.forEach { runCatching { it.refreshAll() } }
    }
}

/** Implemented by the widgets module: redraw every home-screen widget now. */
fun interface WidgetRefresher {
    suspend fun refreshAll()
}

/** Work each feature module needs when the process starts (channels, schedules, observers). */
fun interface AppStartHook {
    fun onAppStart()
}
