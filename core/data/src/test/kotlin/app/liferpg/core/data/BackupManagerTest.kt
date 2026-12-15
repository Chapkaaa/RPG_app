package app.liferpg.core.data

import app.liferpg.core.data.backup.BackupContributor
import app.liferpg.core.data.backup.BackupManager
import app.liferpg.core.data.backup.ImportResult
import app.liferpg.core.data.common.TimeProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.ZoneId

class BackupManagerTest {
    private class FakeContributor(override val key: String, var value: String) : BackupContributor {
        var importedFrom: Int? = null
        override suspend fun export(): JsonElement = JsonPrimitive(value)
        override suspend fun import(data: JsonElement, fromSchemaVersion: Int) {
            value = (data as JsonPrimitive).content
            importedFrom = fromSchemaVersion
        }
    }

    private val time = object : TimeProvider {
        override fun nowMillis() = 1_000L
        override fun zone(): ZoneId = ZoneId.of("UTC")
    }

    private fun manager(vararg c: BackupContributor) = BackupManager(c.toSet(), "0.0.1", time)

    @Test
    fun `export then import round-trips every section`() = runTest {
        val a = FakeContributor("a", "alpha")
        val b = FakeContributor("b", "beta")
        val out = ByteArrayOutputStream()
        manager(a, b).export(out)

        a.value = "x"; b.value = "y"
        val result = manager(a, b).import(ByteArrayInputStream(out.toByteArray()))

        assertThat(result).isInstanceOf(ImportResult.Success::class.java)
        assertThat(a.value).isEqualTo("alpha")
        assertThat(b.value).isEqualTo("beta")
        assertThat(String(out.toByteArray())).contains("\"schemaVersion\": 1")
    }

    @Test
    fun `newer file with unknown fields and sections imports what it can`() = runTest {
        val a = FakeContributor("a", "old")
        val json = """
            {"format":"life-rpg-backup","schemaVersion":99,"appVersion":"9.9","exportedAt":5,
             "someFutureField":{"x":1},
             "sections":{"a":"new","future_module":[1,2,3]}}
        """.trimIndent()
        val result = manager(a).import(ByteArrayInputStream(json.toByteArray())) as ImportResult.Success
        assertThat(a.value).isEqualTo("new")
        assertThat(result.skippedSections).containsExactly("future_module")
        assertThat(result.newerSchema).isTrue()
    }

    @Test
    fun `rejects foreign and corrupt files without touching data`() = runTest {
        val a = FakeContributor("a", "keep")
        val foreign = """{"format":"other","schemaVersion":1,"appVersion":"1","exportedAt":1,"sections":{"a":"bad"}}"""
        val r1 = manager(a).import(ByteArrayInputStream(foreign.toByteArray()))
        val r2 = manager(a).import(ByteArrayInputStream("not json".toByteArray()))
        assertThat((r1 as ImportResult.Failure).reason).isEqualTo(ImportResult.Reason.NOT_A_BACKUP)
        assertThat((r2 as ImportResult.Failure).reason).isEqualTo(ImportResult.Reason.CORRUPT)
        assertThat(a.value).isEqualTo("keep")
    }
}
