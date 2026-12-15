package app.liferpg.core.data.backup

import kotlinx.serialization.SerializationException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

interface BackupRepository {
    suspend fun export(out: OutputStream)
    suspend fun import(input: InputStream): ImportResult
}

@Singleton
class BackupManager @Inject constructor(
    private val contributors: Set<@JvmSuppressWildcards BackupContributor>,
    @Named("appVersion") private val appVersion: String,
    private val time: app.liferpg.core.data.common.TimeProvider,
) : BackupRepository {

    override suspend fun export(out: OutputStream) {
        val sections = contributors.sortedBy { it.key }.associate { it.key to it.export() }
        val file = BackupFile(
            schemaVersion = BackupFile.CURRENT_SCHEMA_VERSION,
            appVersion = appVersion,
            exportedAt = time.nowMillis(),
            sections = sections,
        )
        out.bufferedWriter(Charsets.UTF_8).use { it.write(BackupJson.encodeToString(BackupFile.serializer(), file)) }
    }

    override suspend fun import(input: InputStream): ImportResult {
        val text = try {
            input.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: IOException) {
            return ImportResult.Failure(ImportResult.Reason.IO, e.message)
        }
        val parsed = try {
            BackupJson.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            return ImportResult.Failure(ImportResult.Reason.CORRUPT, e.message)
        } catch (e: IllegalArgumentException) {
            return ImportResult.Failure(ImportResult.Reason.CORRUPT, e.message)
        }
        if (parsed.format != BackupFile.FORMAT_ID) return ImportResult.Failure(ImportResult.Reason.NOT_A_BACKUP)

        val file = BackupMigrations.migrate(parsed)
        val byKey = contributors.associateBy { it.key }
        val imported = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        for ((key, data) in file.sections) {
            val c = byKey[key]
            if (c == null) {
                skipped += key // section from a newer app version — ignore, keep going
            } else {
                c.import(data, file.schemaVersion)
                imported += key
            }
        }
        return ImportResult.Success(imported, skipped, newerSchema = file.schemaVersion > BackupFile.CURRENT_SCHEMA_VERSION)
    }
}
