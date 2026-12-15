package app.liferpg.core.data.common

/**
 * Every syncable entity carries these fields (all epoch millis UTC). Rows are soft-deleted
 * (`deletedAt != null`) so a future sync server can propagate deletions.
 */
interface SyncFields {
    val id: String
    val createdAt: Long
    val updatedAt: Long
    val deletedAt: Long?
}
