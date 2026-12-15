package app.liferpg.core.data.finance

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

internal object F {
    val day: LocalDate = LocalDate.of(2026, 11, 18)
    val rates = ExchangeRates("UAH", mapOf("USD" to 41_500_000L))

    fun acc(id: String, currency: String = "UAH", opening: Long = 0) =
        Account(id, id, AccountType.CARD, currency, opening, "f_card", "secondary", 0, false, 0)

    fun cat(id: String, kind: CategoryKind = CategoryKind.EXPENSE, parent: String? = null) =
        Category(id, id, kind, parent, "f_cart", "primary", 0, false)

    private var seq = 0
    fun expense(acc: String, cat: String, amount: Long, date: LocalDate = day, currency: String = "UAH", accountAmount: Long = amount, splits: List<SplitLine> = emptyList(), createdAt: Long = 0) =
        Transaction("e${seq++}", TxType.EXPENSE, acc, null, cat, amount, currency, accountAmount, null, splits, date = date, occurredAt = 0, createdAt = createdAt)

    fun income(acc: String, cat: String, amount: Long, date: LocalDate = day, createdAt: Long = 0) =
        Transaction("i${seq++}", TxType.INCOME, acc, null, cat, amount, "UAH", amount, date = date, occurredAt = 0, createdAt = createdAt)

    fun transfer(from: String, to: String, amount: Long, received: Long, currency: String = "UAH", date: LocalDate = day) =
        Transaction("t${seq++}", TxType.TRANSFER, from, to, null, amount, currency, amount, received, date = date, occurredAt = 0, createdAt = 0)
}

class FinanceRulesTest {

    // ------------------------------------------------------------ conversions

    @Test fun `conversion is exact integer maths with half-up rounding`() {
        val r = F.rates
        assertThat(r.convert(100_00, "USD", "UAH")).isEqualTo(4_150_00) // 100 $ → 4 150 ₴
        assertThat(r.convert(4_150_00, "UAH", "USD")).isEqualTo(100_00)
        assertThat(r.convert(1, "UAH", "USD")).isEqualTo(0) // 0.01 ₴ = 0.00024 $
        assertThat(r.convert(21, "UAH", "USD")).isEqualTo(1) // 0.21 ₴ = 0.00506 $ → 0.01
        assertThat(r.convert(-100_00, "USD", "UAH")).isEqualTo(-4_150_00)
        assertThat(r.convert(5_00, "EUR", "UAH")).isNull() // no rate
        assertThat(r.convert(Long.MAX_VALUE / 1000, "UAH", "UAH")).isEqualTo(Long.MAX_VALUE / 1000)
    }

    @Test fun `explicit rate and implied rate round-trip`() {
        assertThat(Money.applyRate(250_00, 41_500_000)).isEqualTo(10_375_00)
        assertThat(Money.impliedRateMicros(250_00, 10_375_00)).isEqualTo(41_500_000)
        assertThat(Money.applyRate(1_00, 24_096)).isEqualTo(2) // 1 ₴ ≈ 0.024 $
        assertThat(Money.parseRateMicros("41,5")).isEqualTo(41_500_000)
        assertThat(Money.parseRateMicros("0.024096")).isEqualTo(24_096)
        assertThat(Money.parseRateMicros("0")).isNull()
        assertThat(Money.parseRateMicros("1.1234567")).isNull()
    }

    @Test fun `rebasing rates keeps cross values`() {
        val usd = F.rates.rebase("USD")
        assertThat(usd.base).isEqualTo("USD")
        assertThat(usd.micros["UAH"]).isEqualTo(24_096) // 1 ₴ = 0.024096 $
        assertThat(usd.convert(4_150_00, "UAH", "USD")).isEqualTo(100_00)
    }

    @Test fun `allocation always sums to the total`() {
        assertThat(Money.allocate(100, listOf(1, 1, 1))).isEqualTo(listOf(34L, 33L, 33L))
        assertThat(Money.allocate(4_150_00, listOf(60_00, 40_00))).isEqualTo(listOf(2_490_00L, 1_660_00L))
        assertThat(Money.allocate(7, listOf(0, 0))).isEqualTo(listOf(7L, 0L))
        val parts = Money.allocate(99_999, listOf(3, 7, 11, 13))
        assertThat(parts.sum()).isEqualTo(99_999)
    }

