package com.smartsavings.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExpenseEntity::class,
        IncomeSourceEntity::class,
        CategoryBudgetEntity::class,
        RecurringExpenseEntity::class,
        DebtEntity::class,
        SyncStateEntity::class,
        ProcessedSmsEntity::class,
        AppSettingsEntity::class,
        PurchaseGoalEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SmartSavingsDatabase : RoomDatabase() {
    abstract fun dao(): SmartSavingsDao

    companion object {
        @Volatile
        private var instance: SmartSavingsDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1->v2: debts gained paidAmount, interestRate, reminderEnabled, updatedAt.
                // Tables were created by Room; use safe ALTERs.
                db.execSQL("ALTER TABLE debts ADD COLUMN paidAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE debts ADD COLUMN interestRate REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE debts ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE debts ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_goals (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        targetAmount REAL NOT NULL,
                        savedAmount REAL NOT NULL DEFAULT 0.0,
                        targetDate INTEGER,
                        note TEXT NOT NULL DEFAULT '',
                        productUrl TEXT NOT NULL DEFAULT '',
                        purchased INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE app_settings ADD COLUMN lastUpdateCheckAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN dismissedUpdateVersion TEXT NOT NULL DEFAULT ''")
            }
        }

        fun get(context: Context): SmartSavingsDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartSavingsDatabase::class.java,
                    "smart_savings.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
