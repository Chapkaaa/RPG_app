package app.liferpg.feature.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.finance.Account
import app.liferpg.core.data.finance.AccountType
import app.liferpg.core.data.finance.BudgetProgress
import app.liferpg.core.data.finance.BudgetStatus
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.Transaction
import app.liferpg.core.data.finance.TxType
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColors
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** How long the "Transaction deleted · Undo" toast stays. */
const val UNDO_WINDOW_MS = 8_000L

/** Locale-aware money formatter for the current per-app language. */
class MoneyText(val locale: Locale) {
    fun of(minor: Long, currency: String): String = MoneyFormat.format(minor, currency, locale = locale)
    fun signed(minor: Long, currency: String): String = MoneyFormat.format(minor, currency, MoneyFormat.Sign.ALWAYS, locale = locale)
    fun plain(minor: Long): String = MoneyFormat.plain(minor, locale)
    val decimal: Char get() = if (locale.language == "uk") ',' else '.'

    fun date(d: LocalDate): String = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    fun dayHeader(d: LocalDate): String =
        d.format(DateTimeFormatter.ofPattern("d MMMM", locale)) + ", " + d.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    fun month(m: YearMonth): String =
        m.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) } + " " + m.year
    fun monthShort(m: YearMonth): String = m.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
}

@Composable
fun rememberMoney(): MoneyText {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { MoneyText(locale) }
}

/** HANDOFF: income success, expense text (never red), transfer secondary. */
fun LrColors.forType(type: TxType): Color = when (type) {
    TxType.INCOME -> success
    TxType.EXPENSE -> text
    TxType.TRANSFER -> secondary
    TxType.ADJUSTMENT -> textMuted
}

fun LrColors.forBudget(p: BudgetProgress?): Color = when (p?.status) {
    null, BudgetStatus.UNDER -> success
    BudgetStatus.NEAR, BudgetStatus.OVER -> warning
}

fun accountTypeName(t: AccountType): Int = when (t) {
    AccountType.CASH -> R.string.fin_type_cash
    AccountType.CARD -> R.string.fin_type_card
    AccountType.SAVINGS -> R.string.fin_type_savings
    AccountType.CRYPTO -> R.string.fin_type_crypto
    AccountType.OTHER -> R.string.fin_type_other
}

fun accountTypeIcon(t: AccountType): LrIcon = when (t) {
    AccountType.CASH -> LrIcon.FCash
    AccountType.CARD -> LrIcon.FCard
    AccountType.SAVINGS -> LrIcon.FPiggy
    AccountType.CRYPTO -> LrIcon.Crypto
    AccountType.OTHER -> LrIcon.Finance
}

/**
 * Signed amount of [tx] as seen from [accountId] (or overall when null): expenses negative,
 * incomes positive, transfers negative out / positive in, in the matching currency.
 */
fun signedFor(tx: Transaction, data: FinanceData, accountId: String?): Pair<Long, String> = when (tx.type) {
    TxType.EXPENSE -> if (accountId != null) -tx.accountAmountMinor to (data.account(tx.accountId)?.currency ?: tx.currency) else -tx.amountMinor to tx.currency
    TxType.INCOME -> if (accountId != null) tx.accountAmountMinor to (data.account(tx.accountId)?.currency ?: tx.currency) else tx.amountMinor to tx.currency
    TxType.ADJUSTMENT -> tx.accountAmountMinor to (data.account(tx.accountId)?.currency ?: tx.currency)
    TxType.TRANSFER -> when (accountId) {
        tx.toAccountId -> (tx.toAmountMinor ?: 0L) to (data.account(tx.toAccountId)?.currency ?: tx.currency)
        else -> (if (accountId == null) tx.amountMinor else -tx.accountAmountMinor) to (data.account(tx.accountId)?.currency ?: tx.currency)
    }
}

/** One transaction row: icon, what, where, signed amount in mono (HANDOFF §8.6 transaction row). */
@Composable
fun TransactionRow(tx: Transaction, data: FinanceData, accountId: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    val cat = data.category(tx.categoryId)
    val acc = data.account(tx.accountId)
    val to = data.account(tx.toAccountId)
    val title = when (tx.type) {
        TxType.TRANSFER -> stringResource(R.string.fin_transfer_title, acc?.name.orEmpty(), to?.name.orEmpty())
        TxType.ADJUSTMENT -> stringResource(R.string.fin_adjustment)
        else -> if (tx.splits.size > 1) stringResource(R.string.fin_split_title, cat?.name.orEmpty(), tx.splits.size - 1) else cat?.name ?: stringResource(R.string.fin_unknown)
    }
    val sub = listOfNotNull(
        if (tx.type == TxType.TRANSFER || tx.type == TxType.ADJUSTMENT) null else acc?.name,
        tx.note.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val icon = when (tx.type) {
        TxType.TRANSFER -> LrIcon.FTransfer
        TxType.ADJUSTMENT -> LrIcon.Edit
        else -> LrIcon.byKey(cat?.icon, LrIcon.Finance)
    }
    val (amount, cur) = signedFor(tx, data, accountId)
    val typeWord = stringResource(
        when (tx.type) {
            TxType.EXPENSE -> R.string.fin_kind_expense
            TxType.INCOME -> R.string.fin_kind_income
            TxType.TRANSFER -> R.string.fin_kind_transfer
            TxType.ADJUSTMENT -> R.string.fin_adjustment
        },
    )
    LrListRow(
        title = title,
        subtitle = sub.ifBlank { null },
        leading = icon,
        onClick = onClick,
        modifier = modifier,
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                val text = if (tx.type == TxType.TRANSFER && accountId == null) money.of(amount, cur) else money.signed(amount, cur)
                Text(text, style = t.counterSmall, color = c.forType(tx.type), maxLines = 1)
                Text(typeWord, style = t.bodySmall, color = c.textMuted, maxLines = 1)
            }
        },
    )
}

/** Small "label: value" line for detail headers. */
@Composable
fun StatLine(label: String, value: String, valueColor: Color = LifeRpgTheme.colors.text) {
    val t = LifeRpgTheme.type
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = t.body, color = LifeRpgTheme.colors.textMuted, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, style = t.counterSmall, color = valueColor, maxLines = 1)
    }
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        LrSectionLabel(title)
        content()
    }
}

@Composable
fun colorName(key: String): String = stringResource(
    when (key) {
        "primary" -> DR.string.color_primary
        "secondary" -> DR.string.color_secondary
        "accent" -> DR.string.color_accent
        "gold" -> DR.string.color_gold
        "success" -> DR.string.color_success
        "violet" -> DR.string.color_violet
        "warning" -> DR.string.color_warning
        else -> DR.string.color_danger
    },
)

fun LrColors.accountTint(a: Account?): Color = named(a?.color ?: "secondary")

/** Empty-state paragraph. */
@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.textMuted, modifier = modifier.padding(vertical = LrSpacing.s8))
}
