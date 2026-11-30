package com.smartsavings.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ExpenseEntity::class,
        IncomeSourceEntity::class,
        CategoryBudgetEntity::class,
        RecurringExpenseEntity::class,
        DebtEntity::class,
        SyncStateEntity::class,
        ProcessedSmsEntity::class,
        AppSettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SmartSavingsDatabase : RoomDatabase() {
    abstract fun dao(): SmartSavingsDao

    companion object {
        @Volatile
        private var instance: SmartSavingsDatabase? = null

        fun get(context: Context): SmartSavingsDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartSavingsDatabase::class.java,
                    "smart_savings.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
