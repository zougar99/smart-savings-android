package com.smartsavings.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartsavings.app.AppContainer
import com.smartsavings.app.data.CategoryBudgetEntity
import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.IncomeSourceEntity
import com.smartsavings.app.data.RecurringExpenseEntity
import com.smartsavings.app.data.SmartSavingsRepository
import com.smartsavings.app.sync.DriveFile
import com.smartsavings.app.sync.SecureStore
import com.smartsavings.app.sync.SyncOutcome
import com.smartsavings.app.sync.SheetsService
import com.smartsavings.app.sync.SheetsSync
import com.smartsavings.app.sync.SyncWorker
import com.smartsavings.app.util.DebtMath
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.InsightEngine
import com.smartsavings.app.util.CashflowForecast
import com.smartsavings.app.util.SmsParser
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SmartSavingsViewModel(
    private val repo: SmartSavingsRepository,
    private val container: AppContainer? = null
) : ViewModel() {
    val expenses = repo.observeExpenses().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val income = repo.observeIncome().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val budgets = repo.observeBudgets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recurring = repo.observeRecurring().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val debts = repo.observeDebts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val debtSummary = debts.map { DebtMath.summarize(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtMath.DebtSummary())
    val settings = repo.observeSettings().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val syncState = repo.observeSyncState().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val dashboard = repo.observeDashboard().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.smartsavings.app.data.DashboardSummary())
    val insights = combine(dashboard, debts, expenses) { summary, debtList, expenseList ->
        InsightEngine.generate(summary, DebtMath.summarize(debtList), debtList, expenseList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val forecast = combine(repo.observeExpenses(), repo.observeRecurring()) { expenses, recurring ->
        CashflowForecast.totalForecastExpense(now = System.currentTimeMillis(), expenses = expenses, recurring = recurring)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    fun addExpense(amount: Double, category: String, note: String, source: String = "manual", date: Long = System.currentTimeMillis()) =
        viewModelScope.launch { repo.addExpense(amount, category, note, source, date) }

    fun deleteExpense(expense: ExpenseEntity) = viewModelScope.launch { repo.deleteExpense(expense) }

    fun addIncome(name: String, amount: Double, frequency: String) = viewModelScope.launch {
        repo.upsertIncomeSource(IncomeSourceEntity(name = name, amount = amount, frequency = frequency))
    }
    fun deleteIncome(source: IncomeSourceEntity) = viewModelScope.launch { repo.deleteIncomeSource(source) }

    fun setBudget(category: String, limit: Double) = viewModelScope.launch { repo.setBudget(category, limit) }
    fun deleteBudget(budget: CategoryBudgetEntity) = viewModelScope.launch { repo.deleteBudget(budget) }

    fun setSavingsGoal(goal: Double) = viewModelScope.launch { repo.setSavingsGoal(goal) }
    fun addToSavings(amount: Double) = viewModelScope.launch { repo.addToSavings(amount) }

    fun addRecurring(name: String, amount: Double, category: String, frequency: String) = viewModelScope.launch {
        repo.upsertRecurring(
            RecurringExpenseEntity(
                name = name, amount = amount, category = category,
                frequency = frequency, startDate = System.currentTimeMillis()
            )
        )
    }
    fun deleteRecurring(item: RecurringExpenseEntity) = viewModelScope.launch { repo.deleteRecurring(item) }

    // Loans & credits ---------------------------------------------------
    fun saveDebt(
        existing: DebtEntity?,
        person: String,
        amount: Double,
        type: String,
        dueDate: Long?,
        note: String,
        interestRate: Double = 0.0,
        reminderEnabled: Boolean = true
    ) = viewModelScope.launch {
        val base = existing?.copy(
            person = person.trim(),
            amount = amount,
            type = type,
            dueDate = dueDate,
            note = note.trim(),
            interestRate = interestRate.coerceAtLeast(0.0),
            reminderEnabled = reminderEnabled,
            updatedAt = System.currentTimeMillis()
        ) ?: DebtEntity(
            person = person.trim(),
            amount = amount,
            type = type,
            dueDate = dueDate,
            note = note.trim(),
            interestRate = interestRate.coerceAtLeast(0.0),
            reminderEnabled = reminderEnabled
        )
        repo.upsertDebt(base)
    }

    fun addDebtPayment(debt: DebtEntity, payment: Double) = viewModelScope.launch {
        if (payment <= 0.0) return@launch
        val newPaid = (debt.paidAmount + payment).coerceAtMost(debt.amount)
        repo.upsertDebt(
            debt.copy(
                paidAmount = newPaid,
                settled = newPaid >= debt.amount,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun settleDebt(debt: DebtEntity) = viewModelScope.launch {
        repo.upsertDebt(
            debt.copy(
                paidAmount = debt.amount,
                settled = true,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun reopenDebt(debt: DebtEntity) = viewModelScope.launch {
        repo.upsertDebt(debt.copy(settled = false, updatedAt = System.currentTimeMillis()))
    }

    fun deleteDebt(debt: DebtEntity) = viewModelScope.launch { repo.deleteDebt(debt) }

    fun updateAppearance(value: String) = viewModelScope.launch { repo.updateSettings { it.copy(appearance = value) } }
    fun toggleReminders(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(dailyReminderEnabled = enabled) } }
    fun toggleBudgetAlerts(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(budgetAlertsEnabled = enabled) } }
    fun toggleSms(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(smsAnalysisEnabled = enabled) } }
    fun toggleSmsAuto(enabled: Boolean) = viewModelScope.launch {
        repo.updateSettings {
            it.copy(smsAutoImport = enabled, smsAnalysisEnabled = if (enabled) true else it.smsAnalysisEnabled)
        }
    }
    fun toggleVoice(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(voiceInputEnabled = enabled) } }
    fun toggleGamification(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(gamificationEnabled = enabled) } }
    fun toggleBiometric(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(biometricLock = enabled) } }
    fun toggleRoundUp(enabled: Boolean) = viewModelScope.launch { repo.updateSettings { it.copy(roundUpSavings = enabled) } }

    fun suggestCategory(text: String): String = ExpenseCategorizer.suggest(text)
    fun parseSms(text: String): SmsParser.Result = SmsParser.parse(text)

    fun exportJson(onReady: (String) -> Unit) = viewModelScope.launch { onReady(repo.exportJson()) }
    fun importJson(raw: String) = viewModelScope.launch { runCatching { repo.importJson(raw) } }

    // Google Drive sync ------------------------------------------------
    fun setAutoSync(enabled: Boolean) = viewModelScope.launch {
        repo.updateSyncState { it.copy(autoSync = enabled) }
        container?.let { c ->
            if (enabled) SyncWorker.schedule(c.context) else SyncWorker.cancel(c.context)
        }
    }

    fun setEncryptBackups(enabled: Boolean) = viewModelScope.launch {
        repo.updateSyncState { it.copy(encryptBackups = enabled) }
    }

    fun saveBackupPassphrase(passphrase: String) = viewModelScope.launch {
        container?.let { SecureStore.savePassphrase(it.context, passphrase) }
        repo.updateSyncState { it.copy(encryptBackups = true) }
    }

    fun clearBackupPassphrase() = viewModelScope.launch {
        container?.let { SecureStore.clearPassphrase(it.context) }
        repo.updateSyncState { it.copy(encryptBackups = false) }
    }

    fun hasBackupPassphrase(): Boolean =
        container?.let { SecureStore.passphrase(it.context) } != null

    suspend fun syncNow(token: String): Result<SyncOutcome> = runCatching {
        requireNotNull(container) { "Synchronisation indisponible" }.syncEngine.sync(token)
    }

    private val sheetsService = SheetsService()

    suspend fun syncToSheets(
        token: String,
        spreadsheetId: String = SheetsSync.DEFAULT_SPREADSHEET_ID,
        range: String = SheetsSync.DEFAULT_SHEET_NAME + "!A1"
    ): Result<Unit> = runCatching {
        val header = listOf("Date", "Category", "Note", "Amount", "Source")
        val rows = expenses.value.map { e ->
            listOf(
                java.time.Instant.ofEpochMilli(e.date).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(),
                e.category,
                e.note,
                String.format(java.util.Locale.US, "%.2f", e.amount),
                e.source
            )
        }
        sheetsService.appendRows(token, spreadsheetId, range, listOf(header) + rows)
        Unit
    }

    suspend fun driveHistory(token: String): Result<List<DriveFile>> = runCatching {
        requireNotNull(container) { "Synchronisation indisponible" }.syncEngine.listHistory(token)
    }

    suspend fun restoreFromDrive(token: String, file: DriveFile): Result<SyncOutcome> = runCatching {
        requireNotNull(container) { "Synchronisation indisponible" }.syncEngine.restore(token, file)
    }

    fun recordSyncError(message: String) = viewModelScope.launch {
        repo.updateSyncState { it.copy(lastError = message) }
    }

    fun setCurrency(code: String) = viewModelScope.launch { repo.updateSettings { it.copy(currency = code) } }

    companion object {
        fun factory(repo: SmartSavingsRepository, container: AppContainer? = null): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SmartSavingsViewModel(repo, container) as T
            }
    }
}
