package app.liferpg.core.data.finance

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Inclusive date range. */
data class DateRange(val start: LocalDate, val end: LocalDate) {
    operator fun contains(d: LocalDate): Boolean = d >= start && d <= end
}

/** What a transaction does to balances and category totals. Pure, integer-only. */
object FinanceRules {

    /** "Near the limit" from 80 % of the budget (ring turns warning). */
    const val NEAR_LIMIT_PERMILLE = 800L

    fun range(period: FinPeriod, today: LocalDate): DateRange = when (period) {
        FinPeriod.DAY -> DateRange(today, today)
        FinPeriod.WEEK -> {
            val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            DateRange(start, start.plusDays(6))
        }
        FinPeriod.MONTH -> month(YearMonth.from(today))
    }

    fun month(m: YearMonth): DateRange = DateRange(m.atDay(1), m.atEndOfMonth())

    // ------------------------------------------------------------------ validation

    sealed interface Invalid {
        data object NonPositiveAmount : Invalid
        data object MissingCategory : Invalid
        data object SameAccount : Invalid
        data object MissingTarget : Invalid
        data class SplitMismatch(val linesTotal: Long, val amount: Long) : Invalid
    }

    fun validate(tx: Transaction): Invalid? {
        if (tx.type != TxType.ADJUSTMENT && (tx.amountMinor <= 0 || tx.accountAmountMinor <= 0)) return Invalid.NonPositiveAmount
        if (tx.type == TxType.ADJUSTMENT && tx.accountAmountMinor == 0L) return Invalid.NonPositiveAmount
        when (tx.type) {
            TxType.EXPENSE, TxType.INCOME -> if (tx.categoryId == null) return Invalid.MissingCategory
            TxType.TRANSFER -> {
                if (tx.toAccountId == null || tx.toAmountMinor == null || tx.toAmountMinor <= 0) return Invalid.MissingTarget
                if (tx.toAccountId == tx.accountId) return Invalid.SameAccount
            }
            TxType.ADJUSTMENT -> Unit
        }
        if (tx.splits.isNotEmpty()) {
            if (tx.splits.any { it.amountMinor <= 0 }) return Invalid.NonPositiveAmount
            val s = tx.splits.sumOf { it.amountMinor }
            if (s != tx.amountMinor) return Invalid.SplitMismatch(s, tx.amountMinor)
        }
        return null
    }

    /**
     * Turns "main category + extra lines" from the amount popup into stored splits: the extra
     * lines keep their amounts and the main category gets the remainder. Returns empty when there
     * are no extra lines, or null if the extra lines exceed the total.
     */
    fun splitWithRemainder(total: Long, mainCategoryId: String, extra: List<SplitLine>): List<SplitLine>? {
        val lines = extra.filter { it.amountMinor > 0 }
        if (lines.isEmpty()) return emptyList()
        val rest = total - lines.sumOf { it.amountMinor }
        if (rest < 0) return null
        val merged = (if (rest > 0) listOf(SplitLine(mainCategoryId, rest)) else emptyList()) + lines
        return merged.groupBy { it.categoryId }.map { (id, l) -> SplitLine(id, l.sumOf { it.amountMinor }) }
    }

    // ------------------------------------------------------------------ balances

    /** Signed effect of [tx] on each account it touches, in that account's currency. */
    fun deltas(tx: Transaction): List<Pair<String, Long>> = when (tx.type) {
        TxType.EXPENSE -> listOf(tx.accountId to -tx.accountAmountMinor)
        TxType.INCOME -> listOf(tx.accountId to tx.accountAmountMinor)
        TxType.ADJUSTMENT -> listOf(tx.accountId to tx.accountAmountMinor)
        TxType.TRANSFER -> listOfNotNull(
            tx.accountId to -tx.accountAmountMinor,
            tx.toAccountId?.let { it to (tx.toAmountMinor ?: 0L) },
        )
    }

    /**
     * Current balance of every account: opening balance + all live transactions. Because it is
     * recomputed from scratch, editing or deleting any transaction is always reflected exactly.
     */
    fun balances(accounts: List<Account>, txs: List<Transaction>): Map<String, Long> {
        val b = accounts.associate { it.id to it.openingMinor }.toMutableMap()
        txs.forEach { tx -> deltas(tx).forEach { (acc, d) -> if (acc in b) b[acc] = b.getValue(acc) + d } }
        return b
    }

    /** Sum of balances in the base currency (accounts with an unknown rate are skipped). */
    fun totalInBase(accounts: List<Account>, balances: Map<String, Long>, rates: ExchangeRates): Long =
        accounts.sumOf { a -> rates.toBase(balances[a.id] ?: 0L, a.currency) ?: 0L }

    // ------------------------------------------------------------------ category totals

