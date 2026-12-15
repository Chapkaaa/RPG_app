package app.liferpg.feature.game

import androidx.annotation.StringRes
import app.liferpg.core.data.neon.Shadow
import app.liferpg.game.Address
import app.liferpg.game.Origin
import app.liferpg.game.Stat

/** Localised names for Neon City enums. */
object NeonText {
    @StringRes fun origin(o: Origin): Int = when (o) {
        Origin.CLEAN_SLATE -> R.string.origin_clean_slate
        Origin.AFTER_FALL -> R.string.origin_after_fall
        Origin.NIGHT_SHIFT -> R.string.origin_night_shift
        Origin.VETERAN -> R.string.origin_veteran
    }

    @StringRes fun originFor(o: Origin): Int = when (o) {
        Origin.CLEAN_SLATE -> R.string.origin_clean_slate_for
        Origin.AFTER_FALL -> R.string.origin_after_fall_for
        Origin.NIGHT_SHIFT -> R.string.origin_night_shift_for
        Origin.VETERAN -> R.string.origin_veteran_for
    }

    /** District of a stat (spec § 3.1); null = the Centre (Harmony). */
    @StringRes fun district(s: Stat?): Int = when (s) {
        Stat.STR -> R.string.district_arena
        Stat.INT -> R.string.district_archive
        Stat.DIS -> R.string.district_dojo
        Stat.WLT -> R.string.district_market
        Stat.WIL -> R.string.district_tower
        null -> R.string.district_centre
    }

    @StringRes fun shadow(s: Shadow): Int = when (s) {
        Shadow.SCROLL -> R.string.shadow_scroll
        Shadow.DELAY -> R.string.shadow_delay
        Shadow.SLEEP -> R.string.shadow_sleep
        Shadow.SPENDING -> R.string.shadow_spending
        Shadow.SUGAR -> R.string.shadow_sugar
        Shadow.SUBSTANCE -> R.string.shadow_substance
        Shadow.GAMES -> R.string.shadow_games
        Shadow.CHAOS -> R.string.shadow_chaos
    }

    @StringRes fun address(a: Address): Int = when (a) {
        Address.HE -> R.string.address_he
        Address.SHE -> R.string.address_she
        Address.NEUTRAL -> R.string.address_neutral
    }

    /** Approved NPC line for a text key; null = none yet (the line is not shown, spec § 13.4). */
    @StringRes fun npcLine(key: String): Int? = when (key) {
        app.liferpg.game.City.WARDEN_AFTER_RELAPSE -> R.string.npc_warden_after_relapse
        else -> null
    }

    /** Speaker label; only the Warden has an approved name so far. */
    @StringRes fun npcName(@Suppress("UNUSED_PARAMETER") stat: Stat?): Int = R.string.npc_warden
}
