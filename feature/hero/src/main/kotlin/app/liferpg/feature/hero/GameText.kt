package app.liferpg.feature.hero

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.liferpg.core.design.theme.LrStat
import app.liferpg.game.Buff
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.HeroTitle
import app.liferpg.game.Modifier
import app.liferpg.game.ModifierCode
import app.liferpg.game.Mood
import app.liferpg.game.Reason
import app.liferpg.game.Stat
import app.liferpg.game.Unlock

/** Localised names for engine enums. Shared by Hub, Hero and the debug panel. */
object GameText {
    @StringRes fun title(t: HeroTitle): Int = when (t) {
        HeroTitle.ROOKIE -> R.string.hero_title_rookie
        HeroTitle.RUNNER -> R.string.hero_title_runner
        HeroTitle.OPERATIVE -> R.string.hero_title_operative
        HeroTitle.VETERAN -> R.string.hero_title_veteran
        HeroTitle.ELITE -> R.string.hero_title_elite
        HeroTitle.LEGEND -> R.string.hero_title_legend
    }

    @StringRes fun stat(s: Stat): Int = when (s) {
        Stat.STR -> R.string.stat_str
        Stat.INT -> R.string.stat_int
        Stat.DIS -> R.string.stat_dis
        Stat.WLT -> R.string.stat_wlt
        Stat.WIL -> R.string.stat_wil
    }

    @StringRes fun statShort(s: Stat): Int = when (s) {
        Stat.STR -> R.string.stat_short_str
        Stat.INT -> R.string.stat_short_int
        Stat.DIS -> R.string.stat_short_dis
        Stat.WLT -> R.string.stat_short_wlt
        Stat.WIL -> R.string.stat_short_wil
    }

    @StringRes fun difficulty(d: app.liferpg.game.Difficulty): Int = when (d) {
        app.liferpg.game.Difficulty.TRIVIAL -> R.string.difficulty_trivial
        app.liferpg.game.Difficulty.EASY -> R.string.difficulty_easy
        app.liferpg.game.Difficulty.MEDIUM -> R.string.difficulty_medium
        app.liferpg.game.Difficulty.HARD -> R.string.difficulty_hard
    }

    @StringRes fun mood(m: Mood): Int = when (m) {
        Mood.ENERGETIC -> R.string.mood_energetic
        Mood.NORMAL -> R.string.mood_normal
        Mood.TIRED -> R.string.mood_tired
        Mood.EXHAUSTED -> R.string.mood_exhausted
    }

    @StringRes fun buff(b: Buff): Int = when (b) {
        Buff.SHAKEN -> R.string.buff_shaken
        Buff.TIRED -> R.string.buff_tired
        Buff.EXHAUSTED -> R.string.buff_exhausted
        Buff.ON_FIRE -> R.string.buff_on_fire
    }

    @StringRes fun unlock(u: Unlock): Int = when (u) {
        Unlock.SLOTS_TORSO_LEGS_FEET -> R.string.unlock_slots_torso_legs_feet
        Unlock.FIRST_RARE_ITEM -> R.string.unlock_first_rare_item
        Unlock.FIRST_VISUAL_TIER -> R.string.unlock_first_visual_tier
        Unlock.SLOTS_FACE_ACCESSORY -> R.string.unlock_slots_face_accessory
        Unlock.TITLE_OPERATIVE -> R.string.unlock_title_operative
        Unlock.STREAK_30_MILESTONE -> R.string.unlock_streak_30
        Unlock.SLOT_BACK -> R.string.unlock_slot_back
        Unlock.FIRST_EPIC_ITEM -> R.string.unlock_first_epic_item
        Unlock.SECOND_VISUAL_TIERS -> R.string.unlock_second_visual_tiers
        Unlock.SLOT_AURA -> R.string.unlock_slot_aura
        Unlock.TITLE_VETERAN_COSMETIC -> R.string.unlock_title_veteran
        Unlock.SLOT_BACKGROUND -> R.string.unlock_slot_background
        Unlock.TITLE_ELITE -> R.string.unlock_title_elite
        Unlock.LEGENDARY_GEAR -> R.string.unlock_legendary_gear
        Unlock.FULL_WARDROBE -> R.string.unlock_full_wardrobe
        Unlock.SEASON_RECAP -> R.string.unlock_season_recap
    }

