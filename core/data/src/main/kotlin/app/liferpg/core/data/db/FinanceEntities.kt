package app.liferpg.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.liferpg.core.data.common.SyncFields
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * Phase 3 tables (Finance). Money is always an integer number of minor units (kopiyky / cents).
 * Same conventions as Phase 2: UUID v7 ids, sync fields, soft delete, enums by name, small lists
 * as JSON columns.
 */

@Serializable
@Entity(tableName = "fin_accounts", indices = [Index("deletedAt")])
data class FinAccountEntity(
    @PrimaryKey override val id: String,
    val name: String,
    /** CASH | CARD | SAVINGS | CRYPTO | OTHER */
    val type: String,
    /** ISO code, e.g. "UAH". */
    val currency: String,
    val openingMinor: Long = 0,
    val icon: String,
    val color: String,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "fin_categories", indices = [Index("kind"), Index("parentId"), Index("deletedAt")])
data class FinCategoryEntity(
    @PrimaryKey override val id: String,
    val name: String,
    /** EXPENSE | INCOME */
    val kind: String,
    val parentId: String? = null,
    val icon: String,
    val color: String,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

/** Monthly budget of a category from [month] on (`yyyy-MM`); null amount = budget removed from that month. */
@Serializable
@Entity(tableName = "fin_budgets", indices = [Index("categoryId"), Index("deletedAt")])
data class FinBudgetEntity(
    @PrimaryKey override val id: String,
    val categoryId: String,
    val month: String,
    val amountMinor: Long?,
    val currency: String,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "fin_transactions", indices = [Index("date"), Index("accountId"), Index("toAccountId"), Index("categoryId"), Index("deletedAt")])
data class FinTransactionEntity(
    @PrimaryKey override val id: String,
    /** EXPENSE | INCOME | TRANSFER | ADJUSTMENT */
    val type: String,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    val amountMinor: Long,
    val currency: String,
    val accountAmountMinor: Long,
    val toAmountMinor: Long? = null,
    /** JSON array of {categoryId, amountMinor}. */
    val splits: String = "[]",
    val note: String = "",
    /** JSON array of tag ids. */
    val tagIds: String = "[]",
    /** Local date `yyyy-MM-dd` the money moved (user-chosen). */
    val date: String,
    val occurredAt: Long,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Serializable
@Entity(tableName = "fin_goals", indices = [Index("deletedAt")])
data class FinGoalEntity(
    @PrimaryKey override val id: String,
    val name: String,
    val accountId: String? = null,
    val categoryId: String? = null,
    val targetMinor: Long,
    val currency: String,
    /** Game day the goal was set (`yyyy-MM-dd`). */
    val createdDay: String,
    val archived: Boolean = false,
    override val createdAt: Long,
    override val updatedAt: Long,
    override val deletedAt: Long? = null,
) : SyncFields

@Dao
interface FinanceDao {
    @Query("SELECT * FROM fin_accounts WHERE deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeAccounts(): Flow<List<FinAccountEntity>>

    @Query("SELECT * FROM fin_categories WHERE deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeCategories(): Flow<List<FinCategoryEntity>>

    @Query("SELECT * FROM fin_budgets WHERE deletedAt IS NULL")
    fun observeBudgets(): Flow<List<FinBudgetEntity>>

    @Query("SELECT * FROM fin_transactions WHERE deletedAt IS NULL")
    fun observeTransactions(): Flow<List<FinTransactionEntity>>

    @Query("SELECT * FROM fin_goals WHERE deletedAt IS NULL ORDER BY createdAt")
    fun observeGoals(): Flow<List<FinGoalEntity>>

    @Query("SELECT * FROM fin_accounts WHERE deletedAt IS NULL") suspend fun accounts(): List<FinAccountEntity>
    @Query("SELECT * FROM fin_categories WHERE deletedAt IS NULL") suspend fun categories(): List<FinCategoryEntity>
    @Query("SELECT * FROM fin_budgets WHERE deletedAt IS NULL") suspend fun budgets(): List<FinBudgetEntity>
    @Query("SELECT * FROM fin_transactions WHERE deletedAt IS NULL") suspend fun transactions(): List<FinTransactionEntity>
    @Query("SELECT * FROM fin_goals WHERE deletedAt IS NULL") suspend fun goals(): List<FinGoalEntity>

    @Query("SELECT * FROM fin_accounts WHERE id = :id") suspend fun account(id: String): FinAccountEntity?
    @Query("SELECT * FROM fin_categories WHERE id = :id") suspend fun category(id: String): FinCategoryEntity?
    @Query("SELECT * FROM fin_transactions WHERE id = :id") suspend fun transaction(id: String): FinTransactionEntity?
    @Query("SELECT * FROM fin_goals WHERE id = :id") suspend fun goal(id: String): FinGoalEntity?

    @Query("SELECT COUNT(*) FROM fin_transactions WHERE deletedAt IS NULL AND (accountId = :accountId OR toAccountId = :accountId)")
    suspend fun countForAccount(accountId: String): Int

    @Query("SELECT COUNT(*) FROM fin_accounts") suspend fun accountRowCount(): Int
    @Query("SELECT COUNT(*) FROM fin_categories") suspend fun categoryRowCount(): Int

    @Upsert suspend fun upsertAccount(e: FinAccountEntity)
    @Upsert suspend fun upsertCategory(e: FinCategoryEntity)
    @Upsert suspend fun upsertCategories(e: List<FinCategoryEntity>)
    @Upsert suspend fun upsertBudget(e: FinBudgetEntity)
    @Upsert suspend fun upsertTransaction(e: FinTransactionEntity)
    @Upsert suspend fun upsertTransactions(e: List<FinTransactionEntity>)
    @Upsert suspend fun upsertGoal(e: FinGoalEntity)

    @Query("SELECT * FROM fin_accounts") suspend fun allAccountsIncludingDeleted(): List<FinAccountEntity>
    @Query("SELECT * FROM fin_categories") suspend fun allCategoriesIncludingDeleted(): List<FinCategoryEntity>
    @Query("SELECT * FROM fin_budgets") suspend fun allBudgetsIncludingDeleted(): List<FinBudgetEntity>
    @Query("SELECT * FROM fin_transactions") suspend fun allTransactionsIncludingDeleted(): List<FinTransactionEntity>
    @Query("SELECT * FROM fin_goals") suspend fun allGoalsIncludingDeleted(): List<FinGoalEntity>

    @Upsert suspend fun upsertAccounts(e: List<FinAccountEntity>)
    @Upsert suspend fun upsertBudgets(e: List<FinBudgetEntity>)
    @Upsert suspend fun upsertGoals(e: List<FinGoalEntity>)

    @Query("DELETE FROM fin_accounts") suspend fun clearAccounts()
    @Query("DELETE FROM fin_categories") suspend fun clearCategories()
    @Query("DELETE FROM fin_budgets") suspend fun clearBudgets()
    @Query("DELETE FROM fin_transactions") suspend fun clearTransactions()
    @Query("DELETE FROM fin_goals") suspend fun clearGoals()

    @Transaction
    suspend fun replaceAll(
        accounts: List<FinAccountEntity>,
        categories: List<FinCategoryEntity>,
        budgets: List<FinBudgetEntity>,
        transactions: List<FinTransactionEntity>,
        goals: List<FinGoalEntity>,
    ) {
        clearAccounts(); clearCategories(); clearBudgets(); clearTransactions(); clearGoals()
        upsertAccounts(accounts); upsertCategories(categories); upsertBudgets(budgets)
        transactions.chunked(500).forEach { upsertTransactions(it) }
        upsertGoals(goals)
    }
}
