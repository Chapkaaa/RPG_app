package app.liferpg.game

/** One district as the UI shows it (spec § 3.1–3.2). [light] null = not measured yet. */
data class DistrictView(
    val stat: Stat,
    /** Rebuild tier: floor(level(statXpEver) / districtLevelsPerTier); never falls. */
    val tier: Int,
    /** Level of the stat's all-time XP (not lowered by decay). */
    val everLevel: Int,
    /** 0–100, relative to the user's own norm. */
    val light: Int?,
    val dim: Boolean,
)

/** Which NPC speaks and which text key; the UI shows the line only if an approved text exists for [key]. */
data class NpcLine(val stat: Stat?, val kind: NpcKind, val key: String)

enum class NpcKind { STORY, COMEBACK, WORRY, PRAISE }

object City {
    /** The NPC of a district, e.g. the Warden of the Tower (WIL). */
    const val WARDEN_AFTER_RELAPSE = "npc.warden.after_relapse"

    fun districts(state: HeroState, config: EconomyConfig): List<DistrictView> {
        val levels = Levels(config.levelXpFactor)
        val c = config.city
        return Stat.entries.map { st ->
            val level = levels.levelFor(state.statXpEver[st] ?: 0)
            val light = state.lightEma[st]?.let { (it / 10).coerceIn(0, 100) }
            DistrictView(st, level / c.districtLevelsPerTier, level, light, light != null && light < c.lightDimBelow)
        }
    }

    /**
     * At most one NPC line per app open, by priority: story > comeback > worry > praise (spec § 3.4).
     * Pure; null without a character. Campaign (story) lines arrive with phase E.
     */
    fun npcLine(state: HeroState, config: EconomyConfig): NpcLine? {
        val legend = state.legend ?: return null
        val cb = state.comeback
        if (cb != null) {
            return if (cb.trigger == ComebackTrigger.RELAPSE) NpcLine(Stat.WIL, NpcKind.COMEBACK, WARDEN_AFTER_RELAPSE)
            else NpcLine(legend.homeStat, NpcKind.COMEBACK, "npc.${legend.homeStat?.name?.lowercase() ?: "centre"}.comeback")
        }
        val ds = districts(state, config).filter { it.light != null }
        ds.filter { it.dim }.minWithOrNull(compareBy({ it.light }, { it.stat.ordinal }))
            ?.let { return NpcLine(it.stat, NpcKind.WORRY, "npc.${it.stat.name.lowercase()}.worry") }
        ds.filter { it.light!! >= config.city.lightGiftAt }.maxWithOrNull(compareBy({ it.light }, { -it.stat.ordinal }))
            ?.let { return NpcLine(it.stat, NpcKind.PRAISE, "npc.${it.stat.name.lowercase()}.praise") }
        return null
    }
}
