package app.liferpg.game

/** Level curve (spec §4.2). Integer maths only: ⌊√(⌊xp/f⌋)⌋ == ⌊√(xp/f)⌋ for xp ≥ 0. */
class Levels(private val factor: Long) {
    fun levelFor(xp: Long): Int = maxOf(1, isqrt(maxOf(0L, xp) / factor).toInt())

    /** Cumulative XP at which [level] starts (level 1 starts at 0). */
    fun xpForLevel(level: Int): Long = if (level <= 1) 0 else factor * level.toLong() * level

    /** Progress inside the current level: (xp into level, xp needed for the next level). */
    fun progress(xp: Long): Pair<Long, Long> {
        val l = levelFor(xp)
        val start = xpForLevel(l)
        return (xp - start) to (xpForLevel(l + 1) - start)
    }

    companion object {
        fun isqrt(n: Long): Long {
            require(n >= 0)
            if (n < 2) return n
            var x = kotlin.math.sqrt(n.toDouble()).toLong()
            while (x * x > n) x--
            while ((x + 1) * (x + 1) <= n) x++
            return x
        }
    }
}
