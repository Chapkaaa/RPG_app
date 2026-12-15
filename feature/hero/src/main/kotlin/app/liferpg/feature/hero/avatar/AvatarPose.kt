package app.liferpg.feature.hero.avatar

import app.liferpg.game.Mood
import app.liferpg.game.Stat

/**
 * Body geometry in a 100 × 212 unit box (feet on y≈210), derived from mood and stat tiers so
 * every layer agrees: STR widens shoulders/arms, DIS straightens posture, mood lowers the head.
 */
data class AvatarPose(
    val cx: Float = 50f,
    val headY: Float,
    val shoulderY: Float,
    val shoulderHalf: Float,
    val waistHalf: Float,
    val armWidth: Float,
    val hipY: Float = 118f,
    /** Horizontal lean of the head (tired heads hang slightly forward). */
    val headLean: Float,
    val strTier: Int,
    val disTier: Int,
    val intTier: Int,
    val wltTier: Int,
    val wilTier: Int,
    val mood: Mood,
) {
    companion object {
        fun of(spec: AvatarSpec): AvatarPose {
            val drop = when (spec.mood) {
                Mood.ENERGETIC -> -1f
                Mood.NORMAL -> 0f
                Mood.TIRED -> 3f
                Mood.EXHAUSTED -> 6f
            }
            val str = spec.tier(Stat.STR)
            val dis = spec.tier(Stat.DIS)
            // Discipline straightens the back: it cancels part of a tired slump.
            val slump = (drop - dis * 0.4f).coerceAtLeast(if (drop < 0) drop else 0f)
            return AvatarPose(
                headY = 26f + slump,
                shoulderY = 51f + slump * 0.6f,
                shoulderHalf = 15f + 1.6f * str,
                waistHalf = 11f + 0.8f * str,
                armWidth = 6f + 0.9f * str,
                headLean = if (spec.mood == Mood.TIRED || spec.mood == Mood.EXHAUSTED) 1.5f else 0f,
                strTier = str, disTier = dis, intTier = spec.tier(Stat.INT),
                wltTier = spec.tier(Stat.WLT), wilTier = spec.tier(Stat.WIL), mood = spec.mood,
            )
        }
    }
}
