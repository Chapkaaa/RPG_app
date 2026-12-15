package app.liferpg.core.data.backup

import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.AppMetaEntity
import app.liferpg.core.data.settings.AppSettings
import app.liferpg.core.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import javax.inject.Inject

class SettingsBackupContributor @Inject constructor(
    private val repo: SettingsRepository,
) : BackupContributor {
    override val key = "settings"
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(AppSettings.serializer(), repo.settings.first())
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        repo.replaceAll(BackupJson.decodeFromJsonElement(AppSettings.serializer(), data))
    }
}

class AppMetaBackupContributor @Inject constructor(
    private val dao: AppMetaDao,
) : BackupContributor {
    override val key = "app_meta"
    private val ser = ListSerializer(AppMetaEntity.serializer())
    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(ser, dao.all())
    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        val rows = BackupJson.decodeFromJsonElement(ser, data)
        dao.clear()
        dao.upsertAll(rows)
    }
}