    // ------------------------------------------------------------ balances, transfers, edits

    @Test fun `balances from opening plus every transaction kind`() {
        val accs = listOf(F.acc("card", opening = 1_000_00), F.acc("usd", "USD", opening = 50_00))
        val txs = listOf(
            F.income("card", "salary", 30_000_00),
            F.expense("card", "food", 420_50),
            F.transfer("card", "usd", 4_150_00, 100_00),
            Transaction("adj", TxType.ADJUSTMENT, "usd", amountMinor = -5_00, currency = "USD", accountAmountMinor = -5_00, date = F.day, occurredAt = 0, createdAt = 0),
        )
        val b = FinanceRules.balances(accs, txs)
        assertThat(b["card"]).isEqualTo(1_000_00 + 30_000_00 - 420_50 - 4_150_00)
        assertThat(b["usd"]).isEqualTo(50_00 + 100_00 - 5_00)
        // total in base: card + usd × 41.5
        assertThat(FinanceRules.totalInBase(accs, b, F.rates)).isEqualTo(b["card"]!! + 145_00L * 415 / 10)
    }

    @Test fun `editing or deleting a transaction recalculates balances exactly`() {
        val accs = listOf(F.acc("card", opening = 500_00), F.acc("cash"))
        val t1 = F.expense("card", "food", 100_00)
        val t2 = F.transfer("card", "cash", 200_00, 200_00)
        val before = FinanceRules.balances(accs, listOf(t1, t2))
        assertThat(before).containsExactly("card", 200_00L, "cash", 200_00L)
        // edit: the expense was 150, from cash
        val edited = t1.copy(accountId = "cash", amountMinor = 150_00, accountAmountMinor = 150_00)
        assertThat(FinanceRules.balances(accs, listOf(edited, t2))).containsExactly("card", 300_00L, "cash", 50_00L)
        // delete the transfer
        assertThat(FinanceRules.balances(accs, listOf(edited))).containsExactly("card", 500_00L, "cash", -150_00L)
    }

    @Test fun `expense in another currency charges the account amount and counts the entry amount`() {
        val accs = listOf(F.acc("card"))
        val tx = F.expense("card", "travel", 20_00, currency = "USD", accountAmount = 845_00) // bank rate 42.25
        assertThat(FinanceRules.balances(accs, listOf(tx))["card"]).isEqualTo(-845_00)
        // category totals use the entry amount at the manual rate
        assertThat(FinanceRules.categoryTotals(listOf(tx), TxType.EXPENSE, null, F.rates)["travel"]).isEqualTo(830_00)
    }

    // ------------------------------------------------------------ splits

    @Test fun `split puts the remainder on the main category and validates totals`() {
        val lines = FinanceRules.splitWithRemainder(1_000_00, "food", listOf(SplitLine("snacks", 150_00), SplitLine("drinks", 0)))!!
        assertThat(lines).containsExactly(SplitLine("food", 850_00), SplitLine("snacks", 150_00)).inOrder()
        assertThat(FinanceRules.splitWithRemainder(100, "food", listOf(SplitLine("snacks", 101)))).isNull()
        assertThat(FinanceRules.splitWithRemainder(100, "food", emptyList())).isEmpty()

        val good = F.expense("card", "food", 1_000_00, splits = lines)
        assertThat(FinanceRules.validate(good)).isNull()
        val bad = good.copy(splits = listOf(SplitLine("food", 900_00)))
        assertThat(FinanceRules.validate(bad)).isEqualTo(FinanceRules.Invalid.SplitMismatch(900_00, 1_000_00))
    }

    @Test fun `split lines roll up into parents and convert without losing a kopiyka`() {
        val cats = listOf(F.cat("food"), F.cat("snacks", parent = "food"), F.cat("fun"))
        val tx = F.expense("usd", "food", 10_01, currency = "USD", splits = listOf(SplitLine("snacks", 3_34), SplitLine("fun", 6_67)))
        val own = FinanceRules.categoryTotals(listOf(tx), TxType.EXPENSE, null, F.rates)
        assertThat(own.values.sum()).isEqualTo(F.rates.convert(10_01, "USD", "UAH"))
        val up = FinanceRules.rollUp(own, cats)
        assertThat(up.keys).containsExactly("food", "fun")
        assertThat(up["food"]).isEqualTo(own["snacks"])
    }

