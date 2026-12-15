package app.liferpg.feature.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.finance.Currencies
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrAmountReadout
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrMoneyPad
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing

/**
 * Number-pad sheet for one amount (budget, balance, goal target). [allowNegative] adds a ± key
 * row (balances can be below zero). [nameLabel] adds a name field (savings goal).
 */
@Composable
fun AmountPadSheet(
    title: String,
    initialMinor: Long?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (minor: Long, name: String) -> Unit,
    caption: String? = null,
    allowNegative: Boolean = false,
    nameLabel: String? = null,
    initialName: String = "",
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,
    validate: (Long) -> Int? = { null },
) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    var text by rememberSaveable { mutableStateOf(initialMinor?.let { MoneyFormat.plain(kotlin.math.abs(it), java.util.Locale.ENGLISH) } ?: "") }
    var negative by rememberSaveable { mutableStateOf((initialMinor ?: 0) < 0) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    LrBottomSheet(onDismiss = onDismiss, title = title) {
        Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
            caption?.let { Text(it, style = t.bodySmall, color = c.textMuted) }
            if (nameLabel != null) LrTextField(name, { name = it.take(60) }, label = nameLabel)
            LrAmountReadout((if (negative) "−" else "") + display(text, money), Currencies.of(currency).symbol)
            LrMoneyPad(
                onDigit = { ch ->
                    val dot = text.indexOf('.')
                    if (!(dot >= 0 && text.length - dot > 2) && !(dot < 0 && text.length >= 10)) text = if (text == "0") ch.toString() else text + ch
                    error = null
                },
                onDecimal = { if ('.' !in text) text = text.ifEmpty { "0" } + "." },
                onBackspace = { text = text.dropLast(1) },
                decimalSeparator = money.decimal,
                backspaceDescription = stringResource(R.string.fin_backspace),
            )
            if (allowNegative) {
                LrSecondaryButton(stringResource(if (negative) R.string.fin_make_positive else R.string.fin_make_negative), { negative = !negative }, Modifier.fillMaxWidth())
            }
            error?.let { Text(stringResource(it), style = t.bodySmall, color = c.danger) }
            LrPrimaryButton(stringResource(DR.string.common_save), {
                val v = (MoneyFormat.parse(text) ?: 0L).let { if (negative) -it else it }
                val problem = when {
                    nameLabel != null && name.isBlank() -> R.string.fin_err_name
                    else -> validate(v)
                }
                if (problem != null) error = problem else { onSave(v, name.trim()); onDismiss() }
            }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
            if (onRemove != null && removeLabel != null) {
                Row { app.liferpg.core.design.component.LrDangerButton(removeLabel, { onRemove(); onDismiss() }, Modifier.fillMaxWidth(), icon = LrIcon.Delete) }
            }
        }
    }
}