    /**
     * Base-currency amount per (sub-)category id for EXPENSE or INCOME transactions in [range].
     * Split lines are converted by allocating the converted total, so the parts sum exactly.
     */
    fun categoryTotals(txs: List<Transaction>, type: TxType, range: DateRange?, rates: ExchangeRates): Map<String, Long> {
        val out = HashMap<String, Long>()
        txs.asSequence().filter { it.type == type && (range == null || it.date in range) }.forEach { tx ->
            lines(tx, rates).forEach { (cat, v) -> out[cat] = (out[cat] ?: 0L) + v }
        }
        return out
    }

    /** Category lines of one transaction in the base currency. */
    fun lines(tx: Transaction, rates: ExchangeRates): List<Pair<String, Long>> {
        val base = baseAmount(tx, rates)
        if (tx.splits.isEmpty()) return listOfNotNull(tx.categoryId?.let { it to base })
        val parts = Money.allocate(base, tx.splits.map { it.amountMinor })
        return tx.splits.mapIndexed { i, l -> l.categoryId to parts[i] }
    }

    /** Value of [tx] in the base currency (entry amount, falling back to the account amount). */
    fun baseAmount(tx: Transaction, rates: ExchangeRates): Long =
        rates.toBase(tx.amountMinor, tx.currency) ?: 0L

    /** Adds every sub-category's total into its parent; returns totals keyed by top-level id. */
    fun rollUp(totals: Map<String, Long>, categories: List<Category>): Map<String, Long> {
        val parentOf = categories.associate { it.id to it.parentId }
        val out = HashMap<String, Long>()
        totals.forEach { (id, v) ->
            val top = parentOf[id] ?: id
            out[top] = (out[top] ?: 0L) + v
        }
        return out
    }

    /** Ids of [categoryId] and its sub-categories. */
    fun family(categoryId: String, categories: List<Category>): Set<String> =
        setOf(categoryId) + categories.filter { it.parentId == categoryId }.map { it.id }

    // ------------------------------------------------------------------ budgets

    /** The budget row in force for [month] (latest row starting on or before it), or null. */
    fun budgetFor(categoryId: String, month: YearMonth, budgets: List<Budget>): Budget? =
        budgets.filter { it.categoryId == categoryId && it.month <= month }
            .maxWithOrNull(compareBy<Budget> { it.month }.thenBy { it.createdAt })
            ?.takeIf { it.amountMinor != null && it.amountMinor > 0 }

    fun budgetProgress(
        categoryId: String,
        month: YearMonth,
        budgets: List<Budget>,
        categories: List<Category>,
        txs: List<Transaction>,
        rates: ExchangeRates,
    ): BudgetProgress? {
        val b = budgetFor(categoryId, month, budgets) ?: return null
        val spent = rollUp(categoryTotals(txs, TxType.EXPENSE, month(month), rates), categories)[categoryId] ?: 0L
        val limit = rates.convert(b.amountMinor!!, b.currency, rates.base) ?: return null
        return BudgetProgress(spent, limit, rates.base)
    }

