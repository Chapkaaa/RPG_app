package app.liferpg.core.data.finance

import app.liferpg.game.BudgetKept
import app.liferpg.game.GameEvent
import app.liferpg.game.SavingsGoalReached
import app.liferpg.game.TransactionLogged
import java.time.LocalDate

/**
 * Keeps the game ledger in line with finance data (spec §4.2) by **reconciliation** instead of
 * one-off writes: from the live finance facts we derive which events *should* exist, compare with
 * the live ledger and retract or add the difference. So a deleted transaction, a backdated expense
 * that breaks a closed month's budget or a deleted goal never leaves a bonus behind, and an undo
 * puts it back. The engine itself decides "first transaction of the day" on replay.
 *
 * Only facts created on or after the epoch (install / last hero reset) are rewarded, so resetting
 * the hero does not re-credit old history.
 */
object FinanceGameSync {

    data class Desired(
        /** transaction id → logging time (createdAt). One TransactionLogged per live transaction. */
        val logged: Map<String, Long>,
        val budgetsKept: List<BudgetKeptFact>,
        /** goal id → goal name, for goals reached. */
        val goalsReached: Map<String, String>,
    )

    data class Plan(
        val retract: List<String>,
        val logTransactions: List<Pair<String, Long>>,
        val keepBudgets: List<BudgetKeptFact>,
        val reachGoals: List<Pair<String, String>>,
    ) {
        val isEmpty: Boolean get() = retract.isEmpty() && logTransactions.isEmpty() && keepBudgets.isEmpty() && reachGoals.isEmpty()
    }

    fun desired(
        txs: List<Transaction>,
        categories: List<Category>,
        budgets: List<Budget>,
        goals: List<SavingsGoal>,
        accounts: List<Account>,
        rates: ExchangeRates,
        today: LocalDate,
        epochMillis: Long,
        epochDay: LocalDate,
        dayOf: (Long) -> LocalDate,
    ): Desired = Desired(
        logged = txs.filter { it.createdAt >= epochMillis && it.type != TxType.ADJUSTMENT }.associate { it.id to it.createdAt },
        budgetsKept = FinanceRules.budgetsKept(categories, budgets, txs, rates, java.time.YearMonth.from(today), epochDay, dayOf),
        goalsReached = goals.filter { it.createdAt >= epochMillis && FinanceRules.goalReached(it, accounts, categories, txs, rates) }
            .associate { it.id to it.name },
    )

    fun plan(desired: Desired, live: List<GameEvent>): Plan {
        val retract = mutableListOf<String>()

        val liveTx = live.filterIsInstance<TransactionLogged>()
        val seenTx = HashSet<String>()
        liveTx.sortedBy { it.occurredAt }.forEach { e ->
            if (e.transactionId !in desired.logged || !seenTx.add(e.transactionId)) retract += e.id
        }
        val logTransactions = desired.logged.filterKeys { it !in seenTx }.entries.sortedBy { it.value }.map { it.key to it.value }

        val wantBudgets = desired.budgetsKept.associateBy { it.categoryId to it.month.toString() }
        val seenBudget = HashSet<Pair<String, String>>()
        live.filterIsInstance<BudgetKept>().forEach { e ->
            val k = e.categoryId to e.month
            if (k !in wantBudgets || !seenBudget.add(k)) retract += e.id
        }
        val keepBudgets = wantBudgets.filterKeys { it !in seenBudget }.values.sortedWith(compareBy({ it.month }, { it.categoryId }))

        val seenGoal = HashSet<String>()
        live.filterIsInstance<SavingsGoalReached>().forEach { e ->
            if (e.goalId !in desired.goalsReached || !seenGoal.add(e.goalId)) retract += e.id
        }
        val reachGoals = desired.goalsReached.filterKeys { it !in seenGoal }.map { it.key to it.value }

        return Plan(retract, logTransactions, keepBudgets, reachGoals)
    }

    /** Ledger type tags the reconciliation reads. */
    val TYPE_TAGS = listOf("transaction_logged", "budget_kept", "savings_goal")
}
