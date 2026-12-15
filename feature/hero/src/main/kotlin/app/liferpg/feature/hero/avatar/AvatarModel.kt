package app.liferpg.feature.hero.avatar

import androidx.compose.runtime.Immutable
import app.liferpg.game.HeroView
import app.liferpg.game.Mood
import app.liferpg.game.Stat
import app.liferpg.game.WardrobeSlot

/** Avatar layers in draw order (back → front). Wardrobe slots are a subset (spec §4.5). */
enum class AvatarSlot {
    BACKGROUND, AURA, BACK, BODY, LEGS, FEET, TORSO, HAIR, HEAD, FACE, ACCESSORY;

    /** Folder name under assets/avatar/. */
    val folder: String get() = name.lowercase()
}

/**
 * Data-driven avatar: which item sits in each slot + mood + per-stat visual tier (0..5).
 * Rendering never hard-codes looks: every item id maps to an asset file or a procedural drawer.
 */
@Immutable
data class AvatarSpec(
    val items: Map<AvatarSlot, String>,
    val mood: Mood,
    val tiers: Map<Stat, Int>,
) {
    fun tier(stat: Stat): Int = tiers[stat] ?: 0

    companion object {
        /** Starter outfit (also what shows before the wardrobe is seeded). */
        val DefaultItems: Map<AvatarSlot, String> = mapOf(
            AvatarSlot.BODY to "body_base",
            AvatarSlot.LEGS to "pants_cargo",
            AvatarSlot.FEET to "boots_runner",
            AvatarSlot.TORSO to "jacket_techwear",
            AvatarSlot.HAIR to "hair_undercut",
        )

        /** Body and hair are not wardrobe slots; every wardrobe slot maps 1:1 to its avatar layer. */
        fun itemsFor(equipped: Map<WardrobeSlot, String>?): Map<AvatarSlot, String> {
            if (equipped == null) return DefaultItems
            return DefaultItems.filterKeys { it == AvatarSlot.BODY || it == AvatarSlot.HAIR } +
                equipped.map { (slot, id) -> AvatarSlot.valueOf(slot.name) to id }
        }

        @JvmName("fromEquipped")
        fun from(view: HeroView, equipped: Map<WardrobeSlot, String>?) = from(view, itemsFor(equipped))

        fun from(view: HeroView, items: Map<AvatarSlot, String> = DefaultItems) = AvatarSpec(
            items = items,
            mood = view.mood,
            tiers = view.stats.mapValues { it.value.visualTier },
        )

        val Preview = AvatarSpec(DefaultItems, Mood.ENERGETIC, Stat.entries.associateWith { 0 })
    }
}
