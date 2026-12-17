package com.moneytask.app.core.common

import android.content.Context
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.database.SchemaMetadataEntity
import com.moneytask.app.core.notifications.DataStoreReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.core.notifications.WorkManagerTaskReminderScheduler
import com.moneytask.app.core.security.AndroidBiometricAuthenticator
import com.moneytask.app.core.security.AppLockManager
import com.moneytask.app.core.security.AppLockRepository
import com.moneytask.app.core.security.BiometricAuthenticator
import com.moneytask.app.core.security.DataStoreAppLockRepository
import com.moneytask.app.core.security.DatabaseKeyManager
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomBudgetRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomGoalRepository
import com.moneytask.app.data.repository.RoomImportBatchRepository
import com.moneytask.app.data.repository.RoomLedgerRepository
import com.moneytask.app.data.repository.RoomPortabilityRepository
import com.moneytask.app.data.repository.RoomTaskRepository
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.BudgetRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.GoalRepository
import com.moneytask.app.domain.repository.ImportBatchRepository
import com.moneytask.app.domain.repository.LedgerRepository
import com.moneytask.app.domain.repository.PortabilityRepository
import com.moneytask.app.domain.repository.TaskRepository
import kotlinx.coroutines.withContext

/**
 * Manual dependency injection container for MoneyTask.
 * Keeps all wiring explicit without reflection or DI framework code generation.
 */
class AppContainer(
    private val appContext: Context,
    private val databaseOverride: MoneyTaskDatabase? = null,
    val clock: ClockProvider = SystemClockProvider(),
    val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    reminderPreferencesOverride: ReminderPreferencesRepository? = null,
    reminderSchedulerOverride: ReminderScheduler? = null,
    appLockRepositoryOverride: AppLockRepository? = null,
    biometricAuthenticatorOverride: BiometricAuthenticator? = null,
) {
    val applicationContext: Context
        get() = appContext.applicationContext

    val databaseKeyManager: DatabaseKeyManager by lazy {
        DatabaseKeyManager(appContext)
    }
    val appLockRepository: AppLockRepository by lazy {
        appLockRepositoryOverride ?: DataStoreAppLockRepository(appContext)
    }
    val biometricAuthenticator: BiometricAuthenticator =
        biometricAuthenticatorOverride ?: AndroidBiometricAuthenticator
    val appLockManager: AppLockManager by lazy {
        AppLockManager(
            repository = appLockRepository,
            clock = clock,
            dispatchers = dispatchers,
        )
    }
    val database: MoneyTaskDatabase by lazy {
        databaseOverride ?: MoneyTaskDatabase.createEncrypted(appContext, databaseKeyManager)
    }
    val reminderPreferencesRepository: ReminderPreferencesRepository by lazy {
        reminderPreferencesOverride ?: DataStoreReminderPreferencesRepository(appContext)
    }
    val reminderScheduler: ReminderScheduler by lazy {
        reminderSchedulerOverride ?: WorkManagerTaskReminderScheduler(appContext)
    }

    val accountRepository: AccountRepository by lazy {
        RoomAccountRepository(database, clock, dispatchers)
    }
    val categoryRepository: CategoryRepository by lazy {
        RoomCategoryRepository(database, clock, dispatchers)
    }
    val ledgerRepository: LedgerRepository by lazy {
        RoomLedgerRepository(database, clock, dispatchers)
    }
    val taskRepository: TaskRepository by lazy {
        RoomTaskRepository(database, clock, dispatchers)
    }
    val budgetRepository: BudgetRepository by lazy {
        RoomBudgetRepository(database, dispatchers)
    }
    val goalRepository: GoalRepository by lazy {
        RoomGoalRepository(database, clock, dispatchers)
    }
    val importBatchRepository: ImportBatchRepository by lazy {
        RoomImportBatchRepository(database, dispatchers)
    }
    val portabilityRepository: PortabilityRepository by lazy {
        RoomPortabilityRepository(
            appContext = appContext,
            database = database,
            useSqlCipherForStaging = databaseOverride == null,
            reminderPreferencesRepository = reminderPreferencesRepository,
            reminderScheduler = reminderScheduler,
            clock = clock,
            dispatchers = dispatchers,
        )
    }

    suspend fun verifyEncryptedDatabaseReady(): AppResult<String> = withContext(dispatchers.io) {
        try {
            val dao = database.schemaMetadataDao()
            dao.upsert(
                SchemaMetadataEntity(
                    metaKey = "bootstrap_version",
                    metaValue = "4",
                    updatedAtMillis = clock.nowEpochMillis(),
                ),
            )
            when (val seedResult = categoryRepository.seedDefaultCategories()) {
                is AppResult.Error -> return@withContext AppResult.Error(seedResult.message, seedResult.cause)
                is AppResult.Success -> Unit
            }
            AppResult.Success("Encrypted SQLCipher Room database ready (schema v4)")
        } catch (t: Throwable) {
            AppResult.Error("Database initialization failed", t)
        }
    }
}
