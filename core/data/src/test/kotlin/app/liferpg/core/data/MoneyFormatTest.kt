package app.liferpg.core.data

import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.common.MoneyFormat.Sign
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Locale

class MoneyFormatTest {
    private val uk = Locale.forLanguageTag("uk")
    private val en = Locale.ENGLISH

    @Test fun `ukrainian style puts the symbol after and uses comma decimals`() {
        assertThat(MoneyFormat.format(0, "UAH", locale = uk)).isEqualTo("0 ₴")
        assertThat(MoneyFormat.format(123456789, "UAH", locale = uk)).isEqualTo("1 234 567,89 ₴")
        assertThat(MoneyFormat.format(-1050, "USD", locale = uk)).isEqualTo("−10,50 $")
        assertThat(MoneyFormat.format(4_200_000, "UAH", Sign.ALWAYS, locale = uk)).isEqualTo("+42 000 ₴")
        assertThat(MoneyFormat.format(4_200_000, "UAH", trimZeroCents = false, locale = uk)).isEqualTo("42 000,00 ₴")
    }

    @Test fun `english style puts the dollar first`() {
        assertThat(MoneyFormat.format(120_050, "USD", locale = en)).isEqualTo("$1,200.50")
        assertThat(MoneyFormat.format(-320_000, "UAH", Sign.ALWAYS, locale = en)).isEqualTo("−3,200 ₴")
        assertThat(MoneyFormat.format(5, "USD", Sign.ALWAYS, locale = en)).isEqualTo("+$0.05")
        assertThat(MoneyFormat.format(0, "USD", Sign.ALWAYS, locale = en)).isEqualTo("$0")
    }

    @Test fun `parse minor units without floats`() {
        assertThat(MoneyFormat.parse("120")).isEqualTo(12_000)
        assertThat(MoneyFormat.parse("120,5")).isEqualTo(12_050)
        assertThat(MoneyFormat.parse("120,")).isEqualTo(12_000)
        assertThat(MoneyFormat.parse(" 0.07 ")).isEqualTo(7)
        assertThat(MoneyFormat.parse("1 200,50")).isEqualTo(120_050)
        assertThat(MoneyFormat.parse("1.234")).isNull()
        assertThat(MoneyFormat.parse("-5")).isNull()
        assertThat(MoneyFormat.parse("")).isNull()
        assertThat(MoneyFormat.plain(120_050, uk)).isEqualTo("1200,50")
        assertThat(MoneyFormat.plain(120_000, en)).isEqualTo("1200")
    }
}
