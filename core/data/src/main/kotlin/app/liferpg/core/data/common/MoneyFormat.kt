package app.liferpg.core.data.common

import app.liferpg.core.data.finance.Currencies
import java.util.Locale
import kotlin.math.abs

/**
 * Integer-only money formatting from minor units (never floats).
 * - Ukrainian: `42 000,50 ₴`, `−1 200 $` (space groups, comma decimals, symbol after).
 * - English: `42,000.50 ₴`, `$1,200` (comma groups, point decimals, `$` before).
 * Groups and the symbol gap use a no-break space so an amount never wraps.
 */
object MoneyFormat {
    private const val NBSP = ' '

    enum class Sign {
        /** "−" for negatives only. */
        AUTO,

        /** Always "+" or "−" (transaction rows, flows). Zero has no sign. */
        ALWAYS,
    }

    fun symbol(currency: String): String = Currencies.of(currency).symbol

    fun format(
        minor: Long,
        currency: String,
        sign: Sign = Sign.AUTO,
        trimZeroCents: Boolean = true,
        locale: Locale = Locale.getDefault(),
    ): String {
        val uk = locale.language == "uk"
        val info = Currencies.of(currency)
        val a = abs(minor)
        val unit = pow10(info.minorDigits)
        val group = if (uk) NBSP.toString() else ","
        val major = (a / unit).toString().reversed().chunked(3).joinToString(group).reversed()
        val fracPart = a % unit
        val number = if (info.minorDigits == 0 || (trimZeroCents && fracPart == 0L)) major
        else major + (if (uk) "," else ".") + fracPart.toString().padStart(info.minorDigits, '0')
        val s = when {
            minor < 0 -> "−"
            sign == Sign.ALWAYS && minor > 0 -> "+"
            else -> ""
        }
        return if (!uk && info.symbolFirstInEnglish) "$s${info.symbol}$number" else "$s$number$NBSP${info.symbol}"
    }

    /** Plain number for an input field ("1200,5" → "1200,50"), no grouping and no symbol. */
    fun plain(minor: Long, locale: Locale = Locale.getDefault()): String {
        val a = abs(minor)
        val frac = a % 100
        val sep = if (locale.language == "uk") "," else "."
        return (if (minor < 0) "-" else "") + (a / 100).toString() + if (frac == 0L) "" else sep + frac.toString().padStart(2, '0')
    }

    /** Parses "120", "120.5", "120,50", "1 200" into minor units; null if not a non-negative amount. */
    fun parse(text: String): Long? {
        val t = text.trim().replace(',', '.').replace(" ", "").replace(" ", "").replace(" ", "")
        if (t.isEmpty()) return null
        val m = Regex("""^(\d{1,12})(?:\.(\d{0,2}))?$""").matchEntire(t) ?: return null
        val major = m.groupValues[1].toLong()
        val frac = m.groupValues[2].padEnd(2, '0').toLong()
        return major * 100 + frac
    }

    private fun pow10(n: Int): Long { var r = 1L; repeat(n) { r *= 10 }; return r }
}
