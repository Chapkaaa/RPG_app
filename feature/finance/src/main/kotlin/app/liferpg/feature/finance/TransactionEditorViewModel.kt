package app.liferpg.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.common.MoneyFormat
import app.liferpg.core.data.finance.FinanceData
import app.liferpg.core.data.finance.FinanceRepository
import app.liferpg.core.data.finance.FinanceRules
import app.liferpg.core.data.finance.SplitLine
import app.liferpg.core.data.finance.Transaction
import app.liferpg.core.data.finance.TxType
import app.liferpg.core.data.tags.Tag
import app.liferpg.core.data.tags.TagsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** What the amount popup should do: a new movement between two board tokens, or edit [editId]. */
data class TxRequest(
    val type: TxType,
    val accountId: String? = null,
    val categoryId: String? = null,
    val toAccountId: String? = null,
    val editId: String? = null,
    val nonce: Long = System.nanoTime(),
) {
    val key: String get() = "tx-$nonce"
}

/** Which amount the number pad types into. */
sealed interface PadField {
    data object Amount : PadField
    data object AccountAmount : PadField
    data object ToAmount : PadField
    data class Split(val index: Int) : PadField
}

data class SplitDraft(val categoryId: String, val amount: String = "")

data class TxForm(
    val loaded: Boolean = false,
    val editId: String? = null,
    val type: TxType = TxType.EXPENSE,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    /** Canonical "123.45" text (the UI shows the locale separator). */
    val amount: String = "",
    val currency: String = "UAH",
    /** null = derived from the manual rates. */
    val accountAmount: String? = null,
    val toAmount: String? = null,
    val date: LocalDate = LocalDate.MIN,
    val originalDate: LocalDate? = null,
    val occurredAt: Long? = null,
    val createdAt: Long? = null,
    val note: String = "",
    val tagIds: Set<String> = emptySet(),
    val splits: List<SplitDraft> = emptyList(),
    val active: PadField = PadField.Amount,
    val error: Int? = null,
)

