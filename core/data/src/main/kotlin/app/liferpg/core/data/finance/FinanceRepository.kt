package app.liferpg.core.data.finance

import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.JsonLists
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.common.enumOr
import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.AppMetaEntity
import app.liferpg.core.data.db.FinAccountEntity
import app.liferpg.core.data.db.FinBudgetEntity
import app.liferpg.core.data.db.FinCategoryEntity
import app.liferpg.core.data.db.FinGoalEntity
import app.liferpg.core.data.db.FinTransactionEntity
import app.liferpg.core.data.db.FinanceDao
import app.liferpg.core.data.game.CatchUpListener
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.game.BudgetKept
import app.liferpg.game.GameEvent
import app.liferpg.game.SavingsGoalReached
import app.liferpg.game.TransactionLogged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the finance screens derive their state from (one consistent snapshot). */
data class FinanceData(
    val accounts: List<Account>,
    /** Incl. archived (history needs their names); boards filter them out. */
    val categories: List<Category>,
    val budgets: List<Budget>,
    val transactions: List<Transaction>,
    val goals: List<SavingsGoal>,
    val rates: ExchangeRates,
    val today: LocalDate,
) {
    val balances: Map<String, Long> by lazy { FinanceRules.balances(accounts, transactions) }
    val totalInBase: Long by lazy { FinanceRules.totalInBase(accounts.filter { !it.archived }, balances, rates) }
    fun category(id: String?): Category? = categories.firstOrNull { it.id == id }
    fun account(id: String?): Account? = accounts.firstOrNull { it.id == id }
}

/** Hub tile: combined balance and this week's net flow, both in the base currency. */
data class FinanceSummary(val hasAccounts: Boolean, val totalMinor: Long, val weekNetMinor: Long, val currency: String)

data class AccountDraft(
    val id: String?,
    val name: String,
    val type: AccountType,
    val currency: String,
    val openingMinor: Long,
    val icon: String,
    val color: String,
)

data class CategoryDraft(
    val id: String?,
    val name: String,
    val kind: CategoryKind,
    val parentId: String?,
    val icon: String,
    val color: String,
)

/** Result of a delete request: rows referenced by history are archived instead of deleted. */
enum class RemoveResult { DELETED, ARCHIVED }

interface FinanceRepository {
    val data: Flow<FinanceData>
    val summary: Flow<FinanceSummary>

    /** Creates the default accounts and categories once (names come localised from the UI). */
    suspend fun ensureSeeded(accounts: List<AccountDraft>, categories: List<CategoryDraft>)

    suspend fun saveAccount(draft: AccountDraft): String
    suspend fun removeAccount(id: String): RemoveResult
    suspend fun restoreAccount(id: String)
    /** Records an ADJUSTMENT so the account shows [balanceMinor] now. */
    suspend fun setBalance(accountId: String, balanceMinor: Long)

    suspend fun saveCategory(draft: CategoryDraft): String
    suspend fun removeCategory(id: String): RemoveResult
    suspend fun moveCategory(id: String, toIndex: Int)
    /** Budget of a top-level expense category from the current month on; null removes it. */
    suspend fun setBudget(categoryId: String, amountMinor: Long?)

    /** Insert or update; returns null on success or the validation problem. */
    suspend fun saveTransaction(tx: Transaction): FinanceRules.Invalid?
    suspend fun deleteTransaction(id: String)
    /** Undo of [deleteTransaction]. */
    suspend fun restoreTransaction(id: String)

    suspend fun saveGoal(goal: SavingsGoal): String
    suspend fun deleteGoal(id: String)

    suspend fun setCurrency(base: String, ratesMicros: Map<String, Long>)

    fun newId(): String
    suspend fun nowMillis(): Long
    suspend fun today(): LocalDate

    /** Brings TransactionLogged / BudgetKept / SavingsGoalReached in line with the data. */
    suspend fun reconcileGame()
}