    @StringRes fun reason(r: Reason): Int = when (r) {
        Reason.HABIT_COMPLETED -> R.string.reason_habit_completed
        Reason.HABIT_MISSED -> R.string.reason_habit_missed
        Reason.HABIT_FAILED -> R.string.reason_habit_failed
        Reason.HABIT_SKIPPED -> R.string.reason_habit_skipped
        Reason.RELAPSE -> R.string.reason_relapse
        Reason.CLEAN_DAY -> R.string.reason_clean_day
        Reason.CLEAN_MILESTONE -> R.string.reason_clean_day // plural, see headline()
        Reason.TASK_COMPLETED -> R.string.reason_task_completed
        Reason.SUBTASK_COMPLETED -> R.string.reason_subtask_completed
        Reason.NOTE_CREATED -> R.string.reason_note_created
        Reason.DAILY_NOTE -> R.string.reason_note_created // plural, see headline()
        Reason.DAILY_NOTE_TOO_SHORT -> R.string.reason_note_created // plural, see headline()
        Reason.NOTES_CAP_REACHED -> R.string.reason_notes_cap
        Reason.FIRST_TRANSACTION -> R.string.reason_first_transaction
        Reason.BUDGET_KEPT -> R.string.reason_budget_kept
        Reason.SAVINGS_GOAL -> R.string.reason_savings_goal
        Reason.HP_RECOVERY -> R.string.reason_hp_recovery
        Reason.HARD_COMPLETION -> R.string.reason_hard_completion
        Reason.DECAY -> R.string.reason_stat_level // plural, see headline()
        Reason.REST_TOKEN_GRANTED -> R.string.reason_rest_token_granted
        Reason.REST_TOKEN_USED -> R.string.reason_rest_token_used
        Reason.REST_TOKEN_NONE -> R.string.reason_rest_token_none
        Reason.PENALTY_GRACE -> R.string.reason_penalty_grace
        Reason.PENALTY_VACATION -> R.string.reason_penalty_vacation
        Reason.VACATION_SCHEDULED -> R.string.reason_vacation
        Reason.VACATION_CANCELLED -> R.string.reason_vacation_cancelled
        Reason.BUFF_CHANGED -> R.string.reason_effects
        Reason.LEVEL_UP -> R.string.reason_level_up
        Reason.STAT_LEVEL_CHANGED -> R.string.reason_stat_level
        Reason.ACHIEVEMENT -> R.string.reason_achievement
        Reason.ITEM_PURCHASED -> R.string.reason_item_purchased
        Reason.NOT_ENOUGH_CREDITS -> R.string.reason_not_enough_credits
        Reason.MISS_CRACK -> R.string.reason_miss_crack
        Reason.CRITICAL_HIT -> R.string.reason_critical_hit
        Reason.LEGEND_SIGNED -> R.string.reason_legend_signed
        Reason.COMEBACK_OFFERED -> R.string.reason_comeback_offered
        Reason.COMEBACK_COMPLETED -> R.string.reason_comeback_completed
        Reason.COMEBACK_EXPIRED -> R.string.reason_comeback_expired
        Reason.STATIC_ACTIVE_DAY, Reason.STATIC_IDLE_DAY, Reason.STATIC_LOW_HP -> R.string.reason_static
        Reason.BOARD_GENERATED -> R.string.reason_board
        Reason.QUEST_ACCEPTED -> R.string.reason_quest_accepted
        Reason.QUEST_REROLLED -> R.string.reason_quest_rerolled
        Reason.QUEST_PROGRESS -> R.string.reason_quest_progress
        Reason.QUEST_COMPLETED -> R.string.reason_quest_completed
        Reason.QUEST_EXPIRED -> R.string.reason_quest_expired
        Reason.QUEST_REJECTED, Reason.ITEM_REFUSED -> R.string.reason_unavailable
        Reason.WEEKLY_CHEST -> R.string.reason_weekly_chest
        Reason.CHEST_DROPPED -> R.string.reason_chest_dropped
        Reason.CHEST_OPENED -> R.string.reason_chest_opened
        Reason.LOOT -> R.string.reason_loot
        Reason.ITEM_BOUGHT -> R.string.reason_item_bought
        Reason.ITEM_USED -> R.string.reason_item_used
        Reason.STREAK_FREEZE_USED -> R.string.reason_streak_freeze
        Reason.NPC_GIFT -> R.string.reason_npc_gift
    }

