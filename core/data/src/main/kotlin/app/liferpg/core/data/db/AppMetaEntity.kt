package app.liferpg.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.serialization.Serializable

/**
 * Local-only key/value metadata (e.g. last processed rollover date). Device-specific,
 * therefore keyed by name rather than UUID and excluded from future sync (see DECISIONS.md).
 */
@Serializable
@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long,
)

@Dao
interface AppMetaDao {
    @Query("SELECT * FROM app_meta WHERE `key` = :key")
    suspend fun get(key: String): AppMetaEntity?

    @Query("SELECT * FROM app_meta ORDER BY `key`")
    suspend fun all(): List<AppMetaEntity>

    @Upsert
    suspend fun upsert(entity: AppMetaEntity)

    @Upsert
    suspend fun upsertAll(entities: List<AppMetaEntity>)

    @Query("DELETE FROM app_meta")
    suspend fun clear()
}
