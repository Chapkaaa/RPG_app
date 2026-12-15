package app.liferpg.game

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Stable JSON for ledger storage, backup and (later) sync. `type` = the event's @SerialName. */
object GameJson {
    val json: Json = Json {
        classDiscriminator = "type"
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(event: GameEvent): String = json.encodeToString(GameEvent.serializer(), event)

    /** null for an event type this app version does not know (written by a newer version). */
    fun decodeOrNull(payload: String): GameEvent? = try {
        json.decodeFromString(GameEvent.serializer(), payload)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun encodeState(state: HeroState): String = json.encodeToString(HeroState.serializer(), state)
    fun decodeState(text: String): HeroState? = runCatching { json.decodeFromString(HeroState.serializer(), text) }.getOrNull()

    fun encodeModifiers(m: List<Modifier>): String = if (m.isEmpty()) "" else json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Modifier.serializer()), m)
    fun decodeModifiers(text: String): List<Modifier> =
        if (text.isEmpty()) emptyList() else runCatching { json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Modifier.serializer()), text) }.getOrDefault(emptyList())
}

/** Type tag stored in its own column for queries. */
val GameEvent.typeTag: String
    get() = (GameJson.json.encodeToJsonElement(GameEvent.serializer(), this) as kotlinx.serialization.json.JsonObject)
        .getValue("type").let { (it as kotlinx.serialization.json.JsonPrimitive).content }
