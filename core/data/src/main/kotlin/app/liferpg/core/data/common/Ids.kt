package app.liferpg.core.data.common

import java.security.SecureRandom
import java.util.UUID

/**
 * UUID v7 (RFC 9562): 48-bit unix-ms timestamp + random. Time-ordered, so indexes stay
 * compact and IDs created on different devices never collide — sync-ready.
 *
 * Monotonic within a millisecond (RFC 9562 §6.2 method 1): consecutive ids for the same
 * timestamp increment the 12-bit `rand_a` counter, so the ledger's (time, id) order always
 * matches creation order and fast taps never trigger a needless full replay.
 */
object Ids {
    private val random = SecureRandom()
    private var lastMillis = Long.MIN_VALUE
    private var lastCounter = 0

    @Synchronized
    fun newId(nowMillis: Long = System.currentTimeMillis()): String {
        val counter = if (nowMillis == lastMillis && lastCounter < MAX_COUNTER) {
            lastCounter + 1
        } else {
            random.nextInt(COUNTER_SEED_RANGE) // leave headroom for increments
        }
        lastMillis = nowMillis
        lastCounter = counter
        return uuidV7(nowMillis, counter, random).toString()
    }

    internal fun uuidV7(nowMillis: Long, randA: Int, rnd: java.util.Random): UUID {
        require(nowMillis >= 0) { "timestamp must be non-negative" }
        require(randA in 0..MAX_COUNTER)
        val randB = rnd.nextLong() and 0x3FFF_FFFF_FFFF_FFFFL // 62 bits
        val msb = ((nowMillis and 0xFFFF_FFFF_FFFFL) shl 16) or (0x7L shl 12) or randA.toLong()
        val lsb = randB or (0x2L shl 62) // variant 10
        return UUID(msb, lsb)
    }

    /** Extracts the creation timestamp of a v7 id (for debugging / sync ordering). */
    fun timestampOf(id: String): Long = UUID.fromString(id).mostSignificantBits ushr 16

    private const val MAX_COUNTER = 0xFFF
    private const val COUNTER_SEED_RANGE = 0x800
}
