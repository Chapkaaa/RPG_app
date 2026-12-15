package app.liferpg.core.data.wardrobe

import android.content.Context
import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.AppMetaEntity
import app.liferpg.core.data.db.WardrobeDao
import app.liferpg.core.data.db.WardrobeEquippedEntity
import app.liferpg.core.data.db.WardrobeItemEntity
import app.liferpg.core.data.db.WardrobeOwnedEntity
import app.liferpg.core.data.game.GameRepository
import app.liferpg.game.EconomyConfig
import app.liferpg.game.ItemPurchased
import app.liferpg.game.Rarity
import app.liferpg.game.WardrobeSlot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class WardrobeItem(
    val id: String,
    val slot: WardrobeSlot,
    val rarity: Rarity,
    val price: Long,
    val levelRequired: Int,
    val achievementId: String?,
    val nameEn: String,
    val nameUk: String,
    val starter: Boolean,
) {
    fun name(language: String) = if (language == "uk") nameUk else nameEn
}

enum class ItemState { EQUIPPED, OWNED, BUYABLE, NOT_ENOUGH_CREDITS, LEVEL_LOCKED, SLOT_LOCKED, ACHIEVEMENT_LOCKED }

data class ItemView(val item: WardrobeItem, val state: ItemState, val slotLevel: Int) {
    val owned: Boolean get() = state == ItemState.EQUIPPED || state == ItemState.OWNED
}

/** Everything the shop / equip screens need, derived from the catalogue, the player data and the hero. */
data class WardrobeState(
    val items: List<ItemView>,
    val equipped: Map<WardrobeSlot, WardrobeItem>,
    val credits: Long,
    val level: Int,
    val slotLevels: Map<WardrobeSlot, Int>,
    /** Neon City chest vouchers: one free item of that rarity each. */
    val vouchers: Map<Rarity, Int> = emptyMap(),
) {
    /** A voucher can take an item that is for sale (level gates included), never an achievement item. */
    fun canClaim(v: ItemView): Boolean = (vouchers[v.item.rarity] ?: 0) > 0 && v.item.achievementId == null &&
        v.state in setOf(ItemState.BUYABLE, ItemState.NOT_ENOUGH_CREDITS, ItemState.LEVEL_LOCKED)

    val slotsFilled: Int get() = WardrobeRules.slotsFilled(equipped.mapValues { it.value.id })
}

/** Ownership, prices and gates (spec §4.5). Pure: unit-tested. */
object WardrobeRules {
    fun slotLevel(slot: WardrobeSlot, config: EconomyConfig): Int = config.slotUnlockLevels[slot] ?: 1

    fun isOwned(item: WardrobeItem, purchased: Set<String>, unlocked: Set<String>): Boolean =
        item.starter || item.id in purchased || (item.achievementId != null && item.achievementId in unlocked)

    fun state(
        item: WardrobeItem, purchased: Set<String>, unlocked: Set<String>, equippedIds: Set<String>,
        level: Int, credits: Long, config: EconomyConfig,
    ): ItemState {
        val slotLevel = slotLevel(item.slot, config)
        if (isOwned(item, purchased, unlocked)) return if (item.id in equippedIds) ItemState.EQUIPPED else ItemState.OWNED
        if (item.achievementId != null) return ItemState.ACHIEVEMENT_LOCKED
        if (level < slotLevel) return ItemState.SLOT_LOCKED
        if (level < item.levelRequired) return ItemState.LEVEL_LOCKED
        return if (credits >= item.price) ItemState.BUYABLE else ItemState.NOT_ENOUGH_CREDITS
    }

    /** Can be worn now: owned and its slot is open at this level (achievement gear ignores the slot gate). */
    fun canEquip(item: WardrobeItem, owned: Boolean, level: Int, config: EconomyConfig): Boolean =
        owned && (item.achievementId != null || item.starter || level >= slotLevel(item.slot, config))

    /** Slots with something on ("Fully Dressed" = all nine). */
    fun slotsFilled(equipped: Map<WardrobeSlot, String?>): Int = WardrobeSlot.entries.count { equipped[it] != null }
}

enum class BuyResult { BOUGHT, ALREADY_OWNED, NOT_ENOUGH_CREDITS, LOCKED, UNKNOWN }

interface WardrobeRepository {
    val state: Flow<WardrobeState>
    /** Item id worn in each slot (for the avatar). */
    val equippedIds: Flow<Map<WardrobeSlot, String>>
    suspend fun ensureSeeded()
    suspend fun buy(itemId: String): BuyResult
    /** Takes an item for a chest voucher of its rarity (Neon City). */
    suspend fun claim(itemId: String): Boolean
    suspend fun equip(itemId: String): Boolean
    suspend fun unequip(slot: WardrobeSlot)
    /** Danger zone "reset hero": purchases gone, starter outfit back on. */
    suspend fun resetToStarters()
}

@Serializable
private data class CatalogFile(val version: Int, val items: List<CatalogItem>)

@Serializable
private data class CatalogItem(
    val id: String, val slot: String, val rarity: String, val price: Long, val level: Int,
    val achievement: String? = null, val nameEn: String, val nameUk: String, val starter: Boolean = false,
)

