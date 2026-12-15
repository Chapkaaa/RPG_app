package app.liferpg.feature.reminders

import androidx.core.content.edit
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.notify.ReminderRules
import app.liferpg.core.data.settings.NotificationPrefs
import app.liferpg.core.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps every reminder scheduled (spec §10):
 * - **habit reminders** → `AlarmManager`: exact (`setExactAndAllowWhileIdle`) when the app may
 *   schedule exact alarms, otherwise `setWindow` with a 10-minute window (Settings says so);
 * - **check-in, streak-at-risk, weekly summary, quit milestones** → one-time WorkManager jobs
 *   (unique names, replaced on every sync) that reschedule themselves after running.
 * Called on app start, after every day rollover, when habits or settings change, and after
 * reboot / time change / exact-alarm permission change.
 */
@Singleton
class ReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val habits: HabitsRepository,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val wm get() = WorkManager.getInstance(context)
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    fun canExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /**
     * Reminder times are real-world wall-clock moments, so alarms use the system clock (never the
     * debug-shiftable game clock). Milestones are measured on the app clock, like the counters.
     */
    private fun now(): ZonedDateTime = ZonedDateTime.now(time.zone())

    /**
     * [runningType] = the WorkManager job calling this from inside itself: its next run is appended
     * after it instead of replacing it (REPLACE would cancel the running job). For milestones only
     * [runningHabit]'s chain is the running one: appending to every tracker's chain queued a duplicate
     * of each pending milestone ("3 days" again where 7 was due).
     */
    suspend fun syncAll(runningType: String? = null, runningHabit: String? = null) = mutex.withLock {
        val p = settings.settings.first().notifications
        val overview = habits.overview.first()
        val now = now()

        // ---- habit alarms
        val wanted = if (p.habitReminders) {
            overview.cards.filter { it.habit.kind == HabitKind.POSITIVE && !it.habit.archived && it.habit.reminderMinutes != null }
                .associate { it.habit.id to it.habit.reminderMinutes!! }
        } else emptyMap()
        val previous = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        (previous - wanted.keys).forEach { cancelHabit(it) }
        wanted.forEach { (id, minute) -> scheduleHabit(id, ReminderRules.next(minute, now)) }
        prefs.edit { putStringSet(KEY_IDS, wanted.keys) }

        // ---- WorkManager jobs
        schedule(NotifyWorker.CHECK_IN, p.checkIn, ReminderRules.next(p.checkInMinutes, now), now, runningType)
        schedule(NotifyWorker.STREAK, p.streakRisk, ReminderRules.next(p.streakRiskMinutes, now), now, runningType)
        schedule(NotifyWorker.WEEKLY, p.weekly, ReminderRules.nextWeekly(p.weeklyDay, p.weeklyMinutes, now), now, runningType)

        // ---- quit milestones: next one per quit tracker
        val quit = if (p.quitMilestones) overview.cards.filter { it.habit.kind == HabitKind.NEGATIVE && !it.habit.archived && it.quitResetAt != null } else emptyList()
        val oldQuit = prefs.getStringSet(KEY_QUIT, emptySet()).orEmpty()
        (oldQuit - quit.map { it.habit.id }.toSet()).forEach { wm.cancelUniqueWork(milestoneName(it)) }
        quit.forEach { c ->
            val start = c.quitResetAt!!
            val next = ReminderRules.nextMilestone(start, time.nowMillis())
            val stamp = "$start/${next?.first}"
            val key = "at-milestone-${c.habit.id}"
            val running = runningType == NotifyWorker.MILESTONE && runningHabit == c.habit.id
            if (next == null) { if (!running) wm.cancelUniqueWork(milestoneName(c.habit.id)) }
            else if (prefs.getString(key, null) != stamp || running) {
                prefs.edit { putString(key, stamp) }
                val req = OneTimeWorkRequestBuilder<NotifyWorker>()
                    .setInitialDelay((next.second - time.nowMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(NotifyWorker.KEY_TYPE to NotifyWorker.MILESTONE, NotifyWorker.KEY_HABIT to c.habit.id, NotifyWorker.KEY_START to start, NotifyWorker.KEY_DAYS to next.first))
                    .build()
                val policy = if (running) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
                wm.enqueueUniqueWork(milestoneName(c.habit.id), policy, req)
            }
        }
        prefs.edit { putStringSet(KEY_QUIT, quit.map { it.habit.id }.toSet()) }
    }

    private fun milestoneName(habitId: String) = "notify-milestone-$habitId"

    /**
     * Records that milestone [days] of the counter started at [start] is being announced; false if
     * it (or a later one) already was, so a stray duplicate job never repeats an older number.
     */
    fun claimMilestone(habitId: String, start: Long, days: Int): Boolean {
        val key = "told-milestone-$habitId"
        val told = prefs.getString(key, null)?.split('/')
        val last = if (told?.getOrNull(0) == start.toString()) told.getOrNull(1)?.toIntOrNull() ?: 0 else 0
        if (days <= last) return false
        prefs.edit { putString(key, "$start/$days") }
        return true
    }

    private fun schedule(type: String, enabled: Boolean, at: ZonedDateTime, now: ZonedDateTime, runningType: String?) {
        val name = "notify-$type"
        val key = "at-$type"
        if (!enabled) { wm.cancelUniqueWork(name); prefs.edit { remove(key) }; return }
        val atMillis = at.toInstant().toEpochMilli()
        // unchanged booking: leave it alone (also keeps a running job from being cancelled)
        if (prefs.getLong(key, -1) == atMillis && runningType != type) return
        prefs.edit { putLong(key, atMillis) }
        val delay = java.time.Duration.between(now, at).toMillis().coerceAtLeast(0)
        val req = OneTimeWorkRequestBuilder<NotifyWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(NotifyWorker.KEY_TYPE to type))
            .build()
        val policy = if (runningType == type) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        wm.enqueueUniqueWork(name, policy, req)
    }

    private fun habitIntent(habitId: String): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_REMIND).putExtra(ReminderReceiver.EXTRA_HABIT, habitId)
        return PendingIntent.getBroadcast(context, habitId.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun scheduleHabit(habitId: String, at: ZonedDateTime) {
        val t = at.toInstant().toEpochMilli()
        val pi = habitIntent(habitId)
        if (canExact()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        // without exact-alarm access: a 10-minute window (setAndAllowWhileIdle got up to an hour in testing)
        else alarms.setWindow(AlarmManager.RTC_WAKEUP, t, INEXACT_WINDOW_MS, pi)
    }

    private fun cancelHabit(habitId: String) = alarms.cancel(habitIntent(habitId))

    /** After a habit reminder fired: book the same time tomorrow. */
    suspend fun rescheduleHabit(habitId: String) {
        val h = habits.habit(habitId) ?: return
        val m = h.reminderMinutes ?: return
        if (h.archived) return
        scheduleHabit(habitId, ReminderRules.next(m, now()))
    }

    suspend fun prefs(): NotificationPrefs = settings.settings.first().notifications

    /** App clock (debug-shiftable), the one quit counters use. */
    fun appNowMillis(): Long = time.nowMillis()

    fun minuteNow(): Int = ReminderRules.minuteOf(now())

    private companion object {
        const val INEXACT_WINDOW_MS = 10 * 60 * 1000L
        const val KEY_IDS = "habit_alarm_ids"
        const val KEY_QUIT = "quit_ids"
    }
}
