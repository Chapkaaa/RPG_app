package app.liferpg.core.data.finance

import app.liferpg.game.BudgetKept
import app.liferpg.game.EconomyConfig
import app.liferpg.game.GameEngine
import app.liferpg.game.GameEvent
import app.liferpg.game.SavingsGoalReached
import app.liferpg.game.Stat
import app.liferpg.game.TransactionLogged
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * The finance → game hooks (§4.2) end to end on the pure engine: reconcile, apply the plan to a
 * fake ledger, replay, read WLT XP.
 */
class FinanceGameSyncTest {

    private val install = LocalDate.of(2026, 9, 1)
    private val engine = GameEngine(EconomyConfig(achievementRewards = false), install) // the hooks alone, no achievement bonuses
    private val cfg = EconomyConfig()

    private fun millis(d: LocalDate, hour: Int = 12) = d.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun dayOf(m: Long): LocalDate = java.time.Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate()

    /** A tiny ledger: live events, reconciled like FinanceRepositoryImpl does. */
    private inner class World {
        val ledger = mutableListOf<GameEvent>()
        var txs = listOf<Transaction>()
        var categories = listOf(F.cat("food"), F.cat("fun"), F.cat("savings"))
        var budgets = listOf<Budget>()
        var goals = listOf<SavingsGoal>()
        var accounts = listOf(F.acc("card", opening = 1_000_00))
        var epoch = millis(install, 0)
        private var n = 0

        fun reconcile(today: LocalDate) {
            val d = FinanceGameSync.desired(txs, categories, budgets, goals, accounts, F.rates, today, epoch, dayOf(epoch), ::dayOf)
            val plan = FinanceGameSync.plan(d, ledger)
            ledger.removeAll { it.id in plan.retract }
            val now = millis(today, 13)
            plan.logTransactions.forEach { (id, at) -> ledger += TransactionLogged("ev${n++}", at, dayOf(at).toString(), id) }
            plan.keepBudgets.forEach { f -> ledger += BudgetKept("ev${n++}", now, today.toString(), f.categoryId, f.categoryName, f.month.toString()) }
            plan.reachGoals.forEach { (g, name) -> ledger += SavingsGoalReached("ev${n++}", now, today.toString(), g, name) }
        }

        fun wlt(): Long = engine.replay(ledger).state.statXp.getValue(Stat.WLT)
        fun credits(): Long = engine.replay(ledger).state.credits
    }

    private fun tx(id: String, day: LocalDate, hour: Int, cat: String = "food", amount: Long = 100_00) =
        Transaction(id, TxType.EXPENSE, "card", null, cat, amount, "UAH", amount, date = day, occurredAt = millis(day, hour), createdAt = millis(day, hour))

    // ------------------------------------------------------------ TransactionLogged

    @Test fun `first transaction of the day gives +5 WLT once`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.txs = listOf(tx("a", d, 9), tx("b", d, 10), tx("c", d, 18))
        w.reconcile(d)
        assertThat(w.ledger.filterIsInstance<TransactionLogged>()).hasSize(3)
        assertThat(w.wlt()).isEqualTo(cfg.firstTransactionOfDayXp)
        assertThat(w.credits()).isEqualTo(Math.round(cfg.firstTransactionOfDayXp * cfg.creditsPerXpPercent / 100.0)) // CR = 0.5 × XP

