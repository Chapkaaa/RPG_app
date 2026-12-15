package app.liferpg.core.data.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setTheme(theme: ThemePreference)
    suspend fun setDayRolloverHour(hour: Int)
    suspend fun setExternalAppPackage(packageName: String?)
    /** Records first launch once; returns the stored install time. */
    suspend fun ensureInstalledAt(nowMillis: Long): Long
    /** Base currency + manual exchange rates (Settings → Currency). */
    suspend fun setCurrency(baseCurrency: String, ratesMicros: Map<String, Long>)
    suspend fun setNotesFolder(uri: String?, name: String?)
    suspend fun setDailyTemplate(template: String)
    suspend fun setNotificationPrefs(prefs: NotificationPrefs)
    suspend fun replaceAll(settings: AppSettings)
    /** Danger zone: back to defaults, as on a fresh install at [nowMillis]. */
    suspend fun clearAll(nowMillis: Long) = replaceAll(AppSettings(installedAt = nowMillis))
}
