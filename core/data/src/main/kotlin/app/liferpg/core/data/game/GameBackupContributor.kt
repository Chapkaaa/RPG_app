package app.liferpg.core.data.game

import app.liferpg.core.data.backup.BackupContributor
import app.liferpg.core.data.backup.BackupJson
import app.liferpg.core.data.db.GameEventEntity
import app.liferpg.core.data.db.GameLedgerDao
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import javax.inject.Inject

/** Backs up the ledger events (incl. soft-deleted ones). Effects and snapshots are derived → rebuilt. */
class GameBackupContributor @Inject constructor(
    private val dao: GameLedgerDao,
    private val repo: GameRepositoryImpl,
) : BackupContributor {
    override val key = "game_ledger"
    private val ser = ListSerializer(GameEventEntity.serializer())

    override suspend fun export(): JsonElement = BackupJson.encodeToJsonElement(ser, dao.allEventsIncludingDeleted())

    override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
        dao.replaceAll(BackupJson.decodeFromJsonElement(ser, data))
        repo.afterImport()
    }
}
