package com.smartsavings.app.data

import android.content.Context
import androidx.room.withTransaction
import com.smartsavings.app.R
import com.smartsavings.app.notifications.NotificationHelper
import com.smartsavings.app.util.AppStrings
import com.smartsavings.app.util.BackupValidator
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.DebtMath
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.Gamification
import com.smartsavings.app.util.HealthScore
import com.smartsavings.app.util.Money
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.RecurringSchedule
import com.smartsavings.app.util.RoundUpLedger
import com.smartsavings.app.util.SalaryCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

data class DashboardSummary(
    val monthIncome: Double = 0.0,
    val monthExpenses: Double = 0.0,
    val balance: Double = 0.0,
    val savingsCurrent: Double = 0.0,
    val savingsGoal: Double = 0.0,
    val savingsProgress: Float = 0f,
    val categorySpending: Map<String, Double> = emptyMap(),
    val budgets: List<CategoryBudgetEntity> = emptyList(),
    val dailyAverage: Double = 0.0,
    /** Estimate of total spending by month end (not the ending account balance). */
    val projectedMonthSpending: Double = 0.0,
    val healthScore: Int = 0,
    val streak: Int = 0,
    val totalPoints: Int = 0,
    val recentExpenses: List<ExpenseEntity> = emptyList(),
    val allExpenseCount: Int = 0
)

/** Snapshot returned by [SmartSavingsRepository.deleteExpense] so the UI can offer undo. */
data class DeletedExpense(val expense: ExpenseEntity, val roundUp: RoundUpEntity?)

/** Metadata written at the top of every backup, used by the Drive sync engine. */
data class BackupMeta(
    val schemaVersion: Int,
    val revision: Long,
    val updatedAt: Long,
    val deviceId: String
)

