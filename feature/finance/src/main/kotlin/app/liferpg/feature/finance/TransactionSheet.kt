package app.liferpg.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.finance.CategoryKind
import app.liferpg.core.data.finance.Currencies
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.Money
import app.liferpg.core.data.finance.TxType
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrAmountReadout
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrDatePickerDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrMoneyPad
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTagSelector
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.TagUi
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named

/**
 * The amount popup (HANDOFF §8.10 SheetDialog + §8.9 number pad). Opened by a drop on the
 * board, by the tap path, or from history to edit. [onDeleted] lets the caller offer Undo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionSheet(request: TxRequest, onDismiss: () -> Unit, onDeleted: (String) -> Unit = {}) {
    val vm: TransactionEditorViewModel = hiltViewModel(key = request.key)
    LaunchedEffect(request.key) { vm.load(request) }
    val f by vm.form.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val d = data
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    val haptic = LocalHapticFeedback.current
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // "from" | "to" | "split"
    var datePicker by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(request.editId != null) }

    val acc = d?.account(f.accountId)
    val title = when (f.type) {
        TxType.EXPENSE -> stringResource(R.string.fin_sheet_expense)
        TxType.INCOME -> stringResource(R.string.fin_sheet_income)
        TxType.TRANSFER -> stringResource(R.string.fin_sheet_transfer)
        TxType.ADJUSTMENT -> stringResource(R.string.fin_adjustment)
    }
    LrBottomSheet(onDismiss = onDismiss, title = title) {
        if (d == null || !f.loaded) return@LrBottomSheet
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(LrSpacing.s12)) {
            // From → To chips (tap to change)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                val fromName = when (f.type) {
                    TxType.INCOME -> d.category(f.categoryId)?.name
                    else -> acc?.name
                }.orEmpty()
                val toName = when (f.type) {
                    TxType.INCOME -> acc?.name
                    TxType.TRANSFER -> d.account(f.toAccountId)?.name
                    else -> d.category(f.categoryId)?.name
                }.orEmpty()
                LrFilterChip(fromName, picking == "from", { picking = if (it) "from" else null }, Modifier.weight(1f, fill = false))
                app.liferpg.core.design.icon.LrIcon(LrIcon.Chevron, null, tint = c.textMuted, size = 18.dp)
                LrFilterChip(toName, picking == "to", { picking = if (it) "to" else null }, Modifier.weight(1f, fill = false))
            }
            if (picking == "from" || picking == "to") ChoiceList(d, f, picking!!, vm) { picking = null }

            // Entry amount
            val activeAmount = f.active == PadField.Amount
            val cur = if (f.type == TxType.TRANSFER) acc?.currency ?: f.currency else f.currency
            AmountBox(active = activeAmount, onClick = { vm.activate(PadField.Amount) }) {
                LrAmountReadout(display(f.amount, money), Currencies.of(cur).symbol, color = c.forType(f.type))
            }
            if (f.type != TxType.TRANSFER && f.type != TxType.ADJUSTMENT && Currencies.supported.size > 1) {
                LrSegmentedControl(Currencies.supported.map { it.code to "${it.symbol} ${it.code}" }, f.currency, vm::setCurrency)
            }
            ConversionRow(d, f, vm, money)

            LrMoneyPad(
                onDigit = { vm.digit(it) }, onDecimal = vm::decimal, onBackspace = vm::backspace,
                decimalSeparator = money.decimal, backspaceDescription = stringResource(R.string.fin_backspace),
            )

            // Date chips
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                LrFilterChip(stringResource(R.string.fin_today), f.date == d.today, { vm.setDate(d.today) })
                LrFilterChip(stringResource(R.string.fin_yesterday), f.date == d.today.minusDays(1), { vm.setDate(d.today.minusDays(1)) })
                val other = f.date != d.today && f.date != d.today.minusDays(1)
                LrFilterChip(if (other) money.date(f.date) else stringResource(R.string.fin_pick_date), other, { datePicker = true })
                if (!more) LrFilterChip(stringResource(R.string.fin_more_details), false, { more = true })
            }

            if (more) {
                LrTextField(f.note, vm::setNote, label = stringResource(R.string.fin_note), singleLine = false)
                LrTagSelector(
                    tags.map { TagUi(it.id, it.name, it.color) }, f.tagIds, vm::toggleTag, vm::createTag,
                    newTagLabel = stringResource(DR.string.tags_new), tagNameLabel = stringResource(DR.string.tags_name),
                    addLabel = stringResource(DR.string.tags_add), describeColor = { colorName(it) },
                )
                if (f.type == TxType.EXPENSE || f.type == TxType.INCOME) SplitSection(d, f, vm, money, picking == "split") { picking = if (it) "split" else null }
            }

            f.error?.let { Text(stringResource(it), style = t.bodySmall, color = c.danger) }
            LrPrimaryButton(
                stringResource(DR.string.common_save),
                {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    vm.save(onDismiss)
                },
                Modifier.fillMaxWidth(), icon = LrIcon.Check,
            )
            if (f.editId != null) {
                LrDangerButton(stringResource(R.string.fin_delete_tx), { vm.delete { onDeleted(it); onDismiss() } }, Modifier.fillMaxWidth(), icon = LrIcon.Delete)
            }
        }
    }
    if (datePicker && d != null) {
        LrDatePickerDialog(
            initial = f.date, onPick = { vm.setDate(it); datePicker = false }, onDismiss = { datePicker = false },
            confirmText = stringResource(DR.string.common_ok), dismissText = stringResource(DR.string.common_cancel),
        )
    }
}

/** Shows the canonical "123.4" text with the locale separator; empty reads as 0. */
internal fun display(text: String, money: MoneyText): String =
    text.ifEmpty { "0" }.replace('.', money.decimal)

