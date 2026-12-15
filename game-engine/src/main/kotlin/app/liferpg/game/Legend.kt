package app.liferpg.game

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Character origin (spec § 2.3): changes the prologue length, starting Static and the first NPC. */
@Serializable
enum class Origin { CLEAN_SLATE, AFTER_FALL, NIGHT_SHIFT, VETERAN }

/** How texts address the hero. */
@Serializable
enum class Address { HE, SHE, NEUTRAL }

/** One of the three vows: a promise backed by one or more habits (spec § 2.2, step 6). */
@Serializable
data class Vow(val vowId: String, val habitIds: List<String>)

/**
 * The signed character (spec § 2, "Dossier" on screen). [homeStat] is the class: the district the
 * class belongs to; null = Harmony. [seed] feeds every deterministic roll of the game layer.
 */
@Serializable
data class Legend(
    val origin: Origin,
    val homeStat: Stat?,
    val shadows: List<String>,
    val vows: List<Vow>,
    val horizonMonths: Int,
    val address: Address,
    val heroName: String,
    val seed: Long,
    val signedDay: String,
    val signedAt: Long,
    val quickStart: Boolean = false,
)

/** Character creation finished (spec § 9.1). Everything of the story layer starts from here. */
@Serializable @SerialName("legend_signed")
data class LegendSigned(
    override val id: String,
    override val occurredAt: Long,
    override val day: String,
    val origin: Origin,
    val homeStat: Stat? = null,
    val shadows: List<String> = emptyList(),
    val vows: List<Vow> = emptyList(),
    val horizonMonths: Int,
    val address: Address = Address.NEUTRAL,
    val heroName: String = "",
    val legendSeed: Long,
    val quickStart: Boolean = false,
) : GameEvent

/** What started a comeback quest (spec § 7.2). */
@Serializable
enum class ComebackTrigger { RELAPSE, MISSED_TWICE, INACTIVE_DAYS, LOW_HP }

/** An offered comeback quest: "do one thing before [expiresAfterDay] closes". */
@Serializable
data class ComebackState(
    val offeredAt: Long,
    val offeredDay: String,
    val expiresAfterDay: String,
    val trigger: ComebackTrigger,
)
