package app.liferpg.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.liferpg.core.data.common.SyncFields
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * Phase 6: wardrobe. The catalogue is seeded from `assets/wardrobe/catalog.json` (re-applied when
 * its version grows, so new items can ship later); what the player owns and wears are user data.
 */

@Serializable
@Entity(tableName = "wardrobe_items", indices = [Index("slot"), Index("deletedAt")])
data class WardrobeItemEntity(
    @PrimaryKey override val id: String,
    /** `WardrobeSlot` name. */
    val slot: String,
    /** `Rarity` name. */
    val rarity: String,
    val price: Long,
    val levelRequired: Int,
    /** Unlocked (free) by this achievement instead of credits. */
    val achievementId: String? = null,
    val nameEn: String,
    val nameUk: String,
    /** Free starter piece, owned from the start. */
    val starter: Boolean = false,
    val sortOrder: Int = 0,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "wardrobe_owned", indices = [Index("itemId"), Index("deletedAt")])
data class WardrobeOwnedEntity(
    @PrimaryKey override val id: String,
    val itemId: String,
    /** PURCHASE | STARTER */
    val source: String,
    /** The `ItemPurchased` ledger event (purchases only). */
    val eventId: String? = null,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

/** What is worn: one row per slot (id = slot name), itemId null = empty slot. */
@Serializable
@Entity(tableName = "wardrobe_equipped")
data class WardrobeEquippedEntity(
    @PrimaryKey override val id: String,
    val itemId: String?,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Dao
interface WardrobeDao {
    @Query("SELECT * FROM wardrobe_items WHERE deletedAt IS NULL ORDER BY sortOrder")
    fun observeItems(): Flow<List<WardrobeItemEntity>>

    @Query("SELECT * FROM wardrobe_owned WHERE deletedAt IS NULL")
    fun observeOwned(): Flow<List<WardrobeOwnedEntity>>

    @Query("SELECT * FROM wardrobe_equipped")
    fun observeEquipped(): Flow<List<WardrobeEquippedEntity>>

    @Query("SELECT * FROM wardrobe_items") suspend fun items(): List<WardrobeItemEntity>
    @Query("SELECT * FROM wardrobe_items WHERE id = :id") suspend fun item(id: String): WardrobeItemEntity?
    @Query("SELECT * FROM wardrobe_owned WHERE deletedAt IS NULL") suspend fun owned(): List<WardrobeOwnedEntity>
    @Query("SELECT * FROM wardrobe_owned") suspend fun allOwnedIncludingDeleted(): List<WardrobeOwnedEntity>
    @Query("SELECT * FROM wardrobe_equipped") suspend fun equipped(): List<WardrobeEquippedEntity>

    @Upsert suspend fun upsertItems(e: List<WardrobeItemEntity>)
    @Upsert suspend fun upsertOwned(e: WardrobeOwnedEntity)
    @Upsert suspend fun upsertOwnedAll(e: List<WardrobeOwnedEntity>)
    @Upsert suspend fun upsertEquipped(e: WardrobeEquippedEntity)
    @Upsert suspend fun upsertEquippedAll(e: List<WardrobeEquippedEntity>)

    @Query("DELETE FROM wardrobe_owned") suspend fun clearOwned()
    @Query("DELETE FROM wardrobe_equipped") suspend fun clearEquipped()

    @Transaction
    suspend fun replaceUserData(owned: List<WardrobeOwnedEntity>, equipped: List<WardrobeEquippedEntity>) {
        clearOwned(); clearEquipped(); upsertOwnedAll(owned); upsertEquippedAll(equipped)
    }
}
