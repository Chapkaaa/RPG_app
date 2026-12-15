package app.liferpg.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.finance.Currencies
import app.liferpg.core.data.finance.ExchangeRates
import app.liferpg.core.data.finance.Money
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing

/** Base currency + manual exchange rates (spec §8, §9). All maths stays integer (rate × 1 000 000). */
@Composable
internal fun CurrencySection(vm: SettingsViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val sep = if (LocalConfiguration.current.locales[0].language == "uk") ',' else '.'
    val rates = ExchangeRates(s.baseCurrency, s.exchangeRatesMicros)
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Text(stringResource(R.string.settings_base_currency), style = t.body, color = c.text)
        LrSegmentedControl(
            Currencies.supported.map { it.code to "${it.symbol} ${it.code}" }, s.baseCurrency,
            { code -> if (code != s.baseCurrency) rates.rebase(code).let { r -> vm.setCurrency(r.base, r.micros) } },
        )
        Text(stringResource(R.string.settings_rates_hint), style = t.bodySmall, color = c.textMuted)
        Currencies.supported.filter { it.code != s.baseCurrency }.forEach { cur ->
            val current = rates.rateMicros(cur.code)?.let { rateText(it, sep) }.orEmpty()
            var text by rememberSaveable(cur.code, s.baseCurrency, current) { mutableStateOf(current) }
            val parsed = Money.parseRateMicros(text)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                LrTextField(
                    text, { text = it.take(16) },
                    label = stringResource(R.string.settings_rate_label, cur.symbol, Currencies.of(s.baseCurrency).symbol),
                    error = if (text.isNotBlank() && parsed == null) stringResource(R.string.settings_rate_invalid) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                LrSecondaryButton(stringResource(app.liferpg.core.design.R.string.common_save), {
                    parsed?.let { vm.setCurrency(s.baseCurrency, s.exchangeRatesMicros + (cur.code to it)) }
                }, enabled = parsed != null && text != current)
            }
        }
    }
}

private fun rateText(micros: Long, sep: Char): String {
    val whole = micros / Money.MICRO
    val frac = (micros % Money.MICRO).toString().padStart(6, '0').trimEnd('0')
    return if (frac.isEmpty()) whole.toString() else "$whole$sep$frac"
}
