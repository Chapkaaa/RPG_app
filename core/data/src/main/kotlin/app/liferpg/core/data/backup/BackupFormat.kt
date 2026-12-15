package app.liferpg.core.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Top-level backup document. Each module contributes one named section, so adding a module
 * never changes this envelope. Unknown sections / fields are ignored on import (forward
 * compatibility); [schemaVersion] lets future importers migrate old files.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT_ID,
    val schemaVersion: Int,
    val appVersion: String,
    val exportedAt: Long,
    val sections: Map<String, JsonElement>,
) {
    companion object {
        const val FORMAT_ID = "life-rpg-backup"
        /** Bump whenever a section's shape changes incompatibly; add a migration in [BackupMigrations]. */
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

val BackupJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = true
}

/** One module's slice of the backup. Registered via Hilt `@IntoSet`. */
interface BackupContributor {
    /** Stable section name, e.g. "settings", "habits". Never rename. */
    val key: String
    suspend fun export(): JsonElement
    /** Replace this module's data with [data]. Called inside the import flow, after validation. */
    suspend fun import(data: JsonElement, fromSchemaVersion: Int)
}

/** Upgrades older backup documents section-by-section. Empty while we are at version 1. */
object BackupMigrations {
    fun migrate(file: BackupFile): BackupFile {
        var f = file
        // Example for the future:
        // if (f.schemaVersion < 2) f = f.copy(sections = …, schemaVersion = 2)
        return f
    }
}

sealed interface ImportResult {
    data class Success(val importedSections: List<String>, val skippedSections: List<String>, val newerSchema: Boolean) : ImportResult
    data class Failure(val reason: Reason, val detail: String? = null) : ImportResult
    enum class Reason { NOT_A_BACKUP, CORRUPT, IO }
}