@Composable
private fun AmountBox(active: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = LifeRpgTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(LrShapes.input).background(c.surface)
            .then(if (active) Modifier.neonBorder(LrShapes.input, 2.dp, c.focusRing) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LrSpacing.s12, vertical = LrSpacing.s8),
    ) { content() }
}

/** "Charged to the account" / "Received" when the two sides use different currencies. */
@Composable
private fun ConversionRow(d: FinanceData, f: TxForm, vm: TransactionEditorViewModel, money: MoneyText) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val acc = d.account(f.accountId) ?: return
    val (label, minor, cur, field, auto) = when (f.type) {
        TxType.TRANSFER -> {
            val to = d.account(f.toAccountId) ?: return
            if (to.currency == acc.currency) return
            Quint(stringResource(R.string.fin_received, to.name), vm.toMinor(f, d), to.currency, PadField.ToAmount, f.toAmount == null)
        }
        TxType.EXPENSE, TxType.INCOME -> {
            if (f.currency == acc.currency) return
            Quint(
                stringResource(if (f.type == TxType.EXPENSE) R.string.fin_charged else R.string.fin_credited, acc.name),
                vm.accountMinor(f, d), acc.currency, PadField.AccountAmount, f.accountAmount == null,
            )
        }
        else -> return
    }
    val active = f.active == field
    val entryCur = if (f.type == TxType.TRANSFER) acc.currency else f.currency
    val rate = minor?.let { Money.impliedRateMicros(vm.entryMinor(f), it) }
    AmountBox(active = active, onClick = { vm.activate(field) }) {
        Text(label, style = t.bodySmall, color = c.textMuted)
        Text(
            if (active && !auto) display(if (field == PadField.ToAmount) f.toAmount.orEmpty() else f.accountAmount.orEmpty(), money) + " " + Currencies.of(cur).symbol
            else money.of(minor ?: 0, cur),
            style = t.counter, color = c.text,
        )
        // Show the rate in the readable direction (1 $ = 41,5 ₴ rather than 1 ₴ = 0,024 $).
        val inverse = minor?.let { Money.impliedRateMicros(it, vm.entryMinor(f)) }
        val line = when {
            rate == null -> null
            rate >= Money.MICRO || inverse == null -> stringResource(R.string.fin_rate_line, Currencies.of(entryCur).symbol, rateText(rate, money), Currencies.of(cur).symbol)
            else -> stringResource(R.string.fin_rate_line, Currencies.of(cur).symbol, rateText(inverse, money), Currencies.of(entryCur).symbol)
        }
        Text(
            if (line != null) line + if (auto) " · " + stringResource(R.string.fin_rate_auto) else ""
            else stringResource(R.string.fin_rate_auto),
            style = t.bodySmall, color = c.textMuted,
        )
    }
}

