package app.liferpg.core.data.common

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Tag-id arrays stored as JSON on habit/task rows. */
internal object JsonLists {
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = ListSerializer(String.serializer())
    fun encode(ids: List<String>): String = json.encodeToString(ser, ids.distinct())
    fun decode(text: String): List<String> = runCatching { json.decodeFromString(ser, text) }.getOrDefault(emptyList())
}

/** Enum by name with a safe fallback (forward compatibility with newer backups). */
internal inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
    name?.let { n -> runCatching { enumValueOf<T>(n) }.getOrNull() } ?: fallback
