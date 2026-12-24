package com.smartsavings.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartsavings.app.AppContainer
import com.smartsavings.app.data.CategoryBudgetEntity
import com.smartsavings.app.data.DeletedExpense
import com.smartsavings.app.data.SavingsGoalEntity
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
import com.smartsavings.app.R
import com.smartsavings.app.util.AppStrings
import com.smartsavings.app.util.CsvImporter
import com.smartsavings.app.util.FinanceTools
import com.smartsavings.app.util.HealthScore
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SmsParser
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val roundUps = repo.observeRoundUps().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val savingsGoals = repo.observeSavingsGoals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val goalAllocated = savingsGoals.map { goals -> goals.sumOf { it.currentAmount } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    var lastDeleted by mutableStateOf<DeletedExpense?>(null)
        private set
    private var lastImportedIds: List<Long> = emptyList()
    val syncState = repo.observeSyncState().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val dashboard = repo.observeDashboard().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.smartsavings.app.data.DashboardSummary())
    val insights = combine(dashboard, debts, expenses) { summary, debtList, expenseList ->
        InsightEngine.generate(summary, DebtMath.summarize(debtList), debtList, expenseList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val forecast = combine(repo.observeExpenses(), repo.observeRecurring()) { expenses, recurring ->
        CashflowForecast.totalForecastExpense(now = System.currentTimeMillis(), expenses = expenses, recurring = recurring)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    val safeToSpend = dashboard.map { d ->
        FinanceTools.safeToSpend(d.monthIncome, d.monthExpenses)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceTools.SafeToSpend(0.0, 0.0, 30))

    val emergencyFund = dashboard.map { d ->
        FinanceTools.emergencyFund(d.savingsCurrent, d.monthExpenses)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceTools.EmergencyFund(0.0, 6, 0.0, 0.0))

    val netWorth = combine(settings, debts) { s, debtList ->
        FinanceTools.netWorth(s?.savingsCurrent ?: 0.0, debtList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceTools.NetWorth(0.0, 0.0, 0.0, 0.0))

    val goalPlan = dashboard.map { d ->
        FinanceTools.goalPlan(d.savingsCurrent, d.savingsGoal, d.monthIncome, d.monthExpenses)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceTools.GoalPlan(0.0, 0, false))

    val spendingPersona = dashboard.map { d -> FinanceTools.spendingPersona(d.categorySpending) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Nouveau")

    val subscriptions = expenses.map { FinanceTools.detectSubscriptions(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rollovers = combine(expenses, budgets) { exp, bud -> FinanceTools.budgetRollovers(exp, bud) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addExpense(amount: Double, category: String, note: String, source: String = "manual", date: Long = System.currentTimeMillis()) =
        viewModelScope.launch { repo.addExpense(amount, category, note, source, date) }

    fun updateExpense(
        original: ExpenseEntity,
        amount: Double,
        category: String,
        note: String,
        date: Long = original.date,
        onResult: (Boolean) -> Unit = {}
    ) = viewModelScope.launch {
        onResult(repo.updateExpense(original, amount, category, note, date))
    }

    fun deleteExpense(expense: ExpenseEntity, onDeleted: (DeletedExpense?) -> Unit = {}) = viewModelScope.launch {
        val deleted = repo.deleteExpense(expense)
        lastDeleted = deleted
        onDeleted(deleted)
    }

    fun undoDelete() = viewModelScope.launch {
        lastDeleted?.let { repo.restoreExpense(it) }
        lastDeleted = null
    }

    fun addIncome(name: String, amount: Double, frequency: String) = viewModelScope.launch {
        repo.upsertIncomeSource(IncomeSourceEntity(name = name, amount = amount, frequency = frequency))
    }
    fun deleteIncome(source: IncomeSourceEntity) = viewModelScope.launch { repo.deleteIncomeSource(source) }

    fun setBudget(category: String, limit: Double) = viewModelScope.launch { repo.setBudget(category, limit) }
    fun applyBudgetPlan(limits: Map<String, Double>) = viewModelScope.launch {
        limits.forEach { (category, limit) -> repo.setBudget(category, limit) }
    }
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

    fun splitBill(total: Double, people: List<String>, type: String = "owed_to_me", note: String = "Split bill") = viewModelScope.launch {
        val clean = people.map { it.trim() }.filter { it.isNotBlank() }
        if (total <= 0.0 || clean.isEmpty()) return@launch
        val share = total / clean.size
        clean.forEach { person ->
            repo.upsertDebt(DebtEntity(person = person, amount = share, type = type, note = note))
        }
    }

    fun updateAppearance(value: String) = viewModelScope.launch { repo.updateSettings { it.copy(appearance = value) } }
    fun toggleReminders(enabled: Boolean) = viewModelScope.launch {
        repo.updateSettings { it.copy(dailyReminderEnabled = enabled) }
        val ctx = container?.context ?: return@launch
        if (enabled) {
            val s = repo.observeSettings().first()
            com.smartsavings.app.notifications.ReminderWorker.schedule(ctx, s?.reminderHour ?: 20, s?.reminderMinute ?: 0)
        } else {
            com.smartsavings.app.notifications.ReminderWorker.cancel(ctx)
        }
    }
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
    fun toggleRoundUp(enabled: Boolean) = viewModelScope.launch { repo.setRoundUpSavings(enabled) }

    // Named savings goals ----------------------------------------------
    fun saveSavingsGoal(
        existing: SavingsGoalEntity?,
        name: String,
        target: Double,
        deadline: Long? = null,
        color: String = "#0B8F68"
    ) = viewModelScope.launch {
        if (name.isBlank() || target <= 0.0) return@launch
        repo.upsertSavingsGoal(
            (existing ?: SavingsGoalEntity(name = name, targetAmount = target)).copy(
                name = name.trim(), targetAmount = target, deadline = deadline, color = color
            )
        )
    }

    fun deleteSavingsGoal(goal: SavingsGoalEntity) = viewModelScope.launch { repo.deleteSavingsGoal(goal) }

    fun contributeToGoal(goal: SavingsGoalEntity, amount: Double, onResult: (Boolean) -> Unit = {}) =
        viewModelScope.launch { onResult(repo.contributeToGoal(goal, amount)) }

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
        requireNotNull(container) { AppStrings.get(R.string.sync_unavailable) }.syncEngine.sync(token)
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
        requireNotNull(container) { AppStrings.get(R.string.sync_unavailable) }.syncEngine.listHistory(token)
    }

    suspend fun testDriveConnection(token: String): Result<String> = runCatching {
        requireNotNull(container) { AppStrings.get(R.string.sync_unavailable) }.syncEngine.testConnection(token)
    }

    suspend fun recreateDriveBackup(token: String): Result<SyncOutcome> = runCatching {
        requireNotNull(container) { AppStrings.get(R.string.sync_unavailable) }.syncEngine.recreateBackup(token)
    }

    suspend fun restoreFromDrive(token: String, file: DriveFile): Result<SyncOutcome> = runCatching {
        requireNotNull(container) { AppStrings.get(R.string.sync_unavailable) }.syncEngine.restore(token, file)
    }

    fun recordSyncError(message: String) = viewModelScope.launch {
        repo.updateSyncState { it.copy(lastError = message) }
    }

    fun setCurrency(code: String) = viewModelScope.launch { repo.updateSettings { it.copy(currency = code) } }

    fun simulateSave(monthlySave: Double): Int {
        val d = dashboard.value
        return FinanceTools.scenarioSave(d.savingsCurrent, d.savingsGoal, monthlySave)
    }

    fun simulateExpense(extra: Double): Double {
        val d = dashboard.value
        return FinanceTools.scenarioExpense(d.monthIncome, d.monthExpenses, extra)
    }

    fun askFinance(question: String): String {
        val q = question.lowercase()
        val d = dashboard.value
        val currency = settings.value?.currency ?: "MAD"
        val safe = safeToSpend.value
        val nw = netWorth.value
        val ef = emergencyFund.value
        val plan = goalPlan.value
        return when {
            listOf("safe", "combien", "depens", "dépenser", "aujourd", "jour", "تقدر", "صرف").any { q.contains(it) } ->
                AppStrings.get(R.string.ask_safe, MoneyFormatter.format(safe.daily, currency),
                    MoneyFormatter.format(safe.remainingThisMonth, currency), safe.daysLeft)
            listOf("net", "patrimoine", "worth", "الثروة", "صافي").any { q.contains(it) } ->
                AppStrings.get(R.string.ask_net, MoneyFormatter.format(nw.total, currency),
                    MoneyFormatter.format(nw.savings, currency), MoneyFormatter.format(nw.owedToMe, currency),
                    MoneyFormatter.format(nw.iOwe, currency))
            listOf("urgence", "emergency", "fonds", "الطوارئ").any { q.contains(it) } ->
                AppStrings.get(R.string.ask_emergency, "%.1f".format(ef.monthsCovered), ef.targetMonths,
                    MoneyFormatter.format(ef.gap, currency))
            listOf("objectif", "goal", "eparg", "éparg", "الهدف", "ادخار").any { q.contains(it) } ->
                if (plan.monthsToGoal == Int.MAX_VALUE) AppStrings.get(R.string.ask_goal_reached)
                else AppStrings.get(R.string.ask_goal, MoneyFormatter.format(plan.monthlyNeeded, currency), plan.monthsToGoal)
            listOf("abonnement", "subscription", "اشتراك").any { q.contains(it) } ->
                subscriptions.value.takeIf { it.isNotEmpty() }?.joinToString("; ") {
                    AppStrings.get(R.string.ask_sub_item, it.name, MoneyFormatter.format(it.amount, currency), it.count)
                } ?: AppStrings.get(R.string.ask_subs_none)
            listOf("score", "santé", "health", "الصحة").any { q.contains(it) } ->
                AppStrings.get(R.string.ask_score, d.healthScore, HealthScore.label(d.healthScore))
            else -> AppStrings.get(R.string.ask_help)
        }
    }

    fun exportCsv(onReady: (String) -> Unit) = viewModelScope.launch { onReady(repo.exportCsv()) }

    /** Preview CSV rows with detected/mapped columns, deduplication and validation. */
    fun previewCsv(raw: String, mapping: CsvImporter.ColumnMapping? = null): CsvImporter.ImportPreview =
        CsvImporter.preview(raw, existing = expenses.value, mappingOverride = mapping)

    /** Imports only the previewed rows; returns the created ids so the import can be undone. */
    fun commitCsvImport(
        preview: CsvImporter.ImportPreview,
        onDone: (List<Long>) -> Unit = {}
    ) = viewModelScope.launch {
        val ids = preview.rows.map { row ->
            repo.addExpense(row.amount, row.category, row.note, row.source, row.date)
        }.filter { it > 0L }
        lastImportedIds = ids
        onDone(ids)
    }

    fun undoCsvImport(onDone: () -> Unit = {}) = viewModelScope.launch {
        lastImportedIds.forEach { repo.deleteExpenseById(it) }
        lastImportedIds = emptyList()
        onDone()
    }

    /** Backwards-compatible one-shot CSV import used by the legacy settings picker. */
    fun importCsv(raw: String, onDone: (Int) -> Unit = {}) {
        val preview = previewCsv(raw)
        if (!preview.ready) return onDone(0)
        commitCsvImport(preview) { onDone(it.size) }
    }

    companion object {
        fun factory(repo: SmartSavingsRepository, container: AppContainer? = null): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SmartSavingsViewModel(repo, container) as T
            }
    }
}
