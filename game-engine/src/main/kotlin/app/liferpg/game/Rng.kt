package app.liferpg.game

/**
 * The only randomness the engine may use (Neon City, DECISIONS 0.7 N5). Every roll is a pure
 * function of the legend seed and a stable key (event id, week id, chest id) plus a purpose tag,
 * so the same ledger always replays to the same crits, chests and boards on every device.
 * No other random source (JDK or Kotlin stdlib generators, clocks) is allowed in the engine: see DeterminismGuardTest.
 */
class SplitMix64(seed: Long) {
    private var state = seed

    fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xbf58476d1ce4e5b9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94d049bb133111eb
        return z xor (z ushr 31)
    }

    /** Uniform in 0 until [bound] (bound > 0), without modulo bias worth caring about at these sizes. */
    fun nextInt(bound: Int): Int {
        require(bound > 0)
        return ((nextLong() ushr 1) % bound).toInt()
    }

    /** True with probability [percent] / 100. */
    fun chance(percent: Int): Boolean = percent > 0 && (percent >= 100 || nextInt(100) < percent)

    private companion object {
        const val GOLDEN_GAMMA = -0x61c8864680b583ebL // 0x9e3779b97f4a7c15
    }
}

object GameRng {
    /** FNV-1a 64 over UTF-8 bytes: stable across JVMs and platforms (unlike String.hashCode). */
    fun hash(text: String): Long {
        var h = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        for (b in text.encodeToByteArray()) {
            h = h xor (b.toLong() and 0xff)
            h *= 0x100000001b3L
        }
        return h
    }

    /** A generator for one decision: same (seed, key, purpose) → same sequence. */
    fun of(legendSeed: Long, key: String, purpose: String): SplitMix64 =
        SplitMix64(legendSeed xor hash("$purpose|$key"))
}