private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

/** Rate micros → "41,5" / "0,024096". */
internal fun rateText(micros: Long, money: MoneyText): String {
    val r = (micros + 50) / 100 * 100 // 4 decimals are plenty for display
    val whole = r / Money.MICRO
    val frac = (r % Money.MICRO).toString().padStart(6, '0').take(4).trimEnd('0')
    return if (frac.isEmpty()) whole.toString() else "$whole${money.decimal}$frac"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceList(d: FinanceData, f: TxForm, which: String, vm: TransactionEditorViewModel, close: () -> Unit) {
    val c = LifeRpgTheme.colors
    // which side holds an account vs a category depends on the type
    val accountSide = when (f.type) {
        TxType.INCOME -> which == "to"
        TxType.TRANSFER -> true
        else -> which == "from"
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        if (accountSide) {
            d.accounts.filter { !it.archived }.forEach { a ->
                val selected = if (f.type == TxType.TRANSFER && which == "to") a.id == f.toAccountId else a.id == f.accountId
                LrFilterChip("${a.name} · ${Currencies.of(a.currency).symbol}", selected, {
                    if (f.type == TxType.TRANSFER && which == "to") vm.setToAccount(a.id) else vm.setAccount(a.id)
                    close()
                }, dotColor = c.named(a.color))
            }
        } else {
            val kind = if (f.type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
            val cats = d.categories.filter { it.kind == kind && !it.archived }
            cats.filter { it.parentId == null }.forEach { top ->
                (listOf(top) + cats.filter { it.parentId == top.id }).forEach { cat ->
                    LrFilterChip(if (cat.parentId != null) "· ${cat.name}" else cat.name, cat.id == f.categoryId, { vm.setCategory(cat.id); close() }, dotColor = c.named(cat.color))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SplitSection(d: FinanceData, f: TxForm, vm: TransactionEditorViewModel, money: MoneyText, picking: Boolean, setPicking: (Boolean) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val cur = Currencies.of(f.currency).symbol
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Text(stringResource(R.string.fin_split), style = t.label, color = c.secondary)
        if (f.splits.isNotEmpty()) {
            val rest = vm.splitRemainder(f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.category(f.categoryId)?.name.orEmpty(), style = t.body, color = c.text, modifier = Modifier.weight(1f))
                Text(money.of(rest, f.currency), style = t.counterSmall, color = if (rest < 0) c.danger else c.textMuted)
            }
            f.splits.forEachIndexed { i, s ->
                val active = f.active == PadField.Split(i)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(LrShapes.input).background(c.surface)
                        .then(if (active) Modifier.neonBorder(LrShapes.input, 2.dp, c.focusRing) else Modifier)
                        .clickable(role = Role.Button) { vm.activate(PadField.Split(i)) }
                        .padding(start = LrSpacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.category(s.categoryId)?.name.orEmpty(), style = t.body, color = c.text, modifier = Modifier.weight(1f))
                    Text(display(s.amount, money) + " " + cur, style = t.counterSmall, color = c.text)
                    LrIconButton(LrIcon.Close, stringResource(R.string.fin_split_remove), { vm.removeSplit(i) })
                }
            }
            if (vm.splitRemainder(f) < 0) Text(stringResource(R.string.fin_err_split), style = t.bodySmall, color = c.danger)
        } else {
            Text(stringResource(R.string.fin_split_hint), style = t.bodySmall, color = c.textMuted)
        }
        LrFilterChip(stringResource(R.string.fin_split_add), picking, setPicking)
        if (picking) {
            val kind = if (f.type == TxType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
            val cats = d.categories.filter { it.kind == kind && !it.archived && it.id != f.categoryId && f.splits.none { s -> s.categoryId == it.id } }
            // sub-categories of the main category first
            val ordered = cats.filter { it.parentId == f.categoryId } + cats.filter { it.parentId != f.categoryId }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                ordered.forEach { cat -> LrFilterChip(cat.name, false, { vm.addSplit(cat.id); setPicking(false) }, dotColor = c.named(cat.color)) }
            }
        }
    }
}

/** Shared: parse a canonical amount for display elsewhere. */
internal fun parseMinor(text: String): Long = MoneyFormat.parse(text) ?: 0L
