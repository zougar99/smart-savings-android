package com.smartsavings.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartsavings.app.AppContainer
import com.smartsavings.app.data.CategoryBudgetEntity
import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.IncomeSourceEntity
import com.smartsavings.app.data.PurchaseGoalEntity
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
import com.smartsavings.app.util.FinanceTools
import com.smartsavings.app.util.HealthScore
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SmsParser
import com.smartsavings.app.update.GitHubReleaseInfo
import com.smartsavings.app.update.GitHubUpdateChecker
import com.smartsavings.app.update.UpdateCheckResult
import com.smartsavings.app.update.UpdateInstaller
import com.smartsavings.app.update.UpdateNotifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val purchaseGoals = repo.observePurchaseGoals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = repo.observeSettings().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val syncState = repo.observeSyncState().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()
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

    // Purchase goals -----------------------------------------------
    fun savePurchaseGoal(
        existing: PurchaseGoalEntity?,
        name: String,
        targetAmount: Double,
        savedAmount: Double,
        targetDate: Long?,
        note: String,
        productUrl: String
    ) = viewModelScope.launch {
        val cleanName = name.trim()
        if (cleanName.isBlank() || targetAmount <= 0.0) return@launch
        val goal = existing?.copy(
            name = cleanName,
            targetAmount = targetAmount,
            savedAmount = savedAmount.coerceIn(0.0, targetAmount),
            targetDate = targetDate,
            note = note.trim(),
            productUrl = productUrl.trim(),
            purchased = savedAmount >= targetAmount || existing.purchased,
            updatedAt = System.currentTimeMillis()
        ) ?: PurchaseGoalEntity(
            name = cleanName,
            targetAmount = targetAmount,
            savedAmount = savedAmount.coerceIn(0.0, targetAmount),
            targetDate = targetDate,
            note = note.trim(),
            productUrl = productUrl.trim(),
            purchased = savedAmount >= targetAmount
        )
        repo.upsertPurchaseGoal(goal)
    }

    fun addPurchaseGoalSaving(goal: PurchaseGoalEntity, amount: Double) = viewModelScope.launch {
        if (amount <= 0.0) return@launch
        val newSaved = (goal.savedAmount + amount).coerceAtMost(goal.targetAmount)
        repo.upsertPurchaseGoal(goal.copy(savedAmount = newSaved, purchased = newSaved >= goal.targetAmount, updatedAt = System.currentTimeMillis()))
    }

    fun setPurchaseGoalPurchased(goal: PurchaseGoalEntity, purchased: Boolean) = viewModelScope.launch {
        repo.upsertPurchaseGoal(
            goal.copy(
                purchased = purchased,
                savedAmount = if (purchased) goal.targetAmount else goal.savedAmount,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun deletePurchaseGoal(goal: PurchaseGoalEntity) = viewModelScope.launch { repo.deletePurchaseGoal(goal) }

    // GitHub update ------------------------------------------------
    fun checkForUpdate(manual: Boolean = false) = viewModelScope.launch {
        val ctx = container?.context ?: return@launch
        _updateState.value = UpdateUiState.Checking
        repo.updateSettings { it.copy(lastUpdateCheckAt = System.currentTimeMillis()) }
        when (val result = GitHubUpdateChecker.check(ctx)) {
            is UpdateCheckResult.UpToDate -> _updateState.value = UpdateUiState.UpToDate(result.currentVersion)
            is UpdateCheckResult.Error -> _updateState.value = UpdateUiState.Error(result.message)
            is UpdateCheckResult.UpdateAvailable -> {
                val dismissed = settings.value?.dismissedUpdateVersion
                if (!manual && dismissed == result.release.versionName) {
                    _updateState.value = UpdateUiState.UpToDate(GitHubUpdateChecker.currentVersionName(ctx))
                } else {
                    _updateState.value = UpdateUiState.Available(result.release)
                    UpdateNotifications.notifyAvailable(ctx, result.release)
                }
            }
        }
    }

    fun downloadUpdate(release: GitHubReleaseInfo): Boolean {
        val ctx = container?.context ?: return false
        return UpdateInstaller.startDownload(ctx, release) != null
    }

    fun dismissUpdate(version: String) = viewModelScope.launch {
        repo.updateSettings { it.copy(dismissedUpdateVersion = version) }
        val ctx = container?.context ?: return@launch
        _updateState.value = UpdateUiState.UpToDate(GitHubUpdateChecker.currentVersionName(ctx))
    }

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

    suspend fun testDriveConnection(token: String): Result<String> = runCatching {
        requireNotNull(container) { "Synchronisation indisponible" }.syncEngine.testConnection(token)
    }

    suspend fun recreateDriveBackup(token: String): Result<SyncOutcome> = runCatching {
        requireNotNull(container) { "Synchronisation indisponible" }.syncEngine.recreateBackup(token)
    }

    suspend fun restoreFromDrive(token: String, file: DriveFile): Result<SyncOutcome> = runCatching {
        requireNotNull(container) { "Synchronisation indisponible" }.syncEngine.restore(token, file)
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
            listOf("safe", "combien", "depens", "dépenser", "aujourd", "jour").any { q.contains(it) } ->
                "Safe-to-spend: ${MoneyFormatter.format(safe.daily, currency)}/jour, ${MoneyFormatter.format(safe.remainingThisMonth, currency)} restants ce mois (${safe.daysLeft} jours)."
            listOf("net", "patrimoine", "worth").any { q.contains(it) } ->
                "Net worth: ${MoneyFormatter.format(nw.total, currency)} (épargne ${MoneyFormatter.format(nw.savings, currency)} + on me doit ${MoneyFormatter.format(nw.owedToMe, currency)} - je dois ${MoneyFormatter.format(nw.iOwe, currency)})."
            listOf("urgence", "emergency", "fonds").any { q.contains(it) } ->
                "Fonds d'urgence: ${String.format("%.1f", ef.monthsCovered)} mois couverts / cible ${ef.targetMonths} mois. Manque ${MoneyFormatter.format(ef.gap, currency)}."
            listOf("objectif", "goal", "eparg", "éparg").any { q.contains(it) } ->
                if (plan.monthsToGoal == Int.MAX_VALUE) "Objectif: augmentez vos revenus ou réduisez les dépenses pour atteindre l'objectif."
                else "Objectif: ${MoneyFormatter.format(plan.monthlyNeeded, currency)}/mois pendant ~${plan.monthsToGoal} mois."
            listOf("abonnement", "subscription").any { q.contains(it) } ->
                subscriptions.value.takeIf { it.isNotEmpty() }?.joinToString("; ") { "${it.name} ~${MoneyFormatter.format(it.amount, currency)} (${it.count}x)" }
                    ?: "Aucun abonnement récurrent détecté."
            listOf("score", "santé", "health").any { q.contains(it) } ->
                "Score santé: ${d.healthScore}/100 (${HealthScore.label(d.healthScore)})."
            else ->
                "Je peux répondre sur: safe-to-spend, net worth, fonds d'urgence, objectif, abonnements, score santé."
        }
    }

    fun exportCsv(onReady: (String) -> Unit) = viewModelScope.launch { onReady(repo.exportCsv()) }

    fun importCsv(raw: String) = viewModelScope.launch {
        runCatching {
            val lines = raw.lineSequence().filter { it.isNotBlank() }.toList()
            if (lines.isEmpty()) return@launch
            val body = if (lines.first().lowercase().contains("date") && lines.first().lowercase().contains("amount")) lines.drop(1) else lines
            for (line in body) {
                val cols = parseCsvLine(line)
                if (cols.size < 4) continue
                val date = runCatching { java.time.LocalDate.parse(cols[0].trim()).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrElse { System.currentTimeMillis() }
                val category = cols.getOrNull(1)?.trim().orEmpty().ifBlank { "Other" }
                val note = cols.getOrNull(2)?.trim().orEmpty()
                val amount = cols.getOrNull(3)?.replace(',', '.')?.toDoubleOrNull() ?: continue
                val source = cols.getOrNull(5)?.trim().orEmpty().ifBlank { "import" }
                if (amount > 0) repo.addExpense(amount, category, note, source, date)
            }
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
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

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class Available(val release: GitHubReleaseInfo) : UpdateUiState()
    data class UpToDate(val currentVersion: String) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}