@Singleton
class FinanceRepositoryImpl @Inject constructor(
    private val dao: FinanceDao,
    private val meta: AppMetaDao,
    private val game: GameRepository,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) : FinanceRepository {

    private val mutex = Mutex()

    private val rates: Flow<ExchangeRates> = settings.settings.map { ExchangeRates(it.baseCurrency, it.exchangeRatesMicros) }

    override val data: Flow<FinanceData> = combine(
        combine(dao.observeAccounts(), dao.observeCategories(), dao.observeBudgets()) { a, c, b -> Triple(a, c, b) },
        dao.observeTransactions(),
        dao.observeGoals(),
        rates,
        game.hero.filterNotNull(),
    ) { (a, c, b), t, g, r, hero ->
        FinanceData(
            accounts = a.map { it.toModel() },
            categories = c.map { it.toModel() },
            budgets = b.map { it.toModel() },
            transactions = t.map { it.toModel() },
            goals = g.map { it.toModel() },
            rates = r,
            today = hero.today,
        )
    }

    override val summary: Flow<FinanceSummary> = data.map { d ->
        FinanceSummary(
            hasAccounts = d.accounts.any { !it.archived },
            totalMinor = d.totalInBase,
            weekNetMinor = FinanceRules.net(d.transactions, FinanceRules.range(FinPeriod.WEEK, d.today), d.rates),
            currency = d.rates.base,
        )
    }

    override fun newId(): String = Ids.newId(time.nowMillis())
    override suspend fun nowMillis(): Long = time.nowMillis()
    override suspend fun today(): LocalDate = game.clock().dayOf(time.nowMillis())

    override suspend fun ensureSeeded(accounts: List<AccountDraft>, categories: List<CategoryDraft>) = io {
        mutex.withLock {
            if (meta.get(KEY_SEEDED) != null) return@withLock
            val now = time.nowMillis()
            if (dao.accountRowCount() == 0 && dao.categoryRowCount() == 0) {
                accounts.forEachIndexed { i, d -> dao.upsertAccount(d.toEntity(Ids.newId(now), i, now, null)) }
                val ids = HashMap<String, String>()
                categories.forEachIndexed { i, d ->
                    val id = Ids.newId(now)
                    d.id?.let { ids[it] = id }
                    dao.upsertCategory(d.copy(parentId = d.parentId?.let { ids[it] }).toEntity(id, i, now, null))
                }
            }
            meta.upsert(AppMetaEntity(KEY_SEEDED, "1", now))
        }
    }

    // ------------------------------------------------------------------ accounts

    override suspend fun saveAccount(draft: AccountDraft): String = io {
        val now = time.nowMillis()
        val old = draft.id?.let { dao.account(it) }
        val id = old?.id ?: Ids.newId(now)
        val order = old?.sortOrder ?: (dao.accounts().maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.upsertAccount(draft.toEntity(id, order, old?.createdAt ?: now, old).copy(updatedAt = now))
        reconcileGame()
        id
    }

    override suspend fun removeAccount(id: String): RemoveResult = io {
        val old = dao.account(id) ?: return@io RemoveResult.DELETED
        val now = time.nowMillis()
        val used = dao.countForAccount(id) > 0 || dao.goals().any { it.accountId == id }
        val r = if (used) {
            dao.upsertAccount(old.copy(archived = true, updatedAt = now)); RemoveResult.ARCHIVED
        } else {
            dao.upsertAccount(old.copy(deletedAt = now, updatedAt = now)); RemoveResult.DELETED
        }
        reconcileGame()
        r
    }

    override suspend fun restoreAccount(id: String) = io {
        val old = dao.account(id) ?: return@io
        dao.upsertAccount(old.copy(archived = false, deletedAt = null, updatedAt = time.nowMillis()))
    }

    override suspend fun setBalance(accountId: String, balanceMinor: Long) = io {
        val acc = dao.account(accountId)?.toModel() ?: return@io
        val txs = dao.transactions().map { it.toModel() }
        val current = FinanceRules.balances(listOf(acc), txs)[accountId] ?: 0L
        val diff = balanceMinor - current
        if (diff == 0L) return@io
        val now = time.nowMillis()
        saveTransaction(
            Transaction(
                id = Ids.newId(now), type = TxType.ADJUSTMENT, accountId = accountId, amountMinor = diff,
                currency = acc.currency, accountAmountMinor = diff, date = today(), occurredAt = now, createdAt = now,
            ),
        )
        Unit
    }

    // ------------------------------------------------------------------ categories & budgets

    override suspend fun saveCategory(draft: CategoryDraft): String = io {
        val now = time.nowMillis()
        val old = draft.id?.let { dao.category(it) }
        val id = old?.id ?: Ids.newId(now)
        val order = old?.sortOrder ?: (dao.categories().maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.upsertCategory(draft.toEntity(id, order, old?.createdAt ?: now, old).copy(updatedAt = now))
        id
    }

    override suspend fun removeCategory(id: String): RemoveResult = io {
        val old = dao.category(id) ?: return@io RemoveResult.DELETED
        val now = time.nowMillis()
        val all = dao.categories()
        val fam = setOf(id) + all.filter { it.parentId == id }.map { it.id }
        val used = dao.transactions().any { tx -> tx.categoryId in fam || decodeSplits(tx.splits).any { it.categoryId in fam } } ||
            dao.goals().any { it.categoryId in fam }
        val r = if (used) {
            all.filter { it.id in fam }.forEach { dao.upsertCategory(it.copy(archived = true, updatedAt = now)) }
            RemoveResult.ARCHIVED
        } else {
            all.filter { it.id in fam }.forEach { dao.upsertCategory(it.copy(deletedAt = now, updatedAt = now)) }
            RemoveResult.DELETED
        }
        reconcileGame()
        r
    }

    override suspend fun moveCategory(id: String, toIndex: Int) = io {
        val all = dao.categories().sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
        val moving = all.firstOrNull { it.id == id } ?: return@io
        val siblings = all.filter { it.kind == moving.kind && it.parentId == moving.parentId && it.id != id }.toMutableList()
        siblings.add(toIndex.coerceIn(0, siblings.size), moving)
        val now = time.nowMillis()
        dao.upsertCategories(siblings.mapIndexed { i, c -> c.copy(sortOrder = i, updatedAt = now) })
    }

    override suspend fun setBudget(categoryId: String, amountMinor: Long?) = io {
        val now = time.nowMillis()
        val month = YearMonth.from(today()).toString()
        val base = settings.settings.first().baseCurrency
        val existing = dao.budgets().firstOrNull { it.categoryId == categoryId && it.month == month }
        val amount = amountMinor?.takeIf { it > 0 }
        dao.upsertBudget(
            existing?.copy(amountMinor = amount, currency = base, updatedAt = now)
                ?: FinBudgetEntity(Ids.newId(now), categoryId, month, amount, base, now, now),
        )
        reconcileGame()
    }

    // ------------------------------------------------------------------ transactions

    override suspend fun saveTransaction(tx: Transaction): FinanceRules.Invalid? = io {
        FinanceRules.validate(tx)?.let { return@io it }
        val now = time.nowMillis()
        val old = dao.transaction(tx.id)
        dao.upsertTransaction(tx.toEntity(createdAt = old?.createdAt ?: tx.createdAt, updatedAt = now))
        reconcileGame()
        null
    }

    override suspend fun deleteTransaction(id: String) = io {
        val old = dao.transaction(id) ?: return@io
        val now = time.nowMillis()
        dao.upsertTransaction(old.copy(deletedAt = now, updatedAt = now))
        reconcileGame()
    }

    override suspend fun restoreTransaction(id: String) = io {
        val old = dao.transaction(id) ?: return@io
        dao.upsertTransaction(old.copy(deletedAt = null, updatedAt = time.nowMillis()))
        reconcileGame()
    }

    // ------------------------------------------------------------------ goals

    override suspend fun saveGoal(goal: SavingsGoal): String = io {
        val now = time.nowMillis()
        val old = dao.goal(goal.id)
        dao.upsertGoal(
            FinGoalEntity(
                id = goal.id, name = goal.name.trim(), accountId = goal.accountId, categoryId = goal.categoryId,
                targetMinor = goal.targetMinor, currency = goal.currency,
                createdDay = old?.createdDay ?: goal.createdDay.toString(), archived = goal.archived,
                createdAt = old?.createdAt ?: goal.createdAt, updatedAt = now,
            ),
        )
        reconcileGame()
        goal.id
    }

    override suspend fun deleteGoal(id: String) = io {
        val old = dao.goal(id) ?: return@io
        val now = time.nowMillis()
        dao.upsertGoal(old.copy(deletedAt = now, updatedAt = now))
        reconcileGame()
    }

    override suspend fun setCurrency(base: String, ratesMicros: Map<String, Long>) {
        settings.setCurrency(base, ratesMicros.filterKeys { it != base })
        reconcileGame()
    }

    // ------------------------------------------------------------------ game hooks

    override suspend fun reconcileGame() = io {
        mutex.withLock {
            val clock = game.clock()
            val now = time.nowMillis()
            val epoch = game.epochMillis()
            val s = settings.settings.first()
            val desired = FinanceGameSync.desired(
                txs = dao.transactions().map { it.toModel() },
                categories = dao.categories().map { it.toModel() },
                budgets = dao.budgets().map { it.toModel() },
                goals = dao.goals().map { it.toModel() },
                accounts = dao.accounts().map { it.toModel() },
                rates = ExchangeRates(s.baseCurrency, s.exchangeRatesMicros),
                today = clock.dayOf(now),
                epochMillis = epoch,
                epochDay = clock.dayOf(epoch),
                dayOf = clock::dayOf,
            )
            val live = FinanceGameSync.TYPE_TAGS.flatMap { game.liveEvents(it, "0000-01-01") }
            val plan = FinanceGameSync.plan(desired, live)
            if (plan.isEmpty) return@withLock
            val add = ArrayList<GameEvent>()
            plan.logTransactions.forEach { (txId, at) ->
                add += TransactionLogged(Ids.newId(at), at, clock.dayOf(at).toString(), txId)
            }
            plan.keepBudgets.forEach { f ->
                val st = game.stamp(now)
                add += BudgetKept(st.id, st.occurredAt, st.day, f.categoryId, f.categoryName, f.month.toString())
            }
            plan.reachGoals.forEach { (goalId, name) ->
                val st = game.stamp(now)
                add += SavingsGoalReached(st.id, st.occurredAt, st.day, goalId, name)
            }
            game.replace(plan.retract, add)
        }
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        private const val KEY_SEEDED = "finance.seeded"
    }
}

/** Month-end budgets are judged after the rollover that closes the month. */
class FinanceCatchUpListener @Inject constructor(private val finance: FinanceRepository) : CatchUpListener {
    override suspend fun afterCatchUp() = finance.reconcileGame()
}

// ---------------------------------------------------------------------- mapping

private val splitJson = Json { ignoreUnknownKeys = true }
private val splitSer = ListSerializer(SplitLine.serializer())

internal fun decodeSplits(text: String): List<SplitLine> = runCatching { splitJson.decodeFromString(splitSer, text) }.getOrDefault(emptyList())
internal fun encodeSplits(lines: List<SplitLine>): String = splitJson.encodeToString(splitSer, lines)

internal fun FinAccountEntity.toModel() = Account(
    id, name, enumOr(type, AccountType.OTHER), currency, openingMinor, icon, color, sortOrder, archived, createdAt,
)

private fun AccountDraft.toEntity(id: String, order: Int, createdAt: Long, old: FinAccountEntity?) = FinAccountEntity(
    id = id, name = name.trim(), type = type.name, currency = currency, openingMinor = openingMinor, icon = icon, color = color,
    sortOrder = order, archived = old?.archived ?: false, createdAt = createdAt, updatedAt = createdAt,
)

internal fun FinCategoryEntity.toModel() = Category(
    id, name, enumOr(kind, CategoryKind.EXPENSE), parentId, icon, color, sortOrder, archived,
)

private fun CategoryDraft.toEntity(id: String, order: Int, createdAt: Long, old: FinCategoryEntity?) = FinCategoryEntity(
    id = id, name = name.trim(), kind = kind.name, parentId = parentId, icon = icon, color = color,
    sortOrder = order, archived = old?.archived ?: false, createdAt = createdAt, updatedAt = createdAt,
)

internal fun FinBudgetEntity.toModel() = Budget(id, categoryId, YearMonth.parse(month), amountMinor, currency, createdAt)

internal fun FinTransactionEntity.toModel() = Transaction(
    id = id, type = enumOr(type, TxType.EXPENSE), accountId = accountId, toAccountId = toAccountId, categoryId = categoryId,
    amountMinor = amountMinor, currency = currency, accountAmountMinor = accountAmountMinor, toAmountMinor = toAmountMinor,
    splits = decodeSplits(splits), note = note, tagIds = JsonLists.decode(tagIds), date = LocalDate.parse(date),
    occurredAt = occurredAt, createdAt = createdAt,
)

internal fun Transaction.toEntity(createdAt: Long, updatedAt: Long) = FinTransactionEntity(
    id = id, type = type.name, accountId = accountId, toAccountId = toAccountId, categoryId = categoryId,
    amountMinor = amountMinor, currency = currency, accountAmountMinor = accountAmountMinor, toAmountMinor = toAmountMinor,
    splits = encodeSplits(splits), note = note.trim(), tagIds = JsonLists.encode(tagIds), date = date.toString(),
    occurredAt = occurredAt, createdAt = createdAt, updatedAt = updatedAt,
)

internal fun FinGoalEntity.toModel() = SavingsGoal(
    id, name, accountId, categoryId, targetMinor, currency, createdAt, LocalDate.parse(createdDay), archived,
)