@Singleton
class WardrobeRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: WardrobeDao,
    private val meta: AppMetaDao,
    private val game: GameRepository,
    private val time: TimeProvider,
) : WardrobeRepository {

    private val mutex = Mutex()
    private val config get() = game.config

    override val state: Flow<WardrobeState> = combine(dao.observeItems(), dao.observeOwned(), dao.observeEquipped(), game.hero.filterNotNull()) { items, owned, eq, hero ->
        val catalog = items.map { it.toModel() }
        val purchased = owned.map { it.itemId }.toSet()
        val unlocked = hero.state.unlocked.keys
        val level = hero.view.level
        val byId = catalog.associateBy { it.id }
        val equipped = eq.mapNotNull { r -> r.itemId?.let { id -> byId[id]?.let { slotOf(r.id)?.to(it) } } }
            .filter { (_, item) -> WardrobeRules.isOwned(item, purchased, unlocked) }.toMap()
        val equippedIds = equipped.values.map { it.id }.toSet()
        WardrobeState(
            items = catalog.map { ItemView(it, WardrobeRules.state(it, purchased, unlocked, equippedIds, level, hero.state.credits, config), WardrobeRules.slotLevel(it.slot, config)) },
            equipped = equipped,
            credits = hero.state.credits,
            level = level,
            slotLevels = WardrobeSlot.entries.associateWith { WardrobeRules.slotLevel(it, config) },
            vouchers = Rarity.entries.associateWith { hero.state.inventory[app.liferpg.game.Items.voucher(it)] ?: 0 }.filterValues { it > 0 },
        )
    }

    override val equippedIds: Flow<Map<WardrobeSlot, String>> = state.map { s -> s.equipped.mapValues { it.value.id } }.distinctUntilChanged()

    private fun slotOf(name: String) = WardrobeSlot.entries.firstOrNull { it.name == name }

    override suspend fun ensureSeeded() = io {
        mutex.withLock {
            val file = runCatching {
                context.assets.open(CATALOG).use { Json { ignoreUnknownKeys = true }.decodeFromString(CatalogFile.serializer(), it.readBytes().decodeToString()) }
            }.getOrNull() ?: return@withLock
            val now = time.nowMillis()
            val seeded = meta.get(KEY_VERSION)?.value?.toIntOrNull() ?: 0
            if (seeded < file.version || dao.items().isEmpty()) {
                dao.upsertItems(file.items.mapIndexed { i, c ->
                    WardrobeItemEntity(c.id, c.slot, c.rarity, c.price, c.level, c.achievement, c.nameEn, c.nameUk, c.starter, i, now, now)
                })
                meta.upsert(AppMetaEntity(KEY_VERSION, file.version.toString(), now))
            }
            if (dao.equipped().isEmpty()) {
                val starters = file.items.filter { it.starter }
                dao.upsertEquippedAll(WardrobeSlot.entries.map { slot -> WardrobeEquippedEntity(slot.name, starters.firstOrNull { it.slot == slot.name }?.id, now, now) })
            }
        }
    }

    override suspend fun buy(itemId: String): BuyResult = io {
        mutex.withLock {
            val s = state.first()
            val v = s.items.firstOrNull { it.item.id == itemId } ?: return@withLock BuyResult.UNKNOWN
            when (v.state) {
                ItemState.EQUIPPED, ItemState.OWNED -> return@withLock BuyResult.ALREADY_OWNED
                ItemState.NOT_ENOUGH_CREDITS -> return@withLock BuyResult.NOT_ENOUGH_CREDITS
                ItemState.BUYABLE -> Unit
                else -> return@withLock BuyResult.LOCKED
            }
            val now = time.nowMillis()
            val st = game.stamp(now)
            game.record(ItemPurchased(st.id, st.occurredAt, st.day, itemId, v.item.price))
            dao.upsertOwned(WardrobeOwnedEntity(Ids.newId(now), itemId, "PURCHASE", st.id, now, now))
            BuyResult.BOUGHT
        }
    }

    override suspend fun claim(itemId: String): Boolean = io {
        mutex.withLock {
            val s = state.first()
            val v = s.items.firstOrNull { it.item.id == itemId } ?: return@withLock false
            if (!s.canClaim(v)) return@withLock false
            val now = time.nowMillis()
            val st = game.stamp(now)
            game.record(ItemPurchased(st.id, st.occurredAt, st.day, itemId, v.item.price, voucher = v.item.rarity))
            dao.upsertOwned(WardrobeOwnedEntity(Ids.newId(now), itemId, "VOUCHER", st.id, now, now))
            true
        }
    }

    override suspend fun equip(itemId: String): Boolean = io {
        mutex.withLock {
            val s = state.first()
            val v = s.items.firstOrNull { it.item.id == itemId } ?: return@withLock false
            if (!WardrobeRules.canEquip(v.item, v.owned, s.level, config)) return@withLock false
            val now = time.nowMillis()
            dao.upsertEquipped(WardrobeEquippedEntity(v.item.slot.name, itemId, now, now))
            true
        }
    }

    override suspend fun unequip(slot: WardrobeSlot) = io {
        val now = time.nowMillis()
        dao.upsertEquipped(WardrobeEquippedEntity(slot.name, null, now, now))
    }

    override suspend fun resetToStarters() = io {
        mutex.withLock {
            val now = time.nowMillis()
            val starters = dao.items().filter { it.starter && it.deletedAt == null }
            dao.replaceUserData(
                emptyList(),
                WardrobeSlot.entries.map { slot -> WardrobeEquippedEntity(slot.name, starters.firstOrNull { it.slot == slot.name }?.id, now, now) },
            )
        }
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    private companion object {
        const val CATALOG = "wardrobe/catalog.json"
        const val KEY_VERSION = "wardrobe.catalogVersion"
    }
}

internal fun WardrobeItemEntity.toModel() = WardrobeItem(
    id, WardrobeSlot.valueOf(slot), runCatching { Rarity.valueOf(rarity) }.getOrDefault(Rarity.COMMON),
    price, levelRequired, achievementId, nameEn, nameUk, starter,
)
