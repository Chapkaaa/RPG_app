package app.liferpg.core.data.settings

import kotlinx.serialization.Serializable

@Serializable
enum class ThemePreference { SYSTEM, DARK, LIGHT }

@Serializable
data class AppSettings(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    /** Local hour (0–23) at which "today" ends. Default 04:00. */
    val dayRolloverHour: Int = 4,
    /** Package launched by the Crypto tile; null = show the "coming soon" screen. */
    val externalAppPackage: String? = null,
    /** Epoch millis of first launch (grace period, Half-Year Hero, …). 0 = not yet recorded. */
    val installedAt: Long = 0,
    /** Currency of combined totals and budgets (Finance). */
    val baseCurrency: String = "UAH",
    /** Manual rates: value of 1 major unit of the currency in [baseCurrency], × 1 000 000. */
    val exchangeRatesMicros: Map<String, Long> = mapOf("USD" to 41_500_000L),
    /** SAF tree URI of the notes folder (persisted permission); null = not picked yet. */
    val notesTreeUri: String? = null,
    /** Human-readable folder name shown in Notes and Settings. */
    val notesFolderName: String? = null,
    /** Daily note template: `{{date}}`, `{{weekday}}`. */
    val dailyTemplate: String = "# {{date}}, {{weekday}}\n\n",
    val notifications: NotificationPrefs = NotificationPrefs(),
)

/**
 * Notification switches (spec §10). Times are minutes after local midnight. Each type also has its
 * own Android channel, so it can be silenced in system settings too.
 */
@Serializable
data class NotificationPrefs(
    val habitReminders: Boolean = true,
    val checkIn: Boolean = true,
    val checkInMinutes: Int = 21 * 60,
    val streakRisk: Boolean = true,
    val streakRiskMinutes: Int = 22 * 60,
    val quitMilestones: Boolean = true,
    val lowHp: Boolean = true,
    val weekly: Boolean = true,
    /** 1 = Monday … 7 = Sunday. */
    val weeklyDay: Int = 7,
    val weeklyMinutes: Int = 19 * 60,
    /** Neon City: short game toasts inside the tools (crit, comeback, later "Quest 3/5"). */
    val gameToasts: Boolean = true,
    val quietHours: Boolean = true,
    val quietStartMinutes: Int = 23 * 60,
    val quietEndMinutes: Int = 8 * 60,
)