    /** Headline for an effect: each reason gets exactly the arguments its string uses. */
    @Composable
    fun headline(e: Effect): String {
        val source = e.sourceName ?: stringResource(R.string.log_unknown_source)
        val statName = e.stat?.let { stringResource(stat(it)) } ?: ""
        val n = (e.value ?: 0L).toInt()
        val buff = e.buff
        return when {
            e.kind == EffectKind.BUFF_ON && buff != null -> stringResource(R.string.log_buff_on, stringResource(buff(buff)))
            e.kind == EffectKind.BUFF_OFF && buff != null -> stringResource(R.string.log_buff_off, stringResource(buff(buff)))
            e.reason == Reason.CLEAN_DAY -> stringResource(R.string.reason_clean_day, source, n)
            e.reason == Reason.CLEAN_MILESTONE -> pluralStringResource(R.plurals.reason_clean_milestone, n, source, n)
            e.reason == Reason.DAILY_NOTE -> pluralStringResource(R.plurals.reason_daily_note, n, n)
            e.reason == Reason.DAILY_NOTE_TOO_SHORT -> pluralStringResource(R.plurals.reason_daily_note_short, n, n)
            e.reason == Reason.DECAY -> pluralStringResource(R.plurals.reason_decay, n, statName, n)
            e.reason == Reason.STAT_LEVEL_CHANGED -> stringResource(R.string.reason_stat_level, statName)
            e.reason in NO_ARG_REASONS -> stringResource(reason(e.reason))
            else -> stringResource(reason(e.reason), source)
        }
    }

    private val NO_ARG_REASONS = setOf(
        Reason.NOTES_CAP_REACHED, Reason.FIRST_TRANSACTION, Reason.HP_RECOVERY, Reason.REST_TOKEN_GRANTED,
        Reason.REST_TOKEN_NONE, Reason.LEVEL_UP, Reason.ACHIEVEMENT, Reason.ITEM_PURCHASED,
        Reason.NOT_ENOUGH_CREDITS, Reason.BUFF_CHANGED,
        Reason.CRITICAL_HIT, Reason.LEGEND_SIGNED, Reason.COMEBACK_OFFERED, Reason.COMEBACK_COMPLETED,
        Reason.COMEBACK_EXPIRED, Reason.STATIC_ACTIVE_DAY, Reason.STATIC_IDLE_DAY, Reason.STATIC_LOW_HP,
        Reason.BOARD_GENERATED, Reason.QUEST_ACCEPTED, Reason.QUEST_REROLLED, Reason.QUEST_PROGRESS, Reason.QUEST_COMPLETED,
        Reason.QUEST_EXPIRED, Reason.QUEST_REJECTED, Reason.ITEM_REFUSED, Reason.WEEKLY_CHEST, Reason.CHEST_DROPPED,
        Reason.CHEST_OPENED, Reason.LOOT, Reason.ITEM_BOUGHT, Reason.ITEM_USED, Reason.NPC_GIFT,
    )

    @Composable
    fun modifier(m: Modifier): String {
        val factor = formatFactor(m.percent)
        return stringResource(
            when (m.code) {
                ModifierCode.STREAK -> R.string.mod_streak
                ModifierCode.PARENT_BONUS -> R.string.mod_parent
                ModifierCode.OVERDUE -> R.string.mod_overdue
                ModifierCode.SHAKEN -> R.string.mod_shaken
                ModifierCode.TIRED -> R.string.mod_tired
                ModifierCode.EXHAUSTED -> R.string.mod_exhausted
                ModifierCode.ON_FIRE -> R.string.mod_on_fire
                ModifierCode.SOFT_CAP -> R.string.mod_soft_cap
                ModifierCode.CRIT -> R.string.mod_crit
                ModifierCode.FOCUS -> R.string.mod_focus
            },
            factor,
        )
    }

    /** 75 → "0.75", 110 → "1.1", 150 → "1.5" */
    fun formatFactor(percent: Int): String {
        val whole = percent / 100
        val frac = (percent % 100).toString().padStart(2, '0').trimEnd('0')
        return if (frac.isEmpty()) whole.toString() else "$whole.$frac"
    }

    /** Signed number with a real minus sign and thin-space thousands: "+1 240", "−8". */
    fun signed(n: Long): String = (if (n > 0) "+" else if (n < 0) "−" else "") + grouped(kotlin.math.abs(n))

    fun grouped(n: Long): String = n.toString().reversed().chunked(3).joinToString(" ").reversed()
}

fun Stat.toLr(): LrStat = when (this) {
    Stat.STR -> LrStat.STR
    Stat.INT -> LrStat.INT
    Stat.DIS -> LrStat.DIS
    Stat.WLT -> LrStat.WLT
    Stat.WIL -> LrStat.WIL
}