    /**
     * `BudgetKept` facts for closed months: every top-level expense category whose month spending
     * stayed within its budget. A month counts only if the category already had a budget on the
     * month's first day (no bonus for a budget set on the 30th) and the month starts on or after
     * [epochDay] (install or last hero reset). Months from [fromMonth] up to, excluding, [currentMonth].
     */
    fun budgetsKept(
        categories: List<Category>,
        budgets: List<Budget>,
        txs: List<Transaction>,
        rates: ExchangeRates,
        currentMonth: YearMonth,
        epochDay: LocalDate,
        dayOf: (Long) -> LocalDate,
    ): List<BudgetKeptFact> {
        val out = mutableListOf<BudgetKeptFact>()
        categories.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null }.forEach { cat ->
            val rows = budgets.filter { it.categoryId == cat.id }
            val firstSetDay = rows.minOfOrNull { dayOf(it.createdAt) } ?: return@forEach
            var m = YearMonth.from(maxOf(firstSetDay, epochDay))
            while (m < currentMonth) {
                val first = m.atDay(1)
                if (first >= epochDay && first >= firstSetDay) {
                    budgetProgress(cat.id, m, budgets, categories, txs, rates)?.let { p ->
                        if (p.spentMinor <= p.budgetMinor) out += BudgetKeptFact(cat.id, cat.name, m)
                    }
                }
                m = m.plusMonths(1)
            }
        }
        return out
    }

    // ------------------------------------------------------------------ savings goals

    /**
     * Whether [goal] has been reached at any point since it was created:
     * - account goal: the account balance at the end of the creation day, or after any later
     *   transaction, was ≥ target (spending it afterwards does not undo it);
     * - category goal: the total put into the category (incl. sub-categories) since the creation
     *   day is ≥ target.
     * Recomputed from history, so deleting the transaction that reached it un-reaches it.
     */
    fun goalReached(goal: SavingsGoal, accounts: List<Account>, categories: List<Category>, txs: List<Transaction>, rates: ExchangeRates): Boolean {
        if (goal.targetMinor <= 0) return false
        goal.accountId?.let { accId ->
            val acc = accounts.firstOrNull { it.id == accId } ?: return false
            val target = rates.convert(goal.targetMinor, goal.currency, acc.currency) ?: return false
            val sorted = txs.filter { tx -> deltas(tx).any { it.first == accId } }.sortedWith(compareBy({ it.date }, { it.occurredAt }, { it.id }))
            var balance = acc.openingMinor
            var best = Long.MIN_VALUE
            var creationChecked = false
            for (tx in sorted) {
                if (tx.date > goal.createdDay && !creationChecked) { best = maxOf(best, balance); creationChecked = true }
                balance += deltas(tx).filter { it.first == accId }.sumOf { it.second }
                if (tx.date > goal.createdDay) best = maxOf(best, balance)
            }
            if (!creationChecked) best = maxOf(best, balance)
            return best >= target
        }
        goal.categoryId?.let { catId ->
            val fam = family(catId, categories)
            val kind = categories.firstOrNull { it.id == catId }?.kind ?: return false
            val type = if (kind == CategoryKind.INCOME) TxType.INCOME else TxType.EXPENSE
            val since = DateRange(goal.createdDay, LocalDate.MAX)
            val total = categoryTotals(txs, type, since, rates).filterKeys { it in fam }.values.sum()
            val target = rates.convert(goal.targetMinor, goal.currency, rates.base) ?: return false
            return total >= target
        }
        return false
    }

    /** Progress toward [goal] now (account balance, or category total since creation), in the goal currency. */
    fun goalCurrent(goal: SavingsGoal, accounts: List<Account>, categories: List<Category>, txs: List<Transaction>, rates: ExchangeRates): Long {
        goal.accountId?.let { accId ->
            val acc = accounts.firstOrNull { it.id == accId } ?: return 0
            val bal = balances(listOf(acc), txs)[accId] ?: 0
            return rates.convert(bal, acc.currency, goal.currency) ?: 0
        }
        goal.categoryId?.let { catId ->
            val fam = family(catId, categories)
            val kind = categories.firstOrNull { it.id == catId }?.kind ?: return 0
            val type = if (kind == CategoryKind.INCOME) TxType.INCOME else TxType.EXPENSE
            val total = categoryTotals(txs, type, DateRange(goal.createdDay, LocalDate.MAX), rates).filterKeys { it in fam }.values.sum()
            return rates.convert(total, rates.base, goal.currency) ?: 0
        }
        return 0
    }

    // ------------------------------------------------------------------ history & overview

    data class TxFilter(
        val accountId: String? = null,
        /** Matches the category or any of its sub-categories, incl. split lines. */
        val categoryId: String? = null,
        val range: DateRange? = null,
        val tagId: String? = null,
        val type: TxType? = null,
        val query: String = "",
    )

    fun filter(txs: List<Transaction>, f: TxFilter, categories: List<Category>): List<Transaction> {
        val fam = f.categoryId?.let { family(it, categories) }
        val q = f.query.trim().lowercase()
        return txs.filter { tx ->
            (f.accountId == null || tx.accountId == f.accountId || tx.toAccountId == f.accountId) &&
                (fam == null || tx.categoryId in fam || tx.splits.any { it.categoryId in fam }) &&
                (f.range == null || tx.date in f.range) &&
                (f.tagId == null || f.tagId in tx.tagIds) &&
                (f.type == null || tx.type == f.type) &&
                (q.isEmpty() || tx.note.lowercase().contains(q))
        }.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.occurredAt }.thenByDescending { it.id })
    }

    data class MonthOverview(
        val month: YearMonth,
        val incomeMinor: Long,
        val expenseMinor: Long,
        /** Top-level category id → base amount, largest first. */
        val expenses: List<Pair<String, Long>>,
        val incomes: List<Pair<String, Long>>,
    ) {
        val netMinor: Long get() = incomeMinor - expenseMinor
    }

    fun overview(month: YearMonth, txs: List<Transaction>, categories: List<Category>, rates: ExchangeRates): MonthOverview {
        val r = month(month)
        val exp = rollUp(categoryTotals(txs, TxType.EXPENSE, r, rates), categories)
        val inc = rollUp(categoryTotals(txs, TxType.INCOME, r, rates), categories)
        return MonthOverview(
            month, inc.values.sum(), exp.values.sum(),
            exp.entries.sortedByDescending { it.value }.map { it.key to it.value },
            inc.entries.sortedByDescending { it.value }.map { it.key to it.value },
        )
    }

    /** Income − expenses in [range], base currency (transfers and adjustments excluded). */
    fun net(txs: List<Transaction>, range: DateRange, rates: ExchangeRates): Long =
        categoryTotals(txs, TxType.INCOME, range, rates).values.sum() - categoryTotals(txs, TxType.EXPENSE, range, rates).values.sum()
}

data class BudgetKeptFact(val categoryId: String, val categoryName: String, val month: YearMonth)
