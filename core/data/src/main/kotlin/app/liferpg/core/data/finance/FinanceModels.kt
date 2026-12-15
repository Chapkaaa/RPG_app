package app.liferpg.core.data.finance

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

enum class AccountType { CASH, CARD, SAVINGS, CRYPTO, OTHER }

/** EXPENSE = spending category (bottom of the board); INCOME = income source (side). */
enum class CategoryKind { EXPENSE, INCOME }

/**
 * EXPENSE: account → category. INCOME: source → account. TRANSFER: account → account.
 * ADJUSTMENT: manual balance correction (signed; not income or spending).
 */
enum class TxType { EXPENSE, INCOME, TRANSFER, ADJUSTMENT }

enum class FinPeriod { DAY, WEEK, MONTH }

data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val currency: String,
    val openingMinor: Long,
    val icon: String,
    val color: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: Long,
)

data class Category(
    val id: String,
    val name: String,
    val kind: CategoryKind,
    /** Sub-category of this top-level category (one level deep). */
    val parentId: String?,
    val icon: String,
    val color: String,
    val sortOrder: Int,
    val archived: Boolean,
)

/** Monthly budget of a top-level expense category, effective from [month] until a newer row. null amount = removed. */
data class Budget(
    val id: String,
    val categoryId: String,
    val month: YearMonth,
    val amountMinor: Long?,
    val currency: String,
    val createdAt: Long,
)

/** Part of an expense or income assigned to one (sub-)category, in the entry currency. */
@Serializable
data class SplitLine(val categoryId: String, val amountMinor: Long)

/**
 * One money movement. Amounts are positive except for ADJUSTMENT.
 * - [amountMinor] / [currency]: what the user typed (entry currency).
 * - [accountAmountMinor]: what moved on [accountId], in that account's currency (= amount when the
 *   currencies match; otherwise converted, editable).
 * - [toAmountMinor]: TRANSFER only, what arrived on [toAccountId] in its currency.
 * - [splits]: optional lines (entry currency) that sum to [amountMinor]; empty = all on [categoryId].
 */
data class Transaction(
    val id: String,
    val type: TxType,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    val amountMinor: Long,
    val currency: String,
    val accountAmountMinor: Long,
    val toAmountMinor: Long? = null,
    val splits: List<SplitLine> = emptyList(),
    val note: String = "",
    val tagIds: List<String> = emptyList(),
    val date: LocalDate,
    val occurredAt: Long,
    val createdAt: Long,
)

/** Reach [targetMinor] on an account balance, or put that much into a category from creation on. */
data class SavingsGoal(
    val id: String,
    val name: String,
    val accountId: String?,
    val categoryId: String?,
    val targetMinor: Long,
    val currency: String,
    val createdAt: Long,
    val createdDay: LocalDate,
    val archived: Boolean,
)

enum class BudgetStatus { UNDER, NEAR, OVER }

data class BudgetProgress(val spentMinor: Long, val budgetMinor: Long, val currency: String) {
    /** 0..∞ (1 = exactly on budget). */
    val ratioPermille: Long get() = if (budgetMinor <= 0) 0 else spentMinor * 1000 / budgetMinor
    val fraction: Float get() = (ratioPermille.coerceAtMost(1000) / 1000f)
    val percent: Int get() = ((spentMinor * 100 + budgetMinor / 2) / budgetMinor.coerceAtLeast(1)).toInt()
    val status: BudgetStatus get() = when {
        spentMinor > budgetMinor -> BudgetStatus.OVER
        ratioPermille >= FinanceRules.NEAR_LIMIT_PERMILLE -> BudgetStatus.NEAR
        else -> BudgetStatus.UNDER
    }
    val leftMinor: Long get() = budgetMinor - spentMinor
}
