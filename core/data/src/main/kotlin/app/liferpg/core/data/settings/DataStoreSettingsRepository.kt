package app.liferpg.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val rollover = intPreferencesKey("day_rollover_hour")
        val externalPkg = stringPreferencesKey("external_app_package")
        val installedAt = longPreferencesKey("installed_at")
        val baseCurrency = stringPreferencesKey("base_currency")
        /** "USD=41500000;EUR=…" */
        val rates = stringPreferencesKey("exchange_rates_micros")
        val notesUri = stringPreferencesKey("notes_tree_uri")
        val notesName = stringPreferencesKey("notes_folder_name")
        val dailyTemplate = stringPreferencesKey("daily_template")
        /** JSON of [NotificationPrefs] (missing fields fall back to defaults). */
        val notifications = stringPreferencesKey("notification_prefs")
    }

    override val settings: Flow<AppSettings> = store.data.map { p ->
        val d = AppSettings()
        AppSettings(
            theme = p[Keys.theme]?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() } ?: d.theme,
            dayRolloverHour = p[Keys.rollover]?.coerceIn(0, 23) ?: d.dayRolloverHour,
            externalAppPackage = p[Keys.externalPkg]?.takeIf { it.isNotBlank() },
            installedAt = p[Keys.installedAt] ?: 0L,
            baseCurrency = p[Keys.baseCurrency]?.takeIf { it.isNotBlank() } ?: d.baseCurrency,
            exchangeRatesMicros = p[Keys.rates]?.let(::decodeRates) ?: d.exchangeRatesMicros,
            notesTreeUri = p[Keys.notesUri]?.takeIf { it.isNotBlank() },
            notesFolderName = p[Keys.notesName]?.takeIf { it.isNotBlank() },
            dailyTemplate = p[Keys.dailyTemplate] ?: d.dailyTemplate,
            notifications = p[Keys.notifications]?.let { runCatching { prefsJson.decodeFromString(NotificationPrefs.serializer(), it) }.getOrNull() } ?: d.notifications,
        )
    }

    override suspend fun setTheme(theme: ThemePreference) {
        store.edit { it[Keys.theme] = theme.name }
    }

    override suspend fun setDayRolloverHour(hour: Int) {
        store.edit { it[Keys.rollover] = hour.coerceIn(0, 23) }
    }

    override suspend fun setExternalAppPackage(packageName: String?) {
        store.edit {
            val v = packageName?.trim().orEmpty()
            if (v.isEmpty()) it.remove(Keys.externalPkg) else it[Keys.externalPkg] = v
        }
    }

    override suspend fun ensureInstalledAt(nowMillis: Long): Long {
        store.edit { if ((it[Keys.installedAt] ?: 0L) == 0L) it[Keys.installedAt] = nowMillis }
        return settings.first().installedAt
    }

    override suspend fun setCurrency(baseCurrency: String, ratesMicros: Map<String, Long>) {
        store.edit {
            it[Keys.baseCurrency] = baseCurrency
            it[Keys.rates] = encodeRates(ratesMicros)
        }
    }

    override suspend fun setNotesFolder(uri: String?, name: String?) {
        store.edit {
            if (uri == null) it.remove(Keys.notesUri) else it[Keys.notesUri] = uri
            if (name == null) it.remove(Keys.notesName) else it[Keys.notesName] = name
        }
    }

    override suspend fun setDailyTemplate(template: String) {
        store.edit { it[Keys.dailyTemplate] = template }
    }

    override suspend fun setNotificationPrefs(prefs: NotificationPrefs) {
        store.edit { it[Keys.notifications] = prefsJson.encodeToString(NotificationPrefs.serializer(), prefs) }
    }

    override suspend fun replaceAll(settings: AppSettings) {
        store.edit {
            it[Keys.notifications] = prefsJson.encodeToString(NotificationPrefs.serializer(), settings.notifications)
            // The notes folder permission belongs to this device: a restored backup keeps the current folder.
            it[Keys.dailyTemplate] = settings.dailyTemplate
            it[Keys.baseCurrency] = settings.baseCurrency
            it[Keys.rates] = encodeRates(settings.exchangeRatesMicros)
            it[Keys.theme] = settings.theme.name
            it[Keys.rollover] = settings.dayRolloverHour.coerceIn(0, 23)
            val pkg = settings.externalAppPackage
            if (pkg.isNullOrBlank()) it.remove(Keys.externalPkg) else it[Keys.externalPkg] = pkg
            if (settings.installedAt > 0) it[Keys.installedAt] = settings.installedAt
        }
    }

    override suspend fun clearAll(nowMillis: Long) {
        store.edit { it.clear(); it[Keys.installedAt] = nowMillis }
    }

    private val prefsJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun encodeRates(m: Map<String, Long>): String =
        m.filterValues { it > 0 }.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" }

    private fun decodeRates(text: String): Map<String, Long> = text.split(';').mapNotNull { part ->
        val (k, v) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
        v.toLongOrNull()?.takeIf { it > 0 }?.let { k to it }
    }.toMap()
}