    @Test fun `validation rejects broken transactions`() {
        assertThat(FinanceRules.validate(F.expense("a", "c", 0))).isEqualTo(FinanceRules.Invalid.NonPositiveAmount)
        assertThat(FinanceRules.validate(F.transfer("a", "a", 1, 1))).isEqualTo(FinanceRules.Invalid.SameAccount)
        assertThat(FinanceRules.validate(F.expense("a", "c", 5).copy(categoryId = null))).isEqualTo(FinanceRules.Invalid.MissingCategory)
    }

    // ------------------------------------------------------------ periods & budgets

    @Test fun `periods are day, ISO week and calendar month`() {
        assertThat(FinanceRules.range(FinPeriod.WEEK, F.day)).isEqualTo(DateRange(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 22)))
        assertThat(FinanceRules.range(FinPeriod.MONTH, F.day)).isEqualTo(DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
        assertThat(FinanceRules.range(FinPeriod.DAY, F.day).start).isEqualTo(F.day)
    }

    @Test fun `budget progress includes sub-categories and changes status near and over the limit`() {
        val cats = listOf(F.cat("food"), F.cat("snacks", parent = "food"))
        val budgets = listOf(Budget("b", "food", YearMonth.of(2026, 10), 5_000_00, "UAH", 0))
        val nov = YearMonth.of(2026, 11)
        fun progress(vararg t: Transaction) = FinanceRules.budgetProgress("food", nov, budgets, cats, t.toList(), F.rates)!!

        assertThat(progress(F.expense("c", "food", 1_000_00)).status).isEqualTo(BudgetStatus.UNDER)
        val near = progress(F.expense("c", "food", 3_000_00), F.expense("c", "snacks", 1_100_00))
        assertThat(near.spentMinor).isEqualTo(4_100_00)
        assertThat(near.status).isEqualTo(BudgetStatus.NEAR)
        assertThat(near.percent).isEqualTo(82)
        val over = progress(F.expense("c", "food", 5_000_01))
        assertThat(over.status).isEqualTo(BudgetStatus.OVER)
        assertThat(over.fraction).isEqualTo(1f)
        // other months do not count
        assertThat(progress(F.expense("c", "food", 9_000_00, date = LocalDate.of(2026, 10, 31))).spentMinor).isEqualTo(0)
    }

    @Test fun `latest budget row wins and a removed budget means no budget`() {
        val b = listOf(
            Budget("1", "food", YearMonth.of(2026, 9), 1_000_00, "UAH", 1),
            Budget("2", "food", YearMonth.of(2026, 11), 2_000_00, "UAH", 2),
            Budget("3", "food", YearMonth.of(2027, 1), null, "UAH", 3),
        )
        assertThat(FinanceRules.budgetFor("food", YearMonth.of(2026, 10), b)?.amountMinor).isEqualTo(1_000_00)
        assertThat(FinanceRules.budgetFor("food", YearMonth.of(2026, 12), b)?.amountMinor).isEqualTo(2_000_00)
        assertThat(FinanceRules.budgetFor("food", YearMonth.of(2027, 2), b)).isNull()
        assertThat(FinanceRules.budgetFor("food", YearMonth.of(2026, 8), b)).isNull()
    }

    @Test fun `budget in another currency is compared in the base currency`() {
        val cats = listOf(F.cat("travel"))
        val b = listOf(Budget("b", "travel", YearMonth.of(2026, 11), 100_00, "USD", 0)) // = 4 150 ₴
        val p = FinanceRules.budgetProgress("travel", YearMonth.of(2026, 11), b, cats, listOf(F.expense("c", "travel", 4_150_00)), F.rates)!!
        assertThat(p.budgetMinor).isEqualTo(4_150_00)
        assertThat(p.status).isEqualTo(BudgetStatus.NEAR)
        assertThat(p.spentMinor <= p.budgetMinor).isTrue()
    }

