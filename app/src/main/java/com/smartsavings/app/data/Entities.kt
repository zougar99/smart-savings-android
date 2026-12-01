package com.smartsavings.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/** A single expense. Dates are epoch millis so Room can query them easily. */
@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val category: String,
    val date: Long,
    val note: String = "",
    /** manual | sms | sms_auto | ocr | voice | recurring */
    val source: String = "manual"
)

/** A recurring income source (salary, freelance, rent received...). */
@Entity(tableName = "income_sources")
data class IncomeSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Double,
    /** Per hour | Daily | Weekly | Every 15 days | Monthly */
    val frequency: String,
    val startDate: Long = System.currentTimeMillis(),
    val isAutomatic: Boolean = true,
    val hoursPerDay: Double = 8.0,
    val standardHours: Double = 8.0,
    val overtimeMultiplier: Double = 1.25,
    val workDaysPerCycle: Int = 17,
    val restDaysPerCycle: Int = 15
)

/** Monthly spending limit for one category. */
@Entity(tableName = "budgets")
data class CategoryBudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val monthlyLimit: Double
)

/** An expense that repeats on a cycle (rent, subscriptions...). */
@Entity(tableName = "recurring_expenses")
data class RecurringExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Double,
    val category: String,
    val startDate: Long,
    val frequency: String,
    val lastGeneratedDate: Long? = null
)

/** Money someone owes you or that you owe. */
@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val person: String,
    val amount: Double,
    /** owed_to_me = je lui ai prêté ; i_owe = il m'a prêté */
    val type: String = "owed_to_me",
    val dueDate: Long? = null,
    val note: String = "",
    val settled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Montant déjà remboursé / encaissé. */
    val paidAmount: Double = 0.0,
    /** Taux annuel optionnel, utilisé pour le coût estimé du crédit. */
    val interestRate: Double = 0.0,
    val reminderEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

/** Local metadata used by the Google Drive sync engine. */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val id: Int = 1,
    val deviceId: String = UUID.randomUUID().toString(),
    /** Incremented on every successful push or accepted pull. */
    val revision: Long = 0L,
    /** True when local data changed since the last successful sync. */
    val dirty: Boolean = true,
    val remoteFileId: String? = null,
    val lastSyncedAt: Long = 0L,
    val autoSync: Boolean = false,
    val encryptBackups: Boolean = false,
    val lastError: String? = null,
    val lastResult: String? = null
)

/** Hash of an auto-imported SMS so we never add the same expense twice. */
@Entity(tableName = "processed_sms")
data class ProcessedSmsEntity(
    @PrimaryKey val hash: String,
    val date: Long = System.currentTimeMillis()
)

/** Purchase/wishlist savings goal (phone, PC, etc.). */
@Entity(tableName = "purchase_goals")
data class PurchaseGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Double,
    val savedAmount: Double = 0.0,
    val targetDate: Long? = null,
    val note: String = "",
    val productUrl: String = "",
    val purchased: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** Global settings, gamification state and savings goal in a single row. */
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val savingsGoal: Double = 5000.0,
    val savingsCurrent: Double = 0.0,
    val currency: String = "MAD",
    val dailyReminderEnabled: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    /** system | light | dark */
    val appearance: String = "system",
    val smsAnalysisEnabled: Boolean = false,
    val smsAutoImport: Boolean = false,
    val voiceInputEnabled: Boolean = true,
    val gamificationEnabled: Boolean = true,
    val biometricLock: Boolean = false,
    /** Round every expense up to the next 10 and save the difference. */
    val roundUpSavings: Boolean = false,
    val streak: Int = 0,
    val lastExpenseDate: Long = 0L,
    val totalPoints: Int = 0,
    /** comma separated badge ids */
    val unlockedBadges: String = "",
    val lastUpdateCheckAt: Long = 0L,
    val dismissedUpdateVersion: String = ""
)