@HiltViewModel
class TransactionEditorViewModel @Inject constructor(
    private val finance: FinanceRepository,
    private val tagsRepo: TagsRepository,
) : ViewModel() {

    val data: StateFlow<FinanceData?> = finance.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val tags: StateFlow<List<Tag>> = tagsRepo.tags.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _form = MutableStateFlow(TxForm())
    val form: StateFlow<TxForm> = _form.asStateFlow()

    fun load(req: TxRequest) {
        if (_form.value.loaded) return
        viewModelScope.launch {
            val d = finance.data.first()
            val today = d.today
            val f = if (req.editId != null) {
                val tx = d.transactions.firstOrNull { it.id == req.editId } ?: return@launch
                val main = tx.categoryId
                TxForm(
                    loaded = true, editId = tx.id, type = tx.type, accountId = tx.accountId, toAccountId = tx.toAccountId,
                    categoryId = tx.categoryId, amount = canonical(tx.amountMinor), currency = tx.currency,
                    accountAmount = if (tx.type != TxType.TRANSFER && tx.currency != d.account(tx.accountId)?.currency) canonical(tx.accountAmountMinor) else null,
                    toAmount = if (tx.type == TxType.TRANSFER && d.account(tx.accountId)?.currency != d.account(tx.toAccountId)?.currency) canonical(tx.toAmountMinor ?: 0) else null,
                    date = tx.date, originalDate = tx.date, occurredAt = tx.occurredAt, createdAt = tx.createdAt,
                    note = tx.note, tagIds = tx.tagIds.toSet(),
                    splits = tx.splits.filter { it.categoryId != main }.map { SplitDraft(it.categoryId, canonical(it.amountMinor)) },
                )
            } else {
                val acc = d.account(req.accountId)
                TxForm(
                    loaded = true, type = req.type, accountId = req.accountId, toAccountId = req.toAccountId, categoryId = req.categoryId,
                    currency = acc?.currency ?: d.rates.base, date = today,
                )
            }
            _form.value = f
        }
    }

    // ------------------------------------------------------------------ pad

    fun activate(field: PadField) = _form.update { it.copy(active = field, error = null) }

    fun digit(ch: Char) = edit { appendDigit(it, ch) }
    fun decimal() = edit { if ('.' in it) it else (it.ifEmpty { "0" } + ".") }
    fun backspace() = edit { it.dropLast(1) }

    private fun edit(op: (String) -> String) = _form.update { f ->
        when (val a = f.active) {
            PadField.Amount -> f.copy(amount = op(f.amount), error = null)
            PadField.AccountAmount -> f.copy(accountAmount = op(f.accountAmount ?: ""), error = null)
            PadField.ToAmount -> f.copy(toAmount = op(f.toAmount ?: ""), error = null)
            is PadField.Split -> f.copy(
                splits = f.splits.mapIndexed { i, s -> if (i == a.index) s.copy(amount = op(s.amount)) else s },
                error = null,
            )
        }
    }

    private fun appendDigit(text: String, ch: Char): String {
        val dot = text.indexOf('.')
        if (dot >= 0 && text.length - dot > 2) return text // two decimals max
        if (dot < 0 && text.length >= 10) return text
        if (text == "0") return ch.toString()
        return text + ch
    }

    // ------------------------------------------------------------------ fields

    fun setCurrency(code: String) = _form.update { it.copy(currency = code, accountAmount = null, active = PadField.Amount, error = null) }
    fun setAccount(id: String) = _form.update { f ->
        val cur = data.value?.account(id)?.currency
        f.copy(accountId = id, currency = if (f.type == TxType.TRANSFER) cur ?: f.currency else f.currency, accountAmount = null, toAmount = null, error = null)
    }
    fun setToAccount(id: String) = _form.update { it.copy(toAccountId = id, toAmount = null, error = null) }
    fun setCategory(id: String) = _form.update { f -> f.copy(categoryId = id, splits = f.splits.filter { it.categoryId != id }, error = null) }
    fun setDate(d: LocalDate) = _form.update { it.copy(date = d) }
    fun setNote(text: String) = _form.update { it.copy(note = text.take(300)) }
    fun toggleTag(id: String) = _form.update { f -> f.copy(tagIds = if (id in f.tagIds) f.tagIds - id else f.tagIds + id) }
    fun createTag(name: String, color: String) {
        viewModelScope.launch { val t = tagsRepo.create(name, color); toggleTag(t.id) }
    }

    fun addSplit(categoryId: String) = _form.update { f ->
        if (categoryId == f.categoryId || f.splits.any { it.categoryId == categoryId }) f
        else f.copy(splits = f.splits + SplitDraft(categoryId), active = PadField.Split(f.splits.size))
    }

    fun removeSplit(index: Int) = _form.update { f ->
        f.copy(splits = f.splits.filterIndexed { i, _ -> i != index }, active = PadField.Amount)
    }

    // ------------------------------------------------------------------ derived

    fun entryMinor(f: TxForm = form.value): Long = MoneyFormat.parse(f.amount) ?: 0L

    /** What the source account pays (or the income account receives), in its currency. */
    fun accountMinor(f: TxForm, d: FinanceData): Long? {
        val acc = d.account(f.accountId) ?: return null
        if (f.type == TxType.TRANSFER || f.currency == acc.currency) return entryMinor(f)
        f.accountAmount?.let { return MoneyFormat.parse(it) }
        return d.rates.convert(entryMinor(f), f.currency, acc.currency)
    }

    fun toMinor(f: TxForm, d: FinanceData): Long? {
        val from = d.account(f.accountId) ?: return null
        val to = d.account(f.toAccountId) ?: return null
        if (from.currency == to.currency) return entryMinor(f)
        f.toAmount?.let { return MoneyFormat.parse(it) }
        return d.rates.convert(entryMinor(f), from.currency, to.currency)
    }

    fun splitRemainder(f: TxForm): Long = entryMinor(f) - f.splits.sumOf { MoneyFormat.parse(it.amount) ?: 0L }

    // ------------------------------------------------------------------ save / delete

    fun save(onDone: () -> Unit) {
        val f = form.value
        val d = data.value ?: return
        val entry = entryMinor(f)
        val fail = { res: Int -> _form.update { it.copy(error = res) } }
        if (entry <= 0) return fail(R.string.fin_err_amount)
        val acc = d.account(f.accountId) ?: return fail(R.string.fin_err_account)
        val accountAmount = accountMinor(f, d) ?: return fail(R.string.fin_err_amount)
        if (accountAmount <= 0) return fail(R.string.fin_err_amount)
        var toAmount: Long? = null
        var splits = emptyList<SplitLine>()
        when (f.type) {
            TxType.TRANSFER -> {
                if (f.toAccountId == null || f.toAccountId == f.accountId) return fail(R.string.fin_err_same_account)
                toAmount = toMinor(f, d)?.takeIf { it > 0 } ?: return fail(R.string.fin_err_amount)
            }
            TxType.EXPENSE, TxType.INCOME -> {
                val main = f.categoryId ?: return fail(R.string.fin_err_category)
                val lines = f.splits.map { SplitLine(it.categoryId, MoneyFormat.parse(it.amount) ?: 0L) }
                splits = FinanceRules.splitWithRemainder(entry, main, lines) ?: return fail(R.string.fin_err_split)
            }
            TxType.ADJUSTMENT -> Unit
        }
        viewModelScope.launch {
            val now = finance.nowMillis()
            val occurredAt = when {
                f.occurredAt != null && f.date == f.originalDate -> f.occurredAt
                f.date == d.today -> now
                else -> f.date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
            val tx = Transaction(
                id = f.editId ?: finance.newId(),
                type = f.type,
                accountId = acc.id,
                toAccountId = if (f.type == TxType.TRANSFER) f.toAccountId else null,
                categoryId = if (f.type == TxType.TRANSFER) null else f.categoryId,
                amountMinor = entry,
                currency = if (f.type == TxType.TRANSFER) acc.currency else f.currency,
                accountAmountMinor = accountAmount,
                toAmountMinor = toAmount,
                splits = splits,
                note = f.note,
                tagIds = f.tagIds.toList(),
                date = f.date,
                occurredAt = occurredAt,
                createdAt = f.createdAt ?: now,
            )
            val invalid = finance.saveTransaction(tx)
            if (invalid == null) onDone() else fail(R.string.fin_err_generic)
        }
    }

    fun delete(onDeleted: (String) -> Unit) {
        val id = form.value.editId ?: return
        viewModelScope.launch { finance.deleteTransaction(id); onDeleted(id) }
    }

    private fun canonical(minor: Long): String = MoneyFormat.plain(minor, java.util.Locale.ENGLISH)
}