    // ------------------------------------------------------------ overview & history

    @Test fun `month overview splits income and expenses by top-level category`() {
        val cats = listOf(F.cat("food"), F.cat("snacks", parent = "food"), F.cat("fun"), F.cat("salary", CategoryKind.INCOME))
        val txs = listOf(
            F.income("card", "salary", 40_000_00),
            F.expense("card", "food", 3_000_00),
            F.expense("card", "snacks", 500_00),
            F.expense("card", "fun", 1_200_00),
            F.transfer("card", "cash", 1_000_00, 1_000_00),
            F.expense("card", "fun", 999_00, date = LocalDate.of(2026, 10, 3)),
        )
        val o = FinanceRules.overview(YearMonth.of(2026, 11), txs, cats, F.rates)
        assertThat(o.incomeMinor).isEqualTo(40_000_00)
        assertThat(o.expenseMinor).isEqualTo(4_700_00)
        assertThat(o.netMinor).isEqualTo(35_300_00)
        assertThat(o.expenses).containsExactly("food" to 3_500_00L, "fun" to 1_200_00L).inOrder()
    }

    @Test fun `history filter by account, category family, period and tag`() {
        val cats = listOf(F.cat("food"), F.cat("snacks", parent = "food"), F.cat("fun"))
        val a = F.expense("card", "snacks", 1_00).copy(tagIds = listOf("trip"))
        val b = F.expense("cash", "fun", 2_00, splits = listOf(SplitLine("fun", 1_00), SplitLine("food", 1_00)))
        val c = F.transfer("cash", "card", 3_00, 3_00, date = LocalDate.of(2026, 10, 1))
        val all = listOf(a, b, c)
        assertThat(FinanceRules.filter(all, FinanceRules.TxFilter(accountId = "card"), cats)).containsExactly(a, c)
        assertThat(FinanceRules.filter(all, FinanceRules.TxFilter(categoryId = "food"), cats)).containsExactly(a, b)
        assertThat(FinanceRules.filter(all, FinanceRules.TxFilter(range = FinanceRules.month(YearMonth.of(2026, 10))), cats)).containsExactly(c)
        assertThat(FinanceRules.filter(all, FinanceRules.TxFilter(tagId = "trip"), cats)).containsExactly(a)
    }

    // ------------------------------------------------------------ savings goals

    @Test fun `account goal is reached by history and un-reached when that transaction is deleted`() {
        val accs = listOf(F.acc("save", opening = 1_000_00))
        val goal = SavingsGoal("g", "Phone", "save", null, 10_000_00, "UAH", 0, F.day, false)
        val deposit = F.income("save", "salary", 9_500_00, date = F.day.plusDays(2))
        val spend = F.expense("save", "phone", 10_000_00, date = F.day.plusDays(3))
        assertThat(FinanceRules.goalReached(goal, accs, emptyList(), listOf(deposit), F.rates)).isTrue()
        // spending it afterwards keeps the goal reached
        assertThat(FinanceRules.goalReached(goal, accs, emptyList(), listOf(deposit, spend), F.rates)).isTrue()
        // deleting the deposit un-reaches it
        assertThat(FinanceRules.goalReached(goal, accs, emptyList(), listOf(spend), F.rates)).isFalse()
        assertThat(FinanceRules.goalCurrent(goal, accs, emptyList(), listOf(deposit), F.rates)).isEqualTo(10_500_00)
    }

    @Test fun `category goal counts money put in since the goal was created`() {
        val cats = listOf(F.cat("savings"), F.cat("deposit", parent = "savings"))
        val goal = SavingsGoal("g", "Cushion", null, "savings", 2_000_00, "UAH", 0, F.day, false)
        val before = F.expense("card", "savings", 5_000_00, date = F.day.minusDays(1))
        val a = F.expense("card", "savings", 1_500_00, date = F.day)
        val b = F.expense("card", "deposit", 500_00, date = F.day.plusDays(1))
        assertThat(FinanceRules.goalReached(goal, emptyList(), cats, listOf(before, a), F.rates)).isFalse()
        assertThat(FinanceRules.goalReached(goal, emptyList(), cats, listOf(before, a, b), F.rates)).isTrue()
    }
}
