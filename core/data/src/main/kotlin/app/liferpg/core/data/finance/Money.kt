package app.liferpg.core.data.finance

import java.math.BigInteger

/**
 * A currency the app can hold. All amounts are stored in **minor units** (kopiyky / cents) as
 * `Long`; nothing here ever touches floating point.
 */
data class CurrencyInfo(val code: String, val symbol: String, val symbolFirstInEnglish: Boolean, val minorDigits: Int = 2)

object Currencies {
    val UAH = CurrencyInfo("UAH", "₴", symbolFirstInEnglish = false)
    val USD = CurrencyInfo("USD", "$", symbolFirstInEnglish = true)

    /**
     * Currencies offered in pickers. To add EUR: declare
     * `val EUR = CurrencyInfo("EUR", "€", symbolFirstInEnglish = false)` and append it here, then
     * give it a default rate in [ExchangeRates.Default] (or let the user enter one in Settings).
     */
    val supported: List<CurrencyInfo> = listOf(UAH, USD)

    const val DEFAULT_BASE = "UAH"

    fun of(code: String): CurrencyInfo = supported.firstOrNull { it.code == code } ?: CurrencyInfo(code, code, symbolFirstInEnglish = false)
}

/** Exact integer helpers: half-away-from-zero rounding, proportional allocation, rate maths. */
object Money {
    const val MICRO = 1_000_000L

    /** num / den rounded half away from zero. [den] must be positive. */
    fun divRound(num: BigInteger, den: BigInteger): Long {
        require(den.signum() > 0) { "denominator must be positive" }
        val (q, r) = num.abs().divideAndRemainder(den)
        val rounded = if (r.shiftLeft(1) >= den) q + BigInteger.ONE else q
        return (if (num.signum() < 0) rounded.negate() else rounded).longValueExact()
    }

    /**
     * Converts [minor] with an explicit rate: 1 major unit of the source = [rateMicros] / 1e6 major
     * units of the target. Used for transfers and entries with a hand-typed rate.
     */
    fun applyRate(minor: Long, rateMicros: Long, fromDigits: Int = 2, toDigits: Int = 2): Long {
        require(rateMicros > 0) { "rate must be positive" }
        val num = BigInteger.valueOf(minor) * BigInteger.valueOf(rateMicros) * BigInteger.TEN.pow(toDigits)
        val den = BigInteger.valueOf(MICRO) * BigInteger.TEN.pow(fromDigits)
        return divRound(num, den)
    }

    /** The rate (micros) implied by "[fromMinor] became [toMinor]"; null if either side is not positive. */
    fun impliedRateMicros(fromMinor: Long, toMinor: Long, fromDigits: Int = 2, toDigits: Int = 2): Long? {
        if (fromMinor <= 0 || toMinor <= 0) return null
        val num = BigInteger.valueOf(toMinor) * BigInteger.valueOf(MICRO) * BigInteger.TEN.pow(fromDigits)
        val den = BigInteger.valueOf(fromMinor) * BigInteger.TEN.pow(toDigits)
        return divRound(num, den)
    }

    /**
     * Splits [total] across [weights] proportionally so the parts **sum exactly** to [total]
     * (largest-remainder method; ties go to the earlier part). Weights must be ≥ 0. With all-zero
     * weights the whole total goes to the first part.
     */
    fun allocate(total: Long, weights: List<Long>): List<Long> {
        if (weights.isEmpty()) return emptyList()
        require(weights.all { it >= 0 }) { "weights must be non-negative" }
        val sum = weights.sum()
        if (sum == 0L) return weights.indices.map { if (it == 0) total else 0L }
        val t = BigInteger.valueOf(total)
        val s = BigInteger.valueOf(sum)
        val floors = LongArray(weights.size)
        val rems = arrayOfNulls<BigInteger>(weights.size)
        weights.forEachIndexed { i, w ->
            val (q, r) = (t * BigInteger.valueOf(w)).divideAndRemainder(s)
            // floor division for negative totals
            if (r.signum() < 0) { floors[i] = q.longValueExact() - 1; rems[i] = r + s } else { floors[i] = q.longValueExact(); rems[i] = r }
        }
        var left = total - floors.sum()
        val order = weights.indices.sortedWith(compareByDescending<Int> { rems[it]!! }.thenBy { it })
        var k = 0
        while (left > 0) { floors[order[k % order.size]]++; left--; k++ }
        return floors.toList()
    }

    /** Parses a decimal rate such as "41,5" or "41.123456" into micros; null if invalid or ≤ 0. */
    fun parseRateMicros(text: String): Long? {
        val t = text.trim().replace(',', '.').replace(" ", "").replace(" ", "")
        val m = Regex("""^(\d{1,9})(?:\.(\d{1,6}))?$""").matchEntire(t) ?: return null
        val v = m.groupValues[1].toLong() * MICRO + m.groupValues[2].padEnd(6, '0').ifEmpty { "0" }.toLong()
        return v.takeIf { it > 0 }
    }
}

/**
 * Manually entered exchange rates. `micros[c]` = value of **one major unit of c in [base]**, × 1e6
 * (e.g. USD → 41 500 000 for 1 $ = 41,50 ₴). The base currency is implicitly 1.
 */
data class ExchangeRates(val base: String, val micros: Map<String, Long>) {

    fun rateMicros(code: String): Long? = if (code == base) Money.MICRO else micros[code]?.takeIf { it > 0 }

    /** [minor] of [from] expressed in [to]; null if a rate is missing. */
    fun convert(minor: Long, from: String, to: String): Long? {
        if (from == to) return minor
        val rf = rateMicros(from) ?: return null
        val rt = rateMicros(to) ?: return null
        val df = Currencies.of(from).minorDigits
        val dt = Currencies.of(to).minorDigits
        val num = BigInteger.valueOf(minor) * BigInteger.valueOf(rf) * BigInteger.TEN.pow(dt)
        val den = BigInteger.valueOf(rt) * BigInteger.TEN.pow(df)
        return Money.divRound(num, den)
    }

    fun toBase(minor: Long, from: String): Long? = convert(minor, from, base)

    /** Direct rate from → to in micros (for prefilled conversion fields). */
    fun rateMicros(from: String, to: String): Long? {
        val rf = rateMicros(from) ?: return null
        val rt = rateMicros(to) ?: return null
        return Money.divRound(BigInteger.valueOf(rf) * BigInteger.valueOf(Money.MICRO), BigInteger.valueOf(rt))
    }

    /** Same rates expressed against [newBase] (used when the user changes the base currency). */
    fun rebase(newBase: String): ExchangeRates {
        if (newBase == base) return this
        val pivot = rateMicros(newBase) ?: return ExchangeRates(newBase, emptyMap())
        val all = (micros.keys + base).filter { it != newBase }
        return ExchangeRates(
            newBase,
            all.mapNotNull { c ->
                val r = rateMicros(c) ?: return@mapNotNull null
                c to Money.divRound(BigInteger.valueOf(r) * BigInteger.valueOf(Money.MICRO), BigInteger.valueOf(pivot))
            }.toMap(),
        )
    }

    companion object {
        /** Starting point only: the user sets real rates in Settings. */
        val Default = ExchangeRates(Currencies.DEFAULT_BASE, mapOf("USD" to 41_500_000L))
    }
}
