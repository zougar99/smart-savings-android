package com.smartsavings.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SmartSavingsDao {

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY date DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE date >= :start AND date < :end ORDER BY date DESC")
    fun observeExpensesBetween(start: Long, end: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun expenseById(id: Long): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE date >= :start AND date < :end ORDER BY date DESC")
    suspend fun expensesInRange(start: Long, end: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses ORDER BY date DESC")
    suspend fun expensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    // Income
    @Query("SELECT * FROM income_sources ORDER BY id DESC")
    fun observeIncomeSources(): Flow<List<IncomeSourceEntity>>

    @Query("SELECT * FROM income_sources ORDER BY id DESC")
    suspend fun incomeOnce(): List<IncomeSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSource(source: IncomeSourceEntity): Long

    @Delete
    suspend fun deleteIncomeSource(source: IncomeSourceEntity)

    // Budgets
    @Query("SELECT * FROM budgets ORDER BY category ASC")
    fun observeBudgets(): Flow<List<CategoryBudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY category ASC")
    suspend fun budgetsOnce(): List<CategoryBudgetEntity>

    @Query("SELECT * FROM budgets WHERE category = :category LIMIT 1")
    suspend fun budgetFor(category: String): CategoryBudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: CategoryBudgetEntity): Long

    @Delete
    suspend fun deleteBudget(budget: CategoryBudgetEntity)

    // Recurring expenses
    @Query("SELECT * FROM recurring_expenses ORDER BY id DESC")
    fun observeRecurringExpenses(): Flow<List<RecurringExpenseEntity>>

    @Query("SELECT * FROM recurring_expenses ORDER BY id DESC")
    suspend fun recurringOnce(): List<RecurringExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringExpense(item: RecurringExpenseEntity): Long

    @Delete
    suspend fun deleteRecurringExpense(item: RecurringExpenseEntity)

    // Debts / credits
    @Query("SELECT * FROM debts ORDER BY settled ASC, dueDate ASC, id DESC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY id DESC")
    suspend fun debtsOnce(): List<DebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(debt: DebtEntity): Long

    @Delete
    suspend fun deleteDebt(debt: DebtEntity)

    // Sync state
    @Query("SELECT * FROM sync_state WHERE id = 1")
    fun observeSyncState(): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE id = 1")
    suspend fun syncStateOnce(): SyncStateEntity?

    @Upsert
    suspend fun upsertSyncState(state: SyncStateEntity)

    // Processed SMS hashes (auto-import de-duplication)
    @Query("SELECT 1 FROM processed_sms WHERE hash = :hash LIMIT 1")
    suspend fun isSmsProcessed(hash: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSmsProcessed(entry: ProcessedSmsEntity)

    @Query("DELETE FROM processed_sms WHERE date < :before")
    suspend fun pruneProcessedSms(before: Long)

    // Round-up savings ledger
    @Query("SELECT * FROM round_ups ORDER BY date DESC")
    fun observeRoundUps(): Flow<List<RoundUpEntity>>

    @Query("SELECT * FROM round_ups")
    suspend fun roundUpsOnce(): List<RoundUpEntity>

    @Query("SELECT * FROM round_ups WHERE expenseId = :expenseId LIMIT 1")
    suspend fun roundUpForExpense(expenseId: Long): RoundUpEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoundUp(entry: RoundUpEntity): Long

    @Delete
    suspend fun deleteRoundUp(entry: RoundUpEntity)

    // Named savings goals
    @Query("SELECT * FROM savings_goals ORDER BY deadline ASC, id DESC")
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY id ASC")
    suspend fun savingsGoalsOnce(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity): Long

    @Delete
    suspend fun deleteSavingsGoal(goal: SavingsGoalEntity)

    // Clear (used by JSON import / restore)
    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM income_sources")
    suspend fun clearIncomeSources()

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM recurring_expenses")
    suspend fun clearRecurringExpenses()

    @Query("DELETE FROM debts")
    suspend fun clearDebts()

    @Query("DELETE FROM round_ups")
    suspend fun clearRoundUps()

    @Query("DELETE FROM savings_goals")
    suspend fun clearSavingsGoals()

    // Settings
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun settingsOnce(): AppSettingsEntity?

    @Upsert
    suspend fun upsertSettings(settings: AppSettingsEntity)
}
