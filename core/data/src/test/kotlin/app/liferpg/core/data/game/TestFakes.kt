package app.liferpg.core.data.game

import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.AppMetaEntity
import app.liferpg.core.data.db.GameEffectEntity
import app.liferpg.core.data.db.GameEventEntity
import app.liferpg.core.data.db.GameLedgerDao
import app.liferpg.core.data.settings.AppSettings
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.data.settings.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.time.ZoneOffset

/** In-memory fakes shared by repository tests (ledger, meta, settings, clock). */
internal class FakeTime(var now: Long) : TimeProvider {
    override fun nowMillis() = now
    override fun zone(): ZoneId = ZoneOffset.UTC
}

internal class FakeSettings(installedAt: Long) : SettingsRepository {
    private val s = MutableStateFlow(AppSettings(installedAt = installedAt))
    override val settings: Flow<AppSettings> = s
    override suspend fun setTheme(theme: ThemePreference) {}
    override suspend fun setDayRolloverHour(hour: Int) { s.value = s.value.copy(dayRolloverHour = hour) }
    override suspend fun setExternalAppPackage(packageName: String?) {}
    override suspend fun ensureInstalledAt(nowMillis: Long) = s.value.installedAt
    override suspend fun setCurrency(baseCurrency: String, ratesMicros: Map<String, Long>) {}
    override suspend fun setNotesFolder(uri: String?, name: String?) {}
    override suspend fun setDailyTemplate(template: String) {}
    override suspend fun setNotificationPrefs(prefs: app.liferpg.core.data.settings.NotificationPrefs) { s.value = s.value.copy(notifications = prefs) }
    override suspend fun replaceAll(settings: AppSettings) { s.value = settings }
}

internal class FakeMeta : AppMetaDao {
    val rows = linkedMapOf<String, AppMetaEntity>()
    override suspend fun get(key: String) = rows[key]
    override suspend fun all() = rows.values.toList()
    override suspend fun upsert(entity: AppMetaEntity) { rows[entity.key] = entity }
    override suspend fun upsertAll(entities: List<AppMetaEntity>) = entities.forEach { upsert(it) }
    override suspend fun clear() = rows.clear()
}

internal class FakeLedger : GameLedgerDao {
    val events = linkedMapOf<String, GameEventEntity>()
    val effects = linkedMapOf<String, GameEffectEntity>()
    private val effectsFlow = MutableStateFlow(0)
    private fun sorted(list: Collection<GameEventEntity>) = list.sortedWith(compareBy({ it.occurredAt }, { it.priority }, { it.id }))
    override suspend fun insertEvent(e: GameEventEntity): Long = if (events.containsKey(e.id)) -1 else { events[e.id] = e; 1 }
    override suspend fun insertEvents(e: List<GameEventEntity>) = e.forEach { events[it.id] = it }
    override suspend fun liveEvents() = sorted(events.values.filter { it.deletedAt == null })
    override suspend fun allEventsIncludingDeleted() = sorted(events.values)
    override suspend fun liveEventsFrom(fromMillis: Long) = liveEvents().filter { it.occurredAt >= fromMillis }
    override suspend fun event(id: String) = events[id]
    override suspend fun markDeleted(id: String, now: Long): Int {
        val e = events[id] ?: return 0
        if (e.deletedAt != null) return 0
        events[id] = e.copy(deletedAt = now, updatedAt = now); return 1
    }
    override suspend fun liveCount() = events.values.count { it.deletedAt == null }.toLong()
    override suspend fun liveEventsByType(type: String, fromDay: String) = liveEvents().filter { it.type == type && it.day >= fromDay }
    override suspend fun markDeletedMany(ids: List<String>, now: Long) = ids.sumOf { markDeleted(it, now) }
    override suspend fun clearEvents() = events.clear()
    override suspend fun insertEffects(e: List<GameEffectEntity>) { e.forEach { effects[it.id] = it }; effectsFlow.value++ }
    override suspend fun clearEffects() { effects.clear(); effectsFlow.value++ }
    override suspend fun replaceEffects(e: List<GameEffectEntity>) { clearEffects(); insertEffects(e) }
    override suspend fun replaceAll(events: List<GameEventEntity>) { clearEffects(); clearEvents(); insertEvents(events) }
    override fun recentEffects(limit: Int) = effectsFlow.map { effects.values.sortedByDescending { it.occurredAt }.take(limit) }
    override suspend fun effectsSince(fromDay: String) = effects.values.filter { it.day >= fromDay }.sortedBy { it.occurredAt }
}

