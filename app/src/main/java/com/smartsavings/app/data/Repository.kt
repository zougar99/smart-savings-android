package com.smartsavings.app.data

import android.content.Context
import com.smartsavings.app.notifications.NotificationHelper
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.DebtMath
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.Gamification
import com.smartsavings.app.util.HealthScore
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SalaryCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil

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
    val projectedMonthEnd: Double = 0.0,
    val healthScore: Int = 0,
    val streak: Int = 0,
    val totalPoints: Int = 0,
    val recentExpenses: List<ExpenseEntity> = emptyList(),
    val allExpenseCount: Int = 0
)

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
    fun observePurchaseGoals(): Flow<List<PurchaseGoalEntity>> = dao.observePurchaseGoals()
    fun observeSettings(): Flow<AppSettingsEntity?> = dao.observeSettings()
    fun observeSyncState(): Flow<SyncStateEntity?> = dao.observeSyncState()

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
        val spent = monthlyExpenses.sumOf { it.amount }
        val monthlyIncome = SalaryCalculator.totalMonthly(income)
        val dayOfMonth = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).dayOfMonth
        val daysInMonth = Instant.ofEpochMilli(end - 1).atZone(ZoneId.systemDefault()).dayOfMonth
        val avg = spent / dayOfMonth.coerceAtLeast(1)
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
            categorySpending = monthlyExpenses.groupBy { it.category }.mapValues { (_, items) -> items.sumOf { it.amount } },
            streak = safeSettings.streak
        )

        DashboardSummary(
            monthIncome = monthlyIncome,
            healthScore = health,
            monthExpenses = spent,
            balance = monthlyIncome - spent,
            savingsCurrent = safeSettings.savingsCurrent,
            savingsGoal = goal,
            savingsProgress = progress,
            categorySpending = monthlyExpenses.groupBy { it.category }.mapValues { (_, items) -> items.sumOf { it.amount } },
            budgets = budgets,
            dailyAverage = avg,
            projectedMonthEnd = avg * daysInMonth,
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
    // Expenses
    // ------------------------------------------------------------------

    suspend fun addExpense(
        amount: Double,
        category: String,
        note: String,
        source: String = "manual",
        date: Long = System.currentTimeMillis()
    ) {
        if (amount <= 0.0) return
        dao.insertExpense(ExpenseEntity(amount = amount, category = category, date = date, note = note, source = source))

        val settings = settingsOnce()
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
        val spentThisMonth = monthExpenses.sumOf { it.amount }
        val limit = dao.budgetFor(category)?.monthlyLimit
        val underBudget = limit == null || spentThisMonth <= limit
        val progress = if (settings.savingsGoal > 0) (settings.savingsCurrent / settings.savingsGoal).toFloat().coerceIn(0f, 1f) else 0f
        val (points, badges) = Gamification.evaluate(
            settings.copy(streak = newStreak),
            expenseCount = monthExpenses.size + 1,
            savingsProgress = progress,
            underBudget = underBudget
        )

        // Round-up micro-saving: 37.40 DH -> save 2.60 DH.
        val roundUp = if (settings.roundUpSavings) (ceil(amount / 10.0) * 10.0 - amount) else 0.0
        dao.upsertSettings(
            settings.copy(
                streak = newStreak,
                lastExpenseDate = date,
                totalPoints = points,
                unlockedBadges = badges,
                savingsCurrent = settings.savingsCurrent + roundUp
            )
        )
        markDirty()

        if (settings.budgetAlertsEnabled && limit != null && spentThisMonth > limit && spentThisMonth - amount <= limit) {
            NotificationHelper.show(
                context,
                2001,
                "Budget dépassé",
                "Catégorie $category : ${String.format("%.2f", spentThisMonth)} / ${String.format("%.2f", limit)} ${settings.currency}"
            )
        }
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        dao.deleteExpense(expense)
        markDirty()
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
        dao.upsertBudget((existing ?: CategoryBudgetEntity(category = category, monthlyLimit = limit)).copy(monthlyLimit = limit))
        markDirty()
    }

    suspend fun deleteBudget(budget: CategoryBudgetEntity) {
        dao.deleteBudget(budget)
        markDirty()
    }

    suspend fun setSavingsGoal(goal: Double) = updateSettings { it.copy(savingsGoal = goal.coerceAtLeast(0.0)) }
    suspend fun addToSavings(amount: Double) = updateSettings { it.copy(savingsCurrent = (it.savingsCurrent + amount).coerceAtLeast(0.0)) }

    suspend fun upsertRecurring(item: RecurringExpenseEntity) {
        dao.upsertRecurringExpense(item)
        markDirty()
    }

    suspend fun deleteRecurring(item: RecurringExpenseEntity) {
        dao.deleteRecurringExpense(item)
        markDirty()
    }

    /** Creates due expense records once per period. Safe to call on every launch. */
    suspend fun processRecurringExpenses() {
        val now = System.currentTimeMillis()
        var created = 0
        for (item in dao.recurringOnce()) {
            var cursor = item.lastGeneratedDate ?: item.startDate
            val step = when (item.frequency.lowercase()) {
                "daily", "journalier" -> 86_400_000L
                "weekly", "hebdomadaire" -> 604_800_000L
                "every 15 days", "biweekly", "quinzaine" -> 1_296_000_000L
                else -> 2_592_000_000L // ~30 days
            }
            var guard = 0
            while (cursor + step <= now && guard < 120) {
                cursor += step
                dao.insertExpense(
                    ExpenseEntity(
                        amount = item.amount,
                        category = item.category,
                        date = cursor,
                        note = item.name,
                        source = "recurring"
                    )
                )
                guard++
                created++
            }
            if (guard > 0 || item.lastGeneratedDate == null) {
                dao.upsertRecurringExpense(item.copy(lastGeneratedDate = cursor))
            }
        }
        if (created > 0) markDirty()
    }

    // ------------------------------------------------------------------
    // Debts / credits
    // ------------------------------------------------------------------

    suspend fun upsertDebt(debt: DebtEntity) {
        dao.upsertDebt(debt)
        markDirty()
    }

    suspend fun deleteDebt(debt: DebtEntity) {
        dao.deleteDebt(debt)
        markDirty()
    }

    // Purchase goals -----------------------------------------------
    suspend fun upsertPurchaseGoal(goal: PurchaseGoalEntity) {
        dao.upsertPurchaseGoal(goal.copy(updatedAt = System.currentTimeMillis()))
        markDirty()
    }

    suspend fun deletePurchaseGoal(goal: PurchaseGoalEntity) {
        dao.deletePurchaseGoal(goal)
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
        root.put("schemaVersion", 2)
        root.put("revision", revision ?: state.revision)
        root.put("updatedAt", updatedAt)
        root.put("deviceId", deviceId ?: state.deviceId)
        root.put("appVersion", "2.0-android")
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
            put("lastUpdateCheckAt", settings.lastUpdateCheckAt)
            put("dismissedUpdateVersion", settings.dismissedUpdateVersion)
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

    /** Replaces all local data with the payload. Used by manual import and by sync pull. */
    suspend fun importJson(raw: String) {
        val root = JSONObject(raw)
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
                unlockedBadges = s.optString("unlockedBadges", current.unlockedBadges),
                lastUpdateCheckAt = s.optLong("lastUpdateCheckAt", current.lastUpdateCheckAt),
                dismissedUpdateVersion = s.optString("dismissedUpdateVersion", current.dismissedUpdateVersion)
            ))
        }
        dao.clearExpenses(); dao.clearIncomeSources(); dao.clearBudgets(); dao.clearRecurringExpenses(); dao.clearDebts(); dao.clearPurchaseGoals()
        root.optJSONArray("expenses")?.forEachObject { o ->
            dao.insertExpense(ExpenseEntity(
                amount = o.optDouble("amount", 0.0),
                category = o.optString("category", ExpenseCategorizer.categories.last()),
                date = o.optLong("date", System.currentTimeMillis()),
                note = o.optString("note", ""),
                source = o.optString("source", "manual")
            ))
        }
        root.optJSONArray("income")?.forEachObject { o ->
            dao.upsertIncomeSource(IncomeSourceEntity(
                name = o.optString("name", "Revenu"), amount = o.optDouble("amount", 0.0),
                frequency = o.optString("frequency", "Monthly"), startDate = o.optLong("startDate", System.currentTimeMillis()),
                isAutomatic = o.optBoolean("isAutomatic", true), hoursPerDay = o.optDouble("hoursPerDay", 8.0),
                standardHours = o.optDouble("standardHours", 8.0), overtimeMultiplier = o.optDouble("overtimeMultiplier", 1.25),
                workDaysPerCycle = o.optInt("workDaysPerCycle", 17), restDaysPerCycle = o.optInt("restDaysPerCycle", 15)
            ))
        }
        root.optJSONArray("budgets")?.forEachObject { o ->
            dao.upsertBudget(CategoryBudgetEntity(category = o.optString("category", "Food"), monthlyLimit = o.optDouble("monthlyLimit", 0.0)))
        }
        root.optJSONArray("recurring")?.forEachObject { o ->
            dao.upsertRecurringExpense(RecurringExpenseEntity(
                name = o.optString("name", ""), amount = o.optDouble("amount", 0.0),
                category = o.optString("category", "Other"), startDate = o.optLong("startDate", System.currentTimeMillis()),
                frequency = o.optString("frequency", "Monthly"),
                lastGeneratedDate = if (o.isNull("lastGeneratedDate")) null else o.optLong("lastGeneratedDate")
            ))
        }
        root.optJSONArray("debts")?.forEachObject { o ->
            dao.upsertDebt(DebtEntity(
                person = o.optString("person", ""), amount = o.optDouble("amount", 0.0),
                type = o.optString("type", "owed_to_me"),
                dueDate = if (o.isNull("dueDate")) null else o.optLong("dueDate"),
                note = o.optString("note", ""), settled = o.optBoolean("settled", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                paidAmount = o.optDouble("paidAmount", 0.0),
                interestRate = o.optDouble("interestRate", 0.0),
                reminderEnabled = o.optBoolean("reminderEnabled", true),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
            ))
        }
        root.optJSONArray("purchaseGoals")?.forEachObject { o ->
            dao.upsertPurchaseGoal(PurchaseGoalEntity(
                name = o.optString("name", ""),
                targetAmount = o.optDouble("targetAmount", 0.0),
                savedAmount = o.optDouble("savedAmount", 0.0),
                targetDate = if (o.isNull("targetDate")) null else o.optLong("targetDate"),
                note = o.optString("note", ""),
                productUrl = o.optString("productUrl", ""),
                purchased = o.optBoolean("purchased", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
            ))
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
