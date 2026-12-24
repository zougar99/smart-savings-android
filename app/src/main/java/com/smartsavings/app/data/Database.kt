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
        RoundUpEntity::class,
        SavingsGoalEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class SmartSavingsDatabase : RoomDatabase() {
    abstract fun dao(): SmartSavingsDao

    companion object {
        /** v2 -> v3: reversible round-up ledger and named savings goals. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `round_ups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `expenseId` INTEGER NOT NULL,
                        `amount` REAL NOT NULL,
                        `date` INTEGER NOT NULL,
                        `active` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_round_ups_expenseId` ON `round_ups` (`expenseId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetAmount` REAL NOT NULL,
                        `currentAmount` REAL NOT NULL,
                        `deadline` INTEGER,
                        `color` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: SmartSavingsDatabase? = null

        fun get(context: Context): SmartSavingsDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartSavingsDatabase::class.java,
                    "smart_savings.db"
                ).addMigrations(MIGRATION_2_3).build().also { instance = it }
            }
    }
}
