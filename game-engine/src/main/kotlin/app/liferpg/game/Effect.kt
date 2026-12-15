package app.liferpg.game

import kotlinx.serialization.Serializable

/**
 * Output of the engine: one atomic change with the reason behind it, stored next to the event
 * so the Economy log can explain exactly why XP/HP/credits moved.
 */
@Serializable
data class Effect(
    val eventId: String,
    /** Position within the event's effects. */
    val index: Int,
    val day: String,
    val occurredAt: Long,
    val kind: EffectKind,
    val reason: Reason,
    /** Signed change (XP, HP, credits, tokens) or new level for level effects; 0 for pure notes. */
    val amount: Long,
    val stat: Stat? = null,
    val buff: Buff? = null,
    /** Habit/task/note name etc. for the log and insights. */
    val sourceId: String? = null,
    val sourceName: String? = null,
    /** Extra number for the reason text (streak, clean days, decay idle days …). */
    val value: Long? = null,
    /** Multipliers that shaped an XP amount, in application order. */
    val modifiers: List<Modifier> = emptyList(),
)

@Serializable
enum class EffectKind { XP, STAT_XP, HP, CREDITS, BUFF_ON, BUFF_OFF, LEVEL_UP, STAT_LEVEL, REST_TOKEN, NOTE, ACHIEVEMENT, STATIC, ITEM, CHEST }

@Serializable
enum class Reason {
    HABIT_COMPLETED, HABIT_MISSED, HABIT_FAILED, HABIT_SKIPPED, RELAPSE, CLEAN_DAY, CLEAN_MILESTONE,
    TASK_COMPLETED, SUBTASK_COMPLETED, NOTE_CREATED, DAILY_NOTE, DAILY_NOTE_TOO_SHORT, NOTES_CAP_REACHED,
    FIRST_TRANSACTION, BUDGET_KEPT, SAVINGS_GOAL, HP_RECOVERY, HARD_COMPLETION, DECAY,
    REST_TOKEN_GRANTED, REST_TOKEN_USED, REST_TOKEN_NONE, PENALTY_GRACE, PENALTY_VACATION,
    VACATION_SCHEDULED, VACATION_CANCELLED, BUFF_CHANGED, LEVEL_UP, STAT_LEVEL_CHANGED, ACHIEVEMENT, ITEM_PURCHASED,
    NOT_ENOUGH_CREDITS,
    // Neon City (0.7)
    MISS_CRACK, CRITICAL_HIT, LEGEND_SIGNED, COMEBACK_OFFERED, COMEBACK_COMPLETED, COMEBACK_EXPIRED,
    STATIC_ACTIVE_DAY, STATIC_IDLE_DAY, STATIC_LOW_HP,
    BOARD_GENERATED, QUEST_ACCEPTED, QUEST_REROLLED, QUEST_PROGRESS, QUEST_COMPLETED, QUEST_EXPIRED, QUEST_REJECTED,
    WEEKLY_CHEST, CHEST_DROPPED, CHEST_OPENED, LOOT, ITEM_BOUGHT, ITEM_USED, ITEM_REFUSED, STREAK_FREEZE_USED,
    NPC_GIFT,
}

@Serializable
data class Modifier(val code: ModifierCode, val percent: Int)

@Serializable
enum class ModifierCode { STREAK, PARENT_BONUS, OVERDUE, SHAKEN, TIRED, EXHAUSTED, ON_FIRE, SOFT_CAP, CRIT, FOCUS }
