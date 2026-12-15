package app.liferpg.feature.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.liferpg.core.data.common.DeepLinks
import app.liferpg.core.design.theme.LrColors
import androidx.compose.ui.graphics.toArgb
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One channel per notification type, so each can be silenced in system settings (spec §10). */
enum class Channel(val id: String, val nameRes: Int, val descRes: Int, val importance: Int) {
    HABITS("habit_reminders", R.string.ch_habits, R.string.ch_habits_desc, NotificationManager.IMPORTANCE_HIGH),
    CHECK_IN("evening_check_in", R.string.ch_checkin, R.string.ch_checkin_desc, NotificationManager.IMPORTANCE_DEFAULT),
    STREAK("streak_at_risk", R.string.ch_streak, R.string.ch_streak_desc, NotificationManager.IMPORTANCE_DEFAULT),
    MILESTONES("quit_milestones", R.string.ch_milestones, R.string.ch_milestones_desc, NotificationManager.IMPORTANCE_DEFAULT),
    HEALTH("low_hp", R.string.ch_health, R.string.ch_health_desc, NotificationManager.IMPORTANCE_DEFAULT),
    SUMMARY("weekly_summary", R.string.ch_summary, R.string.ch_summary_desc, NotificationManager.IMPORTANCE_LOW),
}

@Singleton
class Notifier @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val nm = NotificationManagerCompat.from(context)

    fun createChannels() {
        val sys = context.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannels(
            Channel.entries.map { ch ->
                NotificationChannel(ch.id, context.getString(ch.nameRes), ch.importance).apply { description = context.getString(ch.descRes) }
            },
        )
    }

    /** POST_NOTIFICATIONS granted (Android 13+) and notifications not blocked for the app. */
    fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return nm.areNotificationsEnabled()
    }

    private fun openApp(route: String, requestCode: Int): PendingIntent {
        val intent = Intent().setClassName(context, DeepLinks.MAIN_ACTIVITY)
            .putExtra(DeepLinks.EXTRA, route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun builder(ch: Channel, title: String, text: String, route: String, requestCode: Int) =
        NotificationCompat.Builder(context, ch.id)
            .setSmallIcon(R.drawable.ic_stat_liferpg)
            .setColor(LrColors.Dark.primary.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(route, requestCode))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)

    @Suppress("MissingPermission") // checked by canPost()
    private fun post(id: Int, b: NotificationCompat.Builder) {
        if (!canPost()) return
        nm.notify(id, b.build())
    }

    /** Habit reminder with a "Mark done" action that completes the habit without opening the app. */
    fun habitReminder(habitId: String, name: String) {
        val id = idFor("habit", habitId)
        val done = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_MARK_DONE).putExtra(ReminderReceiver.EXTRA_HABIT, habitId)
        val donePi = PendingIntent.getBroadcast(context, id, done, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        post(
            id,
            builder(Channel.HABITS, name, context.getString(R.string.n_habit_text), DeepLinks.habit(habitId), id)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .addAction(R.drawable.ic_stat_liferpg, context.getString(R.string.n_mark_done), donePi),
        )
    }

    fun cancelHabit(habitId: String) = nm.cancel(idFor("habit", habitId))

    fun checkIn(left: Int, names: List<String>) = post(
        ID_CHECK_IN,
        builder(
            Channel.CHECK_IN, context.getString(R.string.n_checkin_title),
            context.resources.getQuantityString(R.plurals.n_checkin_text, left, left, names.take(3).joinToString(", ")),
            DeepLinks.HABITS, ID_CHECK_IN,
        ),
    )

    fun streakAtRisk(name: String, days: Int, more: Int) = post(
        ID_STREAK,
        builder(
            Channel.STREAK, context.getString(R.string.n_streak_title),
            context.resources.getQuantityString(R.plurals.n_streak_text, days, name, days) +
                if (more > 0) " " + context.resources.getQuantityString(R.plurals.n_streak_more, more, more) else "",
            DeepLinks.HABITS, ID_STREAK,
        ),
    )

    /** Calm, factual milestone message (never used for relapses). */
    fun quitMilestone(habitId: String, name: String, days: Int) = post(
        idFor("milestone", habitId),
        builder(
            Channel.MILESTONES, context.resources.getQuantityString(R.plurals.n_milestone_title, days, days),
            context.getString(R.string.n_milestone_text, name), DeepLinks.habit(habitId), idFor("milestone", habitId),
        ),
    )

    fun lowHp(hp: Int) = post(
        ID_HP,
        builder(Channel.HEALTH, context.getString(R.string.n_hp_title), context.getString(R.string.n_hp_text, hp), DeepLinks.HERO, ID_HP),
    )

    fun weekly(xp: Long, level: Int, done: Int, due: Int) = post(
        ID_WEEKLY,
        builder(Channel.SUMMARY, context.getString(R.string.n_weekly_title), context.getString(R.string.n_weekly_text, xp, level, done, due), DeepLinks.HERO, ID_WEEKLY),
    )

    private fun idFor(kind: String, key: String) = (kind + key).hashCode() and 0x3fffffff or 0x1000

    companion object {
        const val ID_CHECK_IN = 101
        const val ID_STREAK = 102
        const val ID_HP = 103
        const val ID_WEEKLY = 104
    }
}
