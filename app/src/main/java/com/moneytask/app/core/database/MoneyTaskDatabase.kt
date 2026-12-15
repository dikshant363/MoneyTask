package com.moneytask.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.moneytask.app.core.security.DatabaseKeyManager
import com.moneytask.app.data.local.dao.AccountDao
import com.moneytask.app.data.local.dao.BudgetDao
import com.moneytask.app.data.local.dao.CategoryDao
import com.moneytask.app.data.local.dao.ImportBatchDao
import com.moneytask.app.data.local.dao.MoneyTaskDao
import com.moneytask.app.data.local.dao.RecurringRuleDao
import com.moneytask.app.data.local.dao.SavingsGoalDao
import com.moneytask.app.data.local.dao.TaskPaymentDao
import com.moneytask.app.data.local.dao.TransactionDao
import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.data.local.entity.BudgetEntity
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.data.local.entity.GoalAllocationEntity
import com.moneytask.app.data.local.entity.ImportBatchEntity
import com.moneytask.app.data.local.entity.MoneyTaskEntity
import com.moneytask.app.data.local.entity.RecurringRuleEntity
import com.moneytask.app.data.local.entity.SavingsGoalEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.data.local.entity.TransactionEntity

@Database(
    entities = [
        SchemaMetadataEntity::class,
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        RecurringRuleEntity::class,
        MoneyTaskEntity::class,
        TaskPaymentEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        GoalAllocationEntity::class,
        ImportBatchEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(DatabaseTypeConverters::class)
abstract class MoneyTaskDatabase : RoomDatabase() {

    abstract fun schemaMetadataDao(): SchemaMetadataDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun moneyTaskDao(): MoneyTaskDao
    abstract fun taskPaymentDao(): TaskPaymentDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun importBatchDao(): ImportBatchDao

    companion object {
        const val DATABASE_NAME = "moneytask_ledger.db"

        fun createEncrypted(
            context: Context,
            keyManager: DatabaseKeyManager,
        ): MoneyTaskDatabase {
            val dbKey = keyManager.getOrCreateDatabasePassphrase()
            val factory = SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey)
            return Room.databaseBuilder(
                context.applicationContext,
                MoneyTaskDatabase::class.java,
                DATABASE_NAME,
            )
                .openHelperFactory(factory)
                .addMigrations(
                    DatabaseMigrations.MIGRATION_1_2,
                    DatabaseMigrations.MIGRATION_2_3,
                    DatabaseMigrations.MIGRATION_3_4,
                )
                .build()
        }
    }
}
