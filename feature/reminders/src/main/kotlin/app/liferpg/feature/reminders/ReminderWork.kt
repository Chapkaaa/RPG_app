package app.liferpg.feature.reminders

import androidx.core.content.edit
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.liferpg.core.data.di.ApplicationScope
import app.liferpg.core.data.game.CatchUpListener
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.habits.Cell
import app.liferpg.core.data.habits.HabitKind
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.notify.AppStartHook
import app.liferpg.core.data.notify.HabitActions
import app.liferpg.core.data.notify.ReminderRules
import app.liferpg.core.data.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Check-in, streak-at-risk, weekly summary and quit milestones (all respect quiet hours). */
@HiltWorker
class NotifyWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val habits: HabitsRepository,
    private val game: GameRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: Notifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val type = inputData.getString(KEY_TYPE) ?: return Result.success()
        val p = scheduler.prefs()
        val quietOk = ReminderRules.allowedNow(scheduler.minuteNow(), p)
        val o = habits.overview.first()
        when (type) {
            CHECK_IN -> if (p.checkIn && quietOk) {
                val left = ReminderRules.habitsLeft(o)
                if (left.isNotEmpty()) notifier.checkIn(left.size, left.map { it.habit.name })
            }
            STREAK -> if (p.streakRisk && quietOk) {
                val risk = ReminderRules.atRisk(o).sortedByDescending { it.streak.current }
                risk.firstOrNull()?.let { notifier.streakAtRisk(it.habit.name, it.streak.current, risk.size - 1) }
            }
            WEEKLY -> if (p.weekly && quietOk) {
                val xp = game.insights(7).sumOf { it.netXp.coerceAtLeast(0) }
                val level = game.hero.value?.view?.level ?: 1
                val cells = o.cards.filter { it.habit.kind == HabitKind.POSITIVE }.flatMap { it.week }
                notifier.weekly(xp, level, cells.count { it == Cell.DONE }, cells.count { it == Cell.DONE || it == Cell.MISSED || it == Cell.FAILED })
            }
            MILESTONE -> {
                val id = inputData.getString(KEY_HABIT)
                val start = inputData.getLong(KEY_START, -1)
                // the milestone actually reached now (never trust a number booked for another time)
                val days = ReminderRules.milestoneBetween(start, start, scheduler.appNowMillis()) ?: 0
                val card = o.cards.firstOrNull { it.habit.id == id }
                // only if the counter was not reset since this was booked (a relapse never gets a message)
                if (id != null && days > 0 && p.quitMilestones && quietOk && card != null && card.quitResetAt == start &&
                    scheduler.claimMilestone(id, start, days)
                ) notifier.quitMilestone(card.habit.id, card.habit.name, days)
                scheduler.syncAll(runningType = type, runningHabit = id)
                return Result.success()
            }
        }
        scheduler.syncAll(runningType = type) // book the next occurrence after this one
        return Result.success()
    }

    companion object {
        const val KEY_TYPE = "type"
        const val KEY_HABIT = "habit"
        const val KEY_START = "start"
        const val KEY_DAYS = "days"
        const val CHECK_IN = "check_in"
        const val STREAK = "streak"
        const val WEEKLY = "weekly"
        const val MILESTONE = "milestone"
    }
}

/** Habit reminder alarms and the "Mark done" notification action. */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var habits: HabitsRepository
    @Inject lateinit var actions: HabitActions
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var notifier: Notifier
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getStringExtra(EXTRA_HABIT) ?: return
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_REMIND -> {
                        val card = habits.overview.first().cards.firstOrNull { it.habit.id == habitId }
                        if (ReminderRules.shouldRemind(card, scheduler.prefs(), scheduler.minuteNow())) notifier.habitReminder(habitId, card!!.habit.name)
                        scheduler.rescheduleHabit(habitId)
                    }
                    ACTION_MARK_DONE -> {
                        // same path as the in-app button: same event, same XP
                        actions.complete(habitId, HabitActions.Source.NOTIFICATION)
                        notifier.cancelHabit(habitId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "app.liferpg.reminders.REMIND"
        const val ACTION_MARK_DONE = "app.liferpg.reminders.MARK_DONE"
        const val EXTRA_HABIT = "habit_id"
    }
}

/** Reboot, app update, clock / time-zone change, exact-alarm permission change → reschedule everything. */
@AndroidEntryPoint
class RescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        scope.launch { try { scheduler.syncAll() } finally { pending.finish() } }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}

/**
 * Low-HP watcher: warns once when Vitality drops below 30 and again only after it recovered.
 * The last seen HP is persisted so a restart doesn't repeat the warning.
 */
@Singleton
class LowHpWatcher @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val game: GameRepository,
    private val settings: SettingsRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: Notifier,
) {
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    suspend fun check(hp: Int) {
        val previous = if (prefs.contains(KEY)) prefs.getInt(KEY, 100) else null
        prefs.edit { putInt(KEY, hp) }
        val p = settings.settings.first().notifications
        if (p.lowHp && ReminderRules.lowHpCrossed(previous, hp) && ReminderRules.allowedNow(scheduler.minuteNow(), p)) notifier.lowHp(hp)
    }

    suspend fun checkNow() { game.hero.value?.let { check(it.state.hp) } }

    private companion object { const val KEY = "last_hp" }
}

/** After every day rollover (catch-up): reschedule and check HP. */
class RemindersCatchUpListener @Inject constructor(private val scheduler: ReminderScheduler, private val hp: LowHpWatcher) : CatchUpListener {
    override suspend fun afterCatchUp() {
        scheduler.syncAll()
        hp.checkNow()
    }
}

/** Process start: channels, then keep schedules in sync with habits / settings while the app runs. */
@OptIn(FlowPreview::class)
class RemindersStartHook @Inject constructor(
    private val notifier: Notifier,
    private val scheduler: ReminderScheduler,
    private val habits: HabitsRepository,
    private val settings: SettingsRepository,
    private val game: GameRepository,
    private val hp: LowHpWatcher,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AppStartHook {
    override fun onAppStart() {
        notifier.createChannels()
        scope.launch {
            // what the schedules depend on: reminder times, quit counters, today, notification settings
            combine(
                habits.overview.map { o -> o.today to o.cards.map { Triple(it.habit.id, it.habit.reminderMinutes, it.quitResetAt) } },
                settings.settings.map { it.notifications },
            ) { a, b -> a to b }
                .distinctUntilChanged()
                .debounce(500)
                .collect { runCatching { scheduler.syncAll() } }
        }
        scope.launch {
            game.hero.filterNotNull().map { it.state.hp }.distinctUntilChanged().collect { runCatching { hp.check(it) } }
        }
    }
}
