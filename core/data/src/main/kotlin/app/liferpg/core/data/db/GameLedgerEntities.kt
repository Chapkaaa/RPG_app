package app.liferpg.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import app.liferpg.core.data.common.SyncFields
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * The append-only game ledger (spec §4). One row per event; [payload] is the event as JSON
 * (`GameJson`). Rows are never edited — an undo marks [deletedAt] and the hero is replayed.
 */
@Serializable
@Entity(tableName = "game_ledger", indices = [Index("occurredAt"), Index("day"), Index("type")])
data class GameEventEntity(
    @PrimaryKey override val id: String,
    val type: String,
    val day: String,
    val occurredAt: Long,
    val priority: Int,
    val payload: String,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

/**
 * Effects derived from the ledger (cache for the Economy log and insights). Rebuilt by every
 * full replay, so it is neither synced nor backed up.
 */
@Entity(tableName = "game_effects", indices = [Index("eventId"), Index("day"), Index("occurredAt")])
data class GameEffectEntity(
    /** "$eventId#$idx" */
    @PrimaryKey val id: String,
    val eventId: String,
    val idx: Int,
    val day: String,
    val occurredAt: Long,
    val kind: String,
    val reason: String,
    val amount: Long,
    val stat: String?,
    val buff: String?,
    val sourceId: String?,
    val sourceName: String?,
    val value: Long?,
    /** JSON list of modifiers, "" when none. */
    val modifiers: String,
)

@Dao
interface GameLedgerDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvent(e: GameEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(e: List<GameEventEntity>)

    @Query("SELECT * FROM game_ledger WHERE deletedAt IS NULL ORDER BY occurredAt, priority, id")
    suspend fun liveEvents(): List<GameEventEntity>

    @Query("SELECT * FROM game_ledger ORDER BY occurredAt, priority, id")
    suspend fun allEventsIncludingDeleted(): List<GameEventEntity>

    @Query("SELECT * FROM game_ledger WHERE deletedAt IS NULL AND occurredAt >= :fromMillis ORDER BY occurredAt, priority, id")
    suspend fun liveEventsFrom(fromMillis: Long): List<GameEventEntity>

    @Query("SELECT * FROM game_ledger WHERE id = :id")
    suspend fun event(id: String): GameEventEntity?

    @Query("UPDATE game_ledger SET deletedAt = :now, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun markDeleted(id: String, now: Long): Int

    @Query("SELECT * FROM game_ledger WHERE deletedAt IS NULL AND type = :type AND day >= :fromDay ORDER BY occurredAt, priority, id")
    suspend fun liveEventsByType(type: String, fromDay: String): List<GameEventEntity>

    @Query("UPDATE game_ledger SET deletedAt = :now, updatedAt = :now WHERE id IN (:ids) AND deletedAt IS NULL")
    suspend fun markDeletedMany(ids: List<String>, now: Long): Int

    @Query("SELECT COUNT(*) FROM game_ledger WHERE deletedAt IS NULL")
    suspend fun liveCount(): Long

    @Query("DELETE FROM game_ledger")
    suspend fun clearEvents()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEffects(e: List<GameEffectEntity>)

    @Query("DELETE FROM game_effects")
    suspend fun clearEffects()

    @Transaction
    suspend fun replaceEffects(e: List<GameEffectEntity>) {
        clearEffects()
        e.chunked(500).forEach { insertEffects(it) }
    }

    @Transaction
    suspend fun replaceAll(events: List<GameEventEntity>) {
        clearEffects()
        clearEvents()
        events.chunked(500).forEach { insertEvents(it) }
    }

    @Query("SELECT * FROM game_effects ORDER BY occurredAt DESC, eventId DESC, idx ASC LIMIT :limit")
    fun recentEffects(limit: Int): Flow<List<GameEffectEntity>>

    @Query("SELECT * FROM game_effects WHERE day >= :fromDay ORDER BY occurredAt, eventId, idx")
    suspend fun effectsSince(fromDay: String): List<GameEffectEntity>
}