class SmartSavingsRepository(
    private val dao: SmartSavingsDao,
    private val context: Context
) {
    fun observeExpenses(): Flow<List<ExpenseEntity>> = dao.observeExpenses()
    fun observeIncome(): Flow<List<IncomeSourceEntity>> = dao.observeIncomeSources()
    fun observeBudgets(): Flow<List<CategoryBudgetEntity>> = dao.observeBudgets()
    fun observeRecurring(): Flow<List<RecurringExpenseEntity>> = dao.observeRecurringExpenses()
    fun observeDebts(): Flow<List<DebtEntity>> = dao.observeDebts()
    fun observeSettings(): Flow<AppSettingsEntity?> = dao.observeSettings()
    fun observeSyncState(): Flow<SyncStateEntity?> = dao.observeSyncState()
    fun observeRoundUps(): Flow<List<RoundUpEntity>> = dao.observeRoundUps()
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>> = dao.observeSavingsGoals()

    fun observeDashboard(): Flow<DashboardSummary> = combine(
        dao.observeExpenses(),
        dao.observeIncomeSources(),
        dao.observeBudgets(),
        dao.observeSettings(),
        dao.observeDebts()
    ) { expenses, income, budgets, settings, debts ->

        val safeSettings = settings ?: AppSettingsEntity()
        val now = System.currentTimeMillis()
        val start = DateUtils.startOfMonth(now)
        val end = DateUtils.startOfNextMonth(now)
        val monthlyExpenses = expenses.filter { it.date in start until end }
        val spent = Money.sum(monthlyExpenses.map { it.amount })
        val monthlyIncome = SalaryCalculator.totalMonthly(income)
        val dayOfMonth = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).dayOfMonth
        val daysInMonth = Instant.ofEpochMilli(end - 1).atZone(ZoneId.systemDefault()).dayOfMonth
        val avg = Money.divide(spent, dayOfMonth.coerceAtLeast(1).toDouble())
        val goal = safeSettings.savingsGoal
        val progress = if (goal > 0) (safeSettings.savingsCurrent / goal).toFloat().coerceIn(0f, 1f) else 0f

        val debtSummary = DebtMath.summarize(debts)
        val health = HealthScore.compute(
            income = monthlyIncome,
            spent = spent,
            savingsCurrent = safeSettings.savingsCurrent,
            savingsGoal = goal,
            netPosition = debtSummary.net,
            owedToMe = debtSummary.owedToMe,
            iOwe = debtSummary.iOwe,
            budgets = budgets,
            categorySpending = monthlyExpenses.groupBy { it.category }.mapValues { (_, items) -> Money.sum(items.map { e -> e.amount }) },
            streak = safeSettings.streak
        )

        DashboardSummary(
            monthIncome = monthlyIncome,
            healthScore = health,
            monthExpenses = spent,
            balance = Money.subtract(monthlyIncome, spent),
            savingsCurrent = safeSettings.savingsCurrent,
            savingsGoal = goal,
            savingsProgress = progress,
            categorySpending = monthlyExpenses.groupBy { it.category }.mapValues { (_, items) -> Money.sum(items.map { e -> e.amount }) },
            budgets = budgets,
            dailyAverage = avg,
            projectedMonthSpending = Money.multiply(avg, daysInMonth.toDouble()),
            streak = safeSettings.streak,
            totalPoints = safeSettings.totalPoints,
            recentExpenses = expenses.take(8),
            allExpenseCount = expenses.size
        )
    }

    // ------------------------------------------------------------------
    // Sync state
    // ------------------------------------------------------------------

    suspend fun syncState(): SyncStateEntity = dao.syncStateOnce() ?: SyncStateEntity().also { dao.upsertSyncState(it) }

    suspend fun updateSyncState(transform: (SyncStateEntity) -> SyncStateEntity) {
        dao.upsertSyncState(transform(syncState()))
    }

    /** Called by every local mutation so AUTO sync knows a push is needed. */
    suspend fun markDirty() = updateSyncState { it.copy(dirty = true) }

    suspend fun settingsOnce(): AppSettingsEntity = dao.settingsOnce() ?: AppSettingsEntity().also { dao.upsertSettings(it) }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        dao.upsertSettings(transform(settingsOnce()))
        markDirty()
    }

    // ------------------------------------------------------------------
    // Expenses (with reversible round-up ledger)
    // ------------------------------------------------------------------

    suspend fun addExpense(
        amount: Double,
        category: String,
        note: String,
        source: String = "manual",
        date: Long = System.currentTimeMillis()
    ): Long {
        val safeAmount = Money.round(amount)
        if (safeAmount <= 0.0) return -1L
        val settings = settingsOnce()
        val newId = dao.insertExpense(
            ExpenseEntity(amount = safeAmount, category = category, date = date, note = note, source = source)
        )

        val today = DateUtils.dayStart(date)
        val newStreak = when {
            settings.lastExpenseDate == 0L -> 1
            DateUtils.dayStart(settings.lastExpenseDate) == today -> settings.streak
            DateUtils.daysBetween(settings.lastExpenseDate, date) == 1L -> settings.streak + 1
            else -> 1
        }
        val monthStart = DateUtils.startOfMonth(date)
        val monthEnd = DateUtils.startOfNextMonth(date)
        val monthExpenses = dao.expensesInRange(monthStart, monthEnd)
        val spentThisMonth = Money.sum(monthExpenses.map { it.amount })
        val limit = dao.budgetFor(category)?.monthlyLimit
        val underBudget = limit == null || spentThisMonth <= limit
        val progress = if (settings.savingsGoal > 0) (settings.savingsCurrent / settings.savingsGoal).toFloat().coerceIn(0f, 1f) else 0f
        val (points, badges) = Gamification.evaluate(
            settings.copy(streak = newStreak),
            expenseCount = monthExpenses.size + 1,
            savingsProgress = progress,
            underBudget = underBudget
        )

        val roundUp = RoundUpLedger.calculate(safeAmount, newId, date, settings.roundUpSavings)
        if (roundUp.entry != null) dao.upsertRoundUp(roundUp.entry)
        dao.upsertSettings(
            settings.copy(
                streak = newStreak,
                lastExpenseDate = date,
                totalPoints = points,
                unlockedBadges = badges,
                savingsCurrent = Money.add(settings.savingsCurrent, roundUp.savingsDelta)
            )
        )
        markDirty()

        if (settings.budgetAlertsEnabled && limit != null && spentThisMonth > limit && spentThisMonth - safeAmount <= limit) {
            NotificationHelper.show(
                context,
                2001,
                AppStrings.get(R.string.notif_budget_title),
                AppStrings.get(
                    R.string.notif_budget_msg,
                    category,
                    String.format(java.util.Locale.getDefault(), "%.2f", spentThisMonth),
                    String.format(java.util.Locale.getDefault(), "%.2f", limit),
                    settings.currency
                )
            )
        }
        return newId
    }

    /** Edits an expense and reverses/recalculates its linked round-up in one transaction. */
    suspend fun updateExpense(
        original: ExpenseEntity,
        amount: Double,
        category: String,
        note: String,
        date: Long = original.date
    ): Boolean {
        val safeAmount = Money.round(amount)
        if (safeAmount <= 0.0) return false
        return SmartSavingsDatabase.get(context).withTransaction {
            val current = dao.expenseById(original.id) ?: return@withTransaction false
            dao.updateExpense(current.copy(amount = safeAmount, category = category, note = note, date = date))
            val settings = settingsOnce()
            val existingRoundUp = dao.roundUpForExpense(current.id)
            val adjustment = RoundUpLedger.replace(
                existing = existingRoundUp,
                amount = safeAmount,
                expenseId = current.id,
                date = date,
                enabled = settings.roundUpSavings
            )
            if (existingRoundUp != null) dao.deleteRoundUp(existingRoundUp)
            if (adjustment.entry != null) dao.upsertRoundUp(adjustment.entry)
            dao.upsertSettings(
                settings.copy(savingsCurrent = (settings.savingsCurrent + adjustment.savingsDelta).coerceAtLeast(0.0))
            )
            markDirty()
            true
        }
    }

    /** Deletes an expense and reverses its round-up; returns a snapshot for undo. */
    suspend fun deleteExpense(expense: ExpenseEntity): DeletedExpense? {
        return SmartSavingsDatabase.get(context).withTransaction {
            val current = dao.expenseById(expense.id) ?: return@withTransaction null
            val roundUp = dao.roundUpForExpense(current.id)
            dao.deleteExpense(current)
            if (roundUp != null) dao.deleteRoundUp(roundUp)
            val settings = settingsOnce()
            // Only the linked round-up is reversed; deleting a logged expense does not remove saved money.
            val savingsDelta = RoundUpLedger.reversal(roundUp)
            dao.upsertSettings(
                settings.copy(savingsCurrent = (settings.savingsCurrent + savingsDelta).coerceAtLeast(0.0))
            )
            markDirty()
            DeletedExpense(current, roundUp)
        }
    }

    suspend fun deleteExpenseById(id: Long) {
        dao.expenseById(id)?.let { deleteExpense(it) }
    }

    /** Re-inserts a deleted expense (with a fresh id if needed) and its round-up. */
    suspend fun restoreExpense(deleted: DeletedExpense): Long {
        return SmartSavingsDatabase.get(context).withTransaction {
            val newId = dao.insertExpense(deleted.expense.copy(id = 0))
            val settings = settingsOnce()
            val roundUpAmount = deleted.roundUp?.amount ?: 0.0
            if (roundUpAmount > 0.0) {
                dao.upsertRoundUp(
                    RoundUpEntity(
                        expenseId = newId,
                        amount = roundUpAmount,
                        date = deleted.expense.date,
                        active = true
                    )
                )
            }
            dao.upsertSettings(settings.copy(savingsCurrent = Money.add(settings.savingsCurrent, roundUpAmount)))
            markDirty()
            newId
        }
    }

    /** Disabling round-ups reverses all still-active round-up contributions to the savings pool. */
    suspend fun setRoundUpSavings(enabled: Boolean) {
        SmartSavingsDatabase.get(context).withTransaction {
            val settings = settingsOnce()
            if (settings.roundUpSavings == enabled) return@withTransaction
            val totalActive = if (enabled) 0.0 else Money.sum(dao.roundUpsOnce().filter { it.active }.map { it.amount })
            dao.clearRoundUps()
            dao.upsertSettings(
                settings.copy(
                    roundUpSavings = enabled,
                    savingsCurrent = (settings.savingsCurrent - totalActive).coerceAtLeast(0.0)
                )
            )
            markDirty()
        }
    }

    // ------------------------------------------------------------------
    // Income / budgets / savings / recurring
    // ------------------------------------------------------------------

    suspend fun upsertIncomeSource(source: IncomeSourceEntity) {
        dao.upsertIncomeSource(source)
        markDirty()
    }

    suspend fun deleteIncomeSource(source: IncomeSourceEntity) {
        dao.deleteIncomeSource(source)
        markDirty()
    }

    suspend fun setBudget(category: String, limit: Double) {
        val existing = dao.budgetFor(category)
        dao.upsertBudget((existing ?: CategoryBudgetEntity(category = category, monthlyLimit = limit)).copy(monthlyLimit = Money.round(limit)))
        markDirty()
    }

    suspend fun deleteBudget(budget: CategoryBudgetEntity) {
        dao.deleteBudget(budget)
        markDirty()
    }

    suspend fun setSavingsGoal(goal: Double) = updateSettings { it.copy(savingsGoal = Money.round(goal).coerceAtLeast(0.0)) }
    suspend fun addToSavings(amount: Double) = updateSettings {
        it.copy(savingsCurrent = Money.add(it.savingsCurrent, amount).coerceAtLeast(0.0))
    }

    // Named savings goals are envelopes funded from the general savings pool (no double counting).
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity) {
        if (goal.name.isBlank() || goal.targetAmount <= 0.0) return
        dao.upsertSavingsGoal(
            goal.copy(
                name = goal.name.trim().take(80),
                targetAmount = Money.round(goal.targetAmount),
                currentAmount = Money.round(goal.currentAmount).coerceIn(0.0, Money.round(goal.targetAmount))
            )
        )
        markDirty()
    }

    suspend fun deleteSavingsGoal(goal: SavingsGoalEntity) {
        // Return any unspent envelope allocation to the general pool.
        updateSettings { it.copy(savingsCurrent = Money.add(it.savingsCurrent, goal.currentAmount)) }
        dao.deleteSavingsGoal(goal)
        markDirty()
    }

    /** Moves [amount] from the general savings pool into a named goal. Negative amounts withdraw. */
    suspend fun contributeToGoal(goal: SavingsGoalEntity, amount: Double): Boolean {
        val delta = Money.round(amount)
        if (delta == 0.0) return false
        return SmartSavingsDatabase.get(context).withTransaction {
            val settings = settingsOnce()
            val current = dao.savingsGoalsOnce().firstOrNull { it.id == goal.id } ?: return@withTransaction false
            if (delta > 0 && settings.savingsCurrent < delta) return@withTransaction false
            val newGoalAmount = (current.currentAmount + delta).coerceIn(0.0, current.targetAmount)
            val actualDelta = Money.subtract(newGoalAmount, current.currentAmount)
            if (actualDelta == 0.0) return@withTransaction false
            dao.upsertSavingsGoal(current.copy(currentAmount = newGoalAmount))
            dao.upsertSettings(settings.copy(savingsCurrent = Money.subtract(settings.savingsCurrent, actualDelta)))
            markDirty()
            true
        }
    }

    suspend fun upsertRecurring(item: RecurringExpenseEntity) {
        dao.upsertRecurringExpense(item.copy(amount = Money.round(item.amount)))
        markDirty()
    }

    suspend fun deleteRecurring(item: RecurringExpenseEntity) {
        dao.deleteRecurringExpense(item)
        markDirty()
    }

    /** Creates due expense records at most once per calendar occurrence. Safe on every launch. */
    suspend fun processRecurringExpenses() {
        val now = System.currentTimeMillis()
        var created = 0
        val existingKeys = dao.expensesOnce()
            .filter { it.source == "recurring" }
            .map { Triple(it.date, it.note, it.amount) }
            .toMutableSet()

        for (item in dao.recurringOnce()) {
            val occurrences = RecurringSchedule.occurrences(
                startMillis = item.startDate,
                lastGeneratedMillis = item.lastGeneratedDate,
                frequency = item.frequency,
                untilMillis = now
            )
            for (occurrence in occurrences) {
                val key = Triple(occurrence, item.name, Money.round(item.amount))
                if (key in existingKeys) continue
                val newId = dao.insertExpense(
                    ExpenseEntity(
                        amount = Money.round(item.amount),
                        category = item.category,
                        date = occurrence,
                        note = item.name,
                        source = "recurring"
                    )
                )
                existingKeys += key
                val settings = settingsOnce()
                val roundUp = RoundUpLedger.calculate(Money.round(item.amount), newId, occurrence, settings.roundUpSavings)
                if (roundUp.entry != null) dao.upsertRoundUp(roundUp.entry)
                if (roundUp.savingsDelta != 0.0) {
                    dao.upsertSettings(settings.copy(savingsCurrent = Money.add(settings.savingsCurrent, roundUp.savingsDelta)))
                }
                created++
            }
            if (occurrences.isNotEmpty()) {
                dao.upsertRecurringExpense(item.copy(lastGeneratedDate = occurrences.last()))
            }
        }
        if (created > 0) markDirty()
    }

    // ------------------------------------------------------------------
    // Debts / credits
    // ------------------------------------------------------------------

    suspend fun upsertDebt(debt: DebtEntity) {
        dao.upsertDebt(debt.copy(amount = Money.round(debt.amount), paidAmount = Money.round(debt.paidAmount)))
        markDirty()
    }

    suspend fun deleteDebt(debt: DebtEntity) {
        dao.deleteDebt(debt)
        markDirty()
    }

    suspend fun toggleDebtSettled(debt: DebtEntity) = upsertDebt(debt.copy(settled = !debt.settled))

    // ------------------------------------------------------------------
    // SMS auto import (deduplicated)
    // ------------------------------------------------------------------

    suspend fun importSmsExpense(text: String, hash: String, source: String = "sms_auto"): Boolean {
        if (dao.isSmsProcessed(hash)) return false
        dao.markSmsProcessed(ProcessedSmsEntity(hash = hash))
        val parser = com.smartsavings.app.util.SmsParser.parse(text)
        val amount = parser.amount ?: return false
        addExpense(amount, parser.category, parser.merchant ?: "SMS bancaire", source)
        dao.pruneProcessedSms(System.currentTimeMillis() - 90L * 86_400_000L)
        return true
    }

    // ------------------------------------------------------------------
    // Backup / restore / sync payload
    // ------------------------------------------------------------------

    /** Exports a complete snapshot. Passing revision/deviceId makes it a sync payload. */
    suspend fun exportJson(
        revision: Long? = null,
        updatedAt: Long = System.currentTimeMillis(),
        deviceId: String? = null
    ): String {
        val state = syncState()
        val settings = settingsOnce()
        val root = JSONObject()
        root.put("schemaVersion", BackupValidator.CURRENT_SCHEMA_VERSION)
        root.put("revision", revision ?: state.revision)
        root.put("updatedAt", updatedAt)
        root.put("deviceId", deviceId ?: state.deviceId)
        root.put("appVersion", "3.0-android")
        root.put("settings", JSONObject().apply {
            put("savingsGoal", settings.savingsGoal)
            put("savingsCurrent", settings.savingsCurrent)
            put("currency", settings.currency)
            put("dailyReminderEnabled", settings.dailyReminderEnabled)
            put("budgetAlertsEnabled", settings.budgetAlertsEnabled)
            put("reminderHour", settings.reminderHour)
            put("reminderMinute", settings.reminderMinute)
            put("appearance", settings.appearance)
            put("smsAnalysisEnabled", settings.smsAnalysisEnabled)
            put("smsAutoImport", settings.smsAutoImport)
            put("voiceInputEnabled", settings.voiceInputEnabled)
            put("gamificationEnabled", settings.gamificationEnabled)
            put("biometricLock", settings.biometricLock)
            put("roundUpSavings", settings.roundUpSavings)
            put("streak", settings.streak)
            put("lastExpenseDate", settings.lastExpenseDate)
            put("totalPoints", settings.totalPoints)
            put("unlockedBadges", settings.unlockedBadges)
        })
        root.put("expenses", JSONArray(dao.expensesOnce().map { e ->
            JSONObject().apply {
                put("id", e.id); put("amount", e.amount); put("category", e.category); put("date", e.date)
                put("note", e.note); put("source", e.source)
            }
        }))
        root.put("income", JSONArray(dao.incomeOnce().map { i ->
            JSONObject().apply {
                put("id", i.id); put("name", i.name); put("amount", i.amount); put("frequency", i.frequency)
                put("startDate", i.startDate); put("isAutomatic", i.isAutomatic)
                put("hoursPerDay", i.hoursPerDay); put("standardHours", i.standardHours)
                put("overtimeMultiplier", i.overtimeMultiplier)
                put("workDaysPerCycle", i.workDaysPerCycle); put("restDaysPerCycle", i.restDaysPerCycle)
            }
        }))
        root.put("budgets", JSONArray(dao.budgetsOnce().map { b ->
            JSONObject().apply { put("id", b.id); put("category", b.category); put("monthlyLimit", b.monthlyLimit) }
        }))
        root.put("recurring", JSONArray(dao.recurringOnce().map { r ->
            JSONObject().apply {
                put("id", r.id); put("name", r.name); put("amount", r.amount); put("category", r.category)
                put("startDate", r.startDate); put("frequency", r.frequency); put("lastGeneratedDate", r.lastGeneratedDate)
            }
        }))
        root.put("debts", JSONArray(dao.debtsOnce().map { d ->
            JSONObject().apply {
                put("id", d.id); put("person", d.person); put("amount", d.amount); put("type", d.type)
                put("dueDate", d.dueDate); put("note", d.note); put("settled", d.settled); put("createdAt", d.createdAt)
                put("paidAmount", d.paidAmount); put("interestRate", d.interestRate)
                put("reminderEnabled", d.reminderEnabled); put("updatedAt", d.updatedAt)
            }
        }))
        root.put("savingsGoals", JSONArray(dao.savingsGoalsOnce().map { g ->
            JSONObject().apply {
                put("id", g.id); put("name", g.name); put("targetAmount", g.targetAmount)
                put("currentAmount", g.currentAmount); put("deadline", g.deadline)
                put("color", g.color); put("createdAt", g.createdAt)
            }
        }))
        root.put("roundUps", JSONArray(dao.roundUpsOnce().map { r ->
            JSONObject().apply {
                put("id", r.id); put("expenseId", r.expenseId); put("amount", r.amount)
                put("date", r.date); put("active", r.active)
            }
        }))
        return root.toString(2)
    }

    fun metaFromJson(raw: String): BackupMeta? = runCatching {
        val root = JSONObject(raw)
        BackupMeta(
            schemaVersion = root.optInt("schemaVersion", 1),
            revision = root.optLong("revision", 0L),
            updatedAt = root.optLong("updatedAt", 0L),
            deviceId = root.optString("deviceId", "unknown")
        )
    }.getOrNull()

    /** Validates the whole envelope, then replaces all tables inside one Room transaction. */
    suspend fun importJson(raw: String) {
        val root = JSONObject(raw)
        BackupValidator.requireValid(root)
        SmartSavingsDatabase.get(context).withTransaction {
            importJsonValidated(root)
        }
    }

    private suspend fun importJsonValidated(root: JSONObject) {
        val s = root.optJSONObject("settings")
        if (s != null) {
            val current = settingsOnce()
            dao.upsertSettings(current.copy(
                savingsGoal = s.optDouble("savingsGoal", current.savingsGoal),
                savingsCurrent = s.optDouble("savingsCurrent", current.savingsCurrent),
                currency = s.optString("currency", current.currency),
                dailyReminderEnabled = s.optBoolean("dailyReminderEnabled", current.dailyReminderEnabled),
                budgetAlertsEnabled = s.optBoolean("budgetAlertsEnabled", current.budgetAlertsEnabled),
                reminderHour = s.optInt("reminderHour", current.reminderHour),
                reminderMinute = s.optInt("reminderMinute", current.reminderMinute),
                appearance = s.optString("appearance", current.appearance),
                smsAnalysisEnabled = s.optBoolean("smsAnalysisEnabled", current.smsAnalysisEnabled),
                smsAutoImport = s.optBoolean("smsAutoImport", current.smsAutoImport),
                voiceInputEnabled = s.optBoolean("voiceInputEnabled", current.voiceInputEnabled),
                gamificationEnabled = s.optBoolean("gamificationEnabled", current.gamificationEnabled),
                biometricLock = s.optBoolean("biometricLock", current.biometricLock),
                roundUpSavings = s.optBoolean("roundUpSavings", current.roundUpSavings),
                streak = s.optInt("streak", current.streak),
                lastExpenseDate = s.optLong("lastExpenseDate", current.lastExpenseDate),
                totalPoints = s.optInt("totalPoints", current.totalPoints),
                unlockedBadges = s.optString("unlockedBadges", current.unlockedBadges)
            ))
        }
        dao.clearExpenses(); dao.clearIncomeSources(); dao.clearBudgets()
        dao.clearRecurringExpenses(); dao.clearDebts(); dao.clearRoundUps(); dao.clearSavingsGoals()
        root.optJSONArray("expenses")?.forEachObject { o ->
            dao.insertExpense(ExpenseEntity(
                amount = Money.sanitize(o.optDouble("amount", 0.0)),
                category = o.optString("category", ExpenseCategorizer.categories.last()).take(80),
                date = o.optLong("date", System.currentTimeMillis()),
                note = o.optString("note", "").take(500),
                source = o.optString("source", "manual").take(40)
            ))
        }
        root.optJSONArray("income")?.forEachObject { o ->
            dao.upsertIncomeSource(IncomeSourceEntity(
                name = o.optString("name", "Revenu").take(120),
                amount = Money.sanitize(o.optDouble("amount", 0.0)),
                frequency = o.optString("frequency", "Monthly").take(40),
                startDate = o.optLong("startDate", System.currentTimeMillis()),
                isAutomatic = o.optBoolean("isAutomatic", true),
                hoursPerDay = o.optDouble("hoursPerDay", 8.0),
                standardHours = o.optDouble("standardHours", 8.0),
                overtimeMultiplier = o.optDouble("overtimeMultiplier", 1.25),
                workDaysPerCycle = o.optInt("workDaysPerCycle", 17),
                restDaysPerCycle = o.optInt("restDaysPerCycle", 15)
            ))
        }
        root.optJSONArray("budgets")?.forEachObject { o ->
            dao.upsertBudget(CategoryBudgetEntity(
                category = o.optString("category", "Food").take(80),
                monthlyLimit = Money.sanitize(o.optDouble("monthlyLimit", 0.0))
            ))
        }
        root.optJSONArray("recurring")?.forEachObject { o ->
            dao.upsertRecurringExpense(RecurringExpenseEntity(
                name = o.optString("name", "").take(120),
                amount = Money.sanitize(o.optDouble("amount", 0.0)),
                category = o.optString("category", "Other").take(80),
                startDate = o.optLong("startDate", System.currentTimeMillis()),
                frequency = o.optString("frequency", "Monthly").take(40),
                lastGeneratedDate = if (o.isNull("lastGeneratedDate")) null else o.optLong("lastGeneratedDate")
            ))
        }
        root.optJSONArray("debts")?.forEachObject { o ->
            dao.upsertDebt(DebtEntity(
                person = o.optString("person", "").take(120),
                amount = Money.sanitize(o.optDouble("amount", 0.0)),
                type = o.optString("type", "owed_to_me").take(40),
                dueDate = if (o.isNull("dueDate")) null else o.optLong("dueDate"),
                note = o.optString("note", "").take(500),
                settled = o.optBoolean("settled", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                paidAmount = Money.sanitize(o.optDouble("paidAmount", 0.0)),
                interestRate = o.optDouble("interestRate", 0.0),
                reminderEnabled = o.optBoolean("reminderEnabled", true),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
            ))
        }
        root.optJSONArray("savingsGoals")?.forEachObject { o ->
            dao.upsertSavingsGoal(SavingsGoalEntity(
                name = o.optString("name", "").take(80),
                targetAmount = Money.sanitize(o.optDouble("targetAmount", 0.0)),
                currentAmount = Money.sanitize(o.optDouble("currentAmount", 0.0)),
                deadline = if (o.isNull("deadline")) null else o.optLong("deadline"),
                color = o.optString("color", "#0B8F68").take(16),
                createdAt = o.optLong("createdAt", System.currentTimeMillis())
            ))
        }
        root.optJSONArray("roundUps")?.forEachObject { o ->
            val expenseId = o.optLong("expenseId", -1L)
            if (expenseId >= 0) {
                dao.upsertRoundUp(RoundUpEntity(
                    expenseId = expenseId,
                    amount = Money.sanitize(o.optDouble("amount", 0.0)),
                    date = o.optLong("date", System.currentTimeMillis()),
                    active = o.optBoolean("active", true)
                ))
            }
        }
    }

    suspend fun exportCsv(): String {
        val currency = settingsOnce().currency
        val sb = StringBuilder("date,category,note,amount,currency,source\n")
        dao.expensesOnce().forEach { e ->
            val date = Instant.ofEpochMilli(e.date).atZone(ZoneId.systemDefault()).toLocalDate().toString()
            sb.append(date).append(',')
                .append(csv(e.category)).append(',')
                .append(csv(e.note)).append(',')
                .append(String.format(java.util.Locale.US, "%.2f", e.amount)).append(',')
                .append(currency).append(',')
                .append(csv(e.source)).append('\n')
        }
        return sb.toString()
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    fun formatMoney(amount: Double, currency: String = "MAD"): String =
        MoneyFormatter.format(amount, currency)
}

private inline fun JSONArray.forEachObject(action: (JSONObject) -> Unit) {
    for (i in 0 until length()) action(getJSONObject(i))
}