        w.txs = w.txs + tx("d", d.plusDays(1), 9)
        w.reconcile(d.plusDays(1))
        assertThat(w.wlt()).isEqualTo(2 * cfg.firstTransactionOfDayXp)
    }

    @Test fun `deleting a transaction never leaves its bonus behind`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.txs = listOf(tx("only", d, 9))
        w.reconcile(d)
        assertThat(w.wlt()).isEqualTo(5)

        w.txs = emptyList() // deleted
        w.reconcile(d)
        assertThat(w.ledger).isEmpty()
        assertThat(w.wlt()).isEqualTo(0)

        w.txs = listOf(tx("only", d, 9)) // undo
        w.reconcile(d)
        assertThat(w.wlt()).isEqualTo(5)
    }

    @Test fun `deleting the first of two transactions keeps exactly one bonus for that day`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.txs = listOf(tx("a", d, 9), tx("b", d, 11))
        w.reconcile(d)
        w.txs = listOf(tx("b", d, 11))
        w.reconcile(d)
        assertThat(w.ledger.filterIsInstance<TransactionLogged>().map { it.transactionId }).containsExactly("b")
        assertThat(w.wlt()).isEqualTo(5)
    }

    @Test fun `reconciling twice is a no-op and history before the hero reset is not re-credited`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.txs = listOf(tx("old", d, 9), tx("new", d.plusDays(5), 9))
        w.epoch = millis(d.plusDays(3), 0) // hero reset on Nov 5
        w.reconcile(d.plusDays(5))
        val first = w.ledger.toList()
        w.reconcile(d.plusDays(5))
        assertThat(w.ledger).isEqualTo(first)
        assertThat(w.ledger.filterIsInstance<TransactionLogged>().map { it.transactionId }).containsExactly("new")
    }

    @Test fun `balance adjustments are not rewarded`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.txs = listOf(Transaction("adj", TxType.ADJUSTMENT, "card", amountMinor = 5_00, currency = "UAH", accountAmountMinor = 5_00, date = d, occurredAt = millis(d), createdAt = millis(d)))
        w.reconcile(d)
        assertThat(w.wlt()).isEqualTo(0)
    }

    // ------------------------------------------------------------ BudgetKept

    @Test fun `budget kept gives +30 WLT per category after the month closes`() {
        val w = World()
        val oct = YearMonth.of(2026, 10)
        w.budgets = listOf(
            Budget("b1", "food", oct, 5_000_00, "UAH", millis(LocalDate.of(2026, 9, 20))),
            Budget("b2", "fun", oct, 1_000_00, "UAH", millis(LocalDate.of(2026, 9, 20))),
        )
        w.txs = listOf(
            tx("f", LocalDate.of(2026, 10, 10), 12, "food", 4_999_00),
            tx("x", LocalDate.of(2026, 10, 11), 12, "fun", 1_500_00), // over budget
        )
        w.reconcile(LocalDate.of(2026, 10, 31)) // month still open
        assertThat(w.ledger.filterIsInstance<BudgetKept>()).isEmpty()

        w.reconcile(LocalDate.of(2026, 11, 1))
        val kept = w.ledger.filterIsInstance<BudgetKept>()
        assertThat(kept.map { it.categoryId to it.month }).containsExactly("food" to "2026-10")
        assertThat(w.wlt()).isEqualTo(cfg.budgetKeptXp + 2 * cfg.firstTransactionOfDayXp)
    }

    @Test fun `a late expense that breaks a closed month's budget removes the bonus, deleting it restores it`() {
        val w = World()
        val oct = YearMonth.of(2026, 10)
        w.budgets = listOf(Budget("b1", "food", oct, 5_000_00, "UAH", millis(LocalDate.of(2026, 9, 30))))
        w.txs = listOf(tx("f", LocalDate.of(2026, 10, 10), 12, "food", 4_000_00))
        w.reconcile(LocalDate.of(2026, 11, 3))
        assertThat(w.ledger.filterIsInstance<BudgetKept>()).hasSize(1)

        val late = tx("late", LocalDate.of(2026, 10, 28), 12, "food", 2_000_00).copy(createdAt = millis(LocalDate.of(2026, 11, 3)))
        w.txs = w.txs + late
        w.reconcile(LocalDate.of(2026, 11, 3))
        assertThat(w.ledger.filterIsInstance<BudgetKept>()).isEmpty()

        w.txs = w.txs - late
        w.reconcile(LocalDate.of(2026, 11, 3))
        assertThat(w.ledger.filterIsInstance<BudgetKept>()).hasSize(1)
    }

    @Test fun `no bonus for a month whose budget was set after it started`() {
        val w = World()
        w.budgets = listOf(Budget("b1", "food", YearMonth.of(2026, 10), 5_000_00, "UAH", millis(LocalDate.of(2026, 10, 30))))
        w.reconcile(LocalDate.of(2026, 12, 1))
        assertThat(w.ledger.filterIsInstance<BudgetKept>().map { it.month }).containsExactly("2026-11")
    }

    // ------------------------------------------------------------ SavingsGoalReached

    @Test fun `savings goal gives +100 WLT once and is withdrawn if the deposit is deleted`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.goals = listOf(SavingsGoal("g", "Laptop", "card", null, 5_000_00, "UAH", millis(d, 8), d, false))
        val deposit = Transaction("dep", TxType.INCOME, "card", null, "salary", 4_500_00, "UAH", 4_500_00, date = d.plusDays(1), occurredAt = millis(d.plusDays(1)), createdAt = millis(d.plusDays(1)))
        w.txs = listOf(deposit)
        w.reconcile(d.plusDays(1))
        assertThat(w.ledger.filterIsInstance<SavingsGoalReached>()).hasSize(1)
        assertThat(w.wlt()).isEqualTo(cfg.savingsGoalXp + cfg.firstTransactionOfDayXp)

        w.reconcile(d.plusDays(2))
        assertThat(w.ledger.filterIsInstance<SavingsGoalReached>()).hasSize(1)

        w.txs = emptyList()
        w.reconcile(d.plusDays(2))
        assertThat(w.ledger).isEmpty()
        assertThat(w.wlt()).isEqualTo(0)
    }

    @Test fun `deleting a reached goal removes its bonus`() {
        val w = World()
        val d = LocalDate.of(2026, 11, 2)
        w.goals = listOf(SavingsGoal("g", "Cushion", null, "savings", 1_000_00, "UAH", millis(d, 8), d, false))
        w.txs = listOf(tx("s", d, 12, "savings", 1_000_00))
        w.reconcile(d)
        assertThat(w.ledger.filterIsInstance<SavingsGoalReached>()).hasSize(1)
        w.goals = emptyList()
        w.reconcile(d)
        assertThat(w.ledger.filterIsInstance<SavingsGoalReached>()).isEmpty()
    }
}
