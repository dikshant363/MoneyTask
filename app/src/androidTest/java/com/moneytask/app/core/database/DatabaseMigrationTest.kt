package com.moneytask.app.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DefaultDispatcherProvider
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.core.portability.FinancialIntegrityValidator
import com.moneytask.app.core.security.AppLockManager
import com.moneytask.app.core.security.AppLockRepository
import com.moneytask.app.core.security.AppLockSettings
import com.moneytask.app.core.security.AppLockTimeout
import com.moneytask.app.core.security.DatabaseKeyManager
import com.moneytask.app.core.security.PinHasher
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomBudgetRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomGoalRepository
import com.moneytask.app.data.repository.RoomLedgerRepository
import com.moneytask.app.data.repository.RoomPortabilityRepository
import com.moneytask.app.data.repository.RoomTaskRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.RolloverPolicy
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MoneyTaskDatabase::class.java,
    )

    @Test
    fun createAndVerifySchemaVersion1() {
        helper.createDatabase("test_schema_v1.db", 1).apply {
            execSQL(
                "INSERT INTO schema_metadata (meta_key, meta_value, updated_at_millis) VALUES ('bootstrap_version', '1', 100)",
            )
            close()
        }
    }

    @Test
    fun migrate1To2PreservesV1DataAndValidatesAllV2Tables() {
        val dbName = "test_migration_1_to_2.db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO schema_metadata (meta_key, meta_value, updated_at_millis) VALUES ('bootstrap_version', '1', 12345)",
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            DatabaseMigrations.MIGRATION_1_2,
        )
        migratedDb.query("SELECT meta_value, updated_at_millis FROM schema_metadata WHERE meta_key = 'bootstrap_version'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("1", cursor.getString(0))
            assertEquals(12345L, cursor.getLong(1))
        }
        migratedDb.close()
    }

    @Test
    fun encryptedSqlCipherDatabasePersistsAcrossReopenAndMigratesCleanly() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keyManager = DatabaseKeyManager(context)
        val tempDbName = "test_encrypted_v2_reopen.db"
        context.deleteDatabase(tempDbName)

        // 1. Open encrypted v2 database, seed categories, and create an account with opening balance
        val dbKey1 = keyManager.getOrCreateDatabasePassphrase()
        val db1 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, tempDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey1))
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
            )
            .build()

        val clock = object : ClockProvider {
            override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_150_000_000L)
            override fun today(): LocalDate = LocalDate.of(2026, 12, 13)
            override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
        }
        val dispatchers = DefaultDispatcherProvider()

        try {
            val catRepo1 = RoomCategoryRepository(db1, clock, dispatchers)
            val accRepo1 = RoomAccountRepository(db1, clock, dispatchers)
            catRepo1.seedDefaultCategories()
            catRepo1.seedDefaultCategories()
            accRepo1.createAccount("HDFC Savings", AccountType.SAVINGS, openingAmountPaise = 2_500_000L)
        } finally {
            db1.close()
        }

        // 2. Simulate process recreation: fresh DatabaseKeyManager & MoneyTaskDatabase instance
        val keyManager2 = DatabaseKeyManager(context)
        val dbKey2 = keyManager2.getOrCreateDatabasePassphrase()
        val db2 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, tempDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey2))
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
            )
            .build()
        try {
            val categories = RoomCategoryRepository(db2, clock, dispatchers).observeActiveCategories().first()
            val accounts = RoomAccountRepository(db2, clock, dispatchers).observeActiveAccounts().first()
            assertEquals(18, categories.size)
            assertEquals(1, accounts.size)
            assertNotNull(accounts.firstOrNull { it.name == "HDFC Savings" })
            assertEquals(2_500_000L, accounts.first().derivedBalancePaise)
        } finally {
            db2.close()
            context.deleteDatabase(tempDbName)
        }
    }

    @Test
    fun encryptedSqlCipherV1DatabaseMigratesToV2AndOpensCleanly() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keyManager = DatabaseKeyManager(context)
        val tempDbName = "test_encrypted_migrate_1_2.db"
        context.deleteDatabase(tempDbName)

        // 1. Create an actual SQLCipher-encrypted v1 database directly via SupportOpenHelperFactory
        val dbKey1 = keyManager.getOrCreateDatabasePassphrase()
        val factory1 = SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey1)
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(tempDbName)
            .callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `schema_metadata` (`meta_key` TEXT NOT NULL, `meta_value` TEXT NOT NULL, `updated_at_millis` INTEGER NOT NULL, PRIMARY KEY(`meta_key`))",
                        )
                        db.execSQL(
                            "INSERT INTO `schema_metadata` (`meta_key`, `meta_value`, `updated_at_millis`) VALUES ('bootstrap_version', '1', 999)",
                        )
                    }

                    override fun onUpgrade(
                        db: androidx.sqlite.db.SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                },
            )
            .build()
        factory1.create(config).use { helper ->
            helper.writableDatabase.query("SELECT meta_value FROM schema_metadata WHERE meta_key = 'bootstrap_version'").use { c ->
                assertEquals(true, c.moveToFirst())
                assertEquals("1", c.getString(0))
            }
        }

        // 2. Open with Room v2 + MIGRATION_1_2 + SQLCipher and verify v1 data & v2 schema work
        val dbKey2 = keyManager.getOrCreateDatabasePassphrase()
        val db2 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, tempDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey2))
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
            )
            .build()
        try {
            val meta = db2.schemaMetadataDao().getByKey("bootstrap_version")
            assertNotNull(meta)
            assertEquals("1", meta?.metaValue)
            assertEquals(999L, meta?.updatedAtMillis)
        } finally {
            db2.close()
            context.deleteDatabase(tempDbName)
        }
    }

    @Test
    fun migrate2To3PreservesV2DataAndAddsVoidAuditColumns() {
        val dbName = "test_migration_2_to_3.db"
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO `accounts` (`id`, `name`, `account_type`, `currency_code`, `created_at`, `updated_at`, `archived_at`) VALUES ('acc-1', 'HDFC', 'BANK', 'INR', 100, 100, NULL)",
            )
            execSQL(
                "INSERT INTO `transactions` (`id`, `transaction_type`, `amount_paise`, `currency_code`, `account_id`, `from_account_id`, `to_account_id`, `category_id`, `payment_method`, `upi_reference`, `description`, `transaction_date`, `created_at`, `updated_at`, `voided_at`, `transfer_group_id`, `import_batch_id`) VALUES ('tx-1', 'OPENING_BALANCE', 50000, 'INR', 'acc-1', NULL, NULL, NULL, 'OTHER', NULL, 'Opening', '2026-12-13', 100, 100, NULL, NULL, NULL)",
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            DatabaseMigrations.MIGRATION_2_3,
        )
        migratedDb.query(
            "SELECT amount_paise, void_reason, replaced_by_transaction_id FROM transactions WHERE id = 'tx-1'",
        ).use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(50000L, cursor.getLong(0))
            assertEquals(true, cursor.isNull(1))
            assertEquals(true, cursor.isNull(2))
        }
        migratedDb.close()
    }

    @Test
    fun migrate3To4PreservesV3TasksAndAddsReminderAndArchiveColumns() {
        val dbName = "test_migration_3_to_4.db"
        helper.createDatabase(dbName, 3).apply {
            execSQL(
                "INSERT INTO `recurring_rules` (`id`, `title`, `description`, `task_type`, `expected_amount_paise`, `currency_code`, `priority`, `default_category_id`, `frequency`, `interval`, `start_date`, `next_occurrence`, `end_date`, `timezone`, `enabled`) VALUES ('rule-1', 'Water Bill', '', 'BILL', 45000, 'INR', 'MEDIUM', NULL, 'MONTHLY', 1, 20000, 20030, NULL, 'Asia/Kolkata', 1)",
            )
            execSQL(
                "INSERT INTO `money_tasks` (`id`, `title`, `description`, `task_type`, `expected_amount_paise`, `currency_code`, `due_date`, `reminder_at_millis`, `use_exact_alarm`, `priority`, `workflow_status`, `recurrence_rule_id`, `occurrence_key`, `default_category_id`, `completed_at`, `created_at`, `updated_at`) VALUES ('task-1', 'Electricity Bill', 'Monthly', 'BILL', 120000, 'INR', 20000, NULL, 0, 'HIGH', 'PENDING', 'rule-1', 'rule-1:20000', NULL, NULL, 100, 100)",
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            DatabaseMigrations.MIGRATION_3_4,
        )
        migratedDb.query(
            "SELECT title, expected_amount_paise, reminder_days_before, last_reminded_stage, archived_at FROM money_tasks WHERE id = 'task-1'",
        ).use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("Electricity Bill", cursor.getString(0))
            assertEquals(120000L, cursor.getLong(1))
            assertEquals(true, cursor.isNull(2))
            assertEquals(true, cursor.isNull(3))
            assertEquals(true, cursor.isNull(4))
        }
        migratedDb.query(
            "SELECT title, reminder_days_before FROM recurring_rules WHERE id = 'rule-1'",
        ).use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("Water Bill", cursor.getString(0))
            assertEquals(true, cursor.isNull(1))
        }
        migratedDb.close()
    }

    @Test
    fun encryptedSqlCipherPhase7BudgetsAndGoalAllocationsReconcileAcrossReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keyManager = DatabaseKeyManager(context)
        val tempDbName = "test_encrypted_phase7_reopen.db"
        context.deleteDatabase(tempDbName)

        val fixedDate = LocalDate.of(2026, 2, 15)
        val clock = object : ClockProvider {
            override fun nowInstant(): Instant = Instant.ofEpochMilli(1_771_150_000_000L)
            override fun today(): LocalDate = fixedDate
            override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
        }
        val dispatchers = DefaultDispatcherProvider()

        val dbKey1 = keyManager.getOrCreateDatabasePassphrase()
        val db1 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, tempDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey1))
            .build()

        val linkedTxId: String
        try {
            val accRepo = RoomAccountRepository(db1, clock, dispatchers)
            val catRepo = RoomCategoryRepository(db1, clock, dispatchers)
            val ledgerRepo = RoomLedgerRepository(db1, clock, dispatchers)
            val budgetRepo = RoomBudgetRepository(db1, dispatchers)
            val goalRepo = RoomGoalRepository(db1, clock, dispatchers)

            catRepo.seedDefaultCategories()
            val bank = (accRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
            val savings = (accRepo.createAccount("Liquid", AccountType.SAVINGS, openingAmountPaise = 0L) as AppResult.Success).value

            budgetRepo.upsertBudget(
                Budget(
                    id = "b-food-enc",
                    categoryId = "cat_exp_food",
                    limitPaise = 100_000L,
                    period = BudgetPeriod.MONTHLY,
                    startDate = LocalDate.of(2026, 1, 1),
                    rolloverPolicy = RolloverPolicy.CARRY_ALL,
                ),
            )
            ledgerRepo.recordIncomeOrExpense(false, 40_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 1, 12))
            ledgerRepo.recordIncomeOrExpense(false, 20_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 2, 10))

            goalRepo.createGoal(SavingsGoal("g-vac", "Vacation", targetPaise = 800_000L))
            val transferAlloc = (goalRepo.transferAndAllocateToGoal(
                goalId = "g-vac",
                fromAccountId = bank.id,
                toAccountId = savings.id,
                amountPaise = 300_000L,
                transactionDate = fixedDate,
            ) as AppResult.Success).value
            linkedTxId = transferAlloc.linkedTransactionId!!
            goalRepo.recordAllocation("g-vac", 100_000L)
        } finally {
            db1.close()
        }

        val dbKey2 = keyManager.getOrCreateDatabasePassphrase()
        val db2 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, tempDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey2))
            .build()
        try {
            val accRepo2 = RoomAccountRepository(db2, clock, dispatchers)
            val ledgerRepo2 = RoomLedgerRepository(db2, clock, dispatchers)
            val budgetRepo2 = RoomBudgetRepository(db2, dispatchers)
            val goalRepo2 = RoomGoalRepository(db2, clock, dispatchers)

            // Net worth = 10,000 - 400 - 200 = ₹9,400 (goal allocations do not double count)
            assertEquals(940_000L, accRepo2.observeNetWorthPaise().first())

            // Feb Food budget: Jan surplus +60k -> Feb effective limit 160k, spent 20k, remaining 140k
            val eval = budgetRepo2.observeBudgetEvaluations(fixedDate).first().single()
            assertEquals(60_000L, eval.rolloverDeltaPaise)
            assertEquals(160_000L, eval.effectiveLimitPaise)
            assertEquals(20_000L, eval.spentPaise)
            assertEquals(140_000L, eval.remainingPaise)

            // Vacation goal = 300k transfer + 100k manual = 400k
            assertEquals(400_000L, goalRepo2.observeGoals().first().single().allocatedPaise)

            // Voiding linked transfer after reopen drops active goal total to 100k; net worth still 940k
            ledgerRepo2.voidTransaction(linkedTxId, "Reconcile void")
            assertEquals(100_000L, goalRepo2.observeGoals().first().single().allocatedPaise)
            assertEquals(940_000L, accRepo2.observeNetWorthPaise().first())
        } finally {
            db2.close()
            context.deleteDatabase(tempDbName)
        }
    }

    @Test
    fun encryptedSqlCipherPhase8BackupRestoreAndCloseReopenPreservesIntegrity() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keyManager = DatabaseKeyManager(context)
        val srcDbName = "test_encrypted_p8_src.db"
        val dstDbName = "test_encrypted_p8_dst.db"
        context.deleteDatabase(srcDbName)
        context.deleteDatabase(dstDbName)

        val clock = object : ClockProvider {
            override fun nowInstant(): Instant = Instant.ofEpochMilli(1_771_200_000_000L)
            override fun today(): LocalDate = LocalDate.of(2026, 12, 16)
            override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
        }
        val dispatchers = DefaultDispatcherProvider()
        val prefs1 = object : ReminderPreferencesRepository {
            private val flow = MutableStateFlow(ReminderPreferences(remindersEnabled = false, hideAmountsInNotifications = true))
            override fun observePreferences(): Flow<ReminderPreferences> = flow
            override suspend fun getPreferences(): ReminderPreferences = flow.value
            override suspend fun setRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(remindersEnabled = enabled) }
            override suspend fun setOverdueRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(overdueRemindersEnabled = enabled) }
            override suspend fun setHideAmountsInNotifications(hide: Boolean) { flow.value = flow.value.copy(hideAmountsInNotifications = hide) }
            override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
        }
        val scheduler = object : ReminderScheduler {
            override fun ensurePeriodicReconciliation() = Unit
            override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
            override fun cancelForTask(taskId: String) = Unit
            override fun triggerImmediateReconciliation() = Unit
        }

        val dbKey = keyManager.getOrCreateDatabasePassphrase()
        val srcDb = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, srcDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(dbKey))
            .build()

        val backupBytes: ByteArray
        val sourceSnapshot = try {
            val accRepo = RoomAccountRepository(srcDb, clock, dispatchers)
            val catRepo = RoomCategoryRepository(srcDb, clock, dispatchers)
            val ledgerRepo = RoomLedgerRepository(srcDb, clock, dispatchers)
            val taskRepo = RoomTaskRepository(srcDb, clock, dispatchers)
            val budgetRepo = RoomBudgetRepository(srcDb, dispatchers)
            val goalRepo = RoomGoalRepository(srcDb, clock, dispatchers)
            val portRepo = RoomPortabilityRepository(context, srcDb, true, prefs1, scheduler, clock, dispatchers)

            catRepo.seedDefaultCategories()
            val bank = (accRepo.createAccount("HDFC", AccountType.BANK, 500_000L) as AppResult.Success).value
            val cash = (accRepo.createAccount("Cash", AccountType.CASH, 100_000L) as AppResult.Success).value
            ledgerRepo.recordIncomeOrExpense(false, 25_000L, bank.id, "cat_exp_food", clock.today(), "Lunch")
            ledgerRepo.transferBetweenAccounts(bank.id, cash.id, 50_000L, clock.today(), "ATM")
            val bill = (taskRepo.createTask("Internet", "Fiber", TaskType.BILL, 99_900L, clock.today()) as AppResult.Success).value
            taskRepo.recordTaskPayment(bill.id, bank.id, "cat_exp_utilities", 40_000L, clock.today(), "Part")
            budgetRepo.upsertBudget(Budget("b-1", "cat_exp_food", 100_000L, "INR", BudgetPeriod.MONTHLY, LocalDate.of(2026, 12, 1), RolloverPolicy.CARRY_UNUSED))
            goalRepo.createGoal(SavingsGoal("g-1", "Emergency", 300_000L))
            goalRepo.recordAllocation("g-1", 50_000L)

            val baos = ByteArrayOutputStream()
            val created = (portRepo.createEncryptedBackup("SqlCipher!99".toCharArray(), "SqlCipher!99".toCharArray(), baos) as AppResult.Success).value
            backupBytes = baos.toByteArray()
            created.snapshot
        } finally {
            srcDb.close()
            context.deleteDatabase(srcDbName)
        }

        val prefs2 = object : ReminderPreferencesRepository {
            private val flow = MutableStateFlow(ReminderPreferences())
            override fun observePreferences(): Flow<ReminderPreferences> = flow
            override suspend fun getPreferences(): ReminderPreferences = flow.value
            override suspend fun setRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(remindersEnabled = enabled) }
            override suspend fun setOverdueRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(overdueRemindersEnabled = enabled) }
            override suspend fun setHideAmountsInNotifications(hide: Boolean) { flow.value = flow.value.copy(hideAmountsInNotifications = hide) }
            override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
        }
        val dstDb1 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, dstDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(keyManager.getOrCreateDatabasePassphrase()))
            .build()
        try {
            val dstPort = RoomPortabilityRepository(context, dstDb1, true, prefs2, scheduler, clock, dispatchers)
            val (_, decrypted) = (dstPort.decryptAndValidateBackupForRestore("backup.mtbackup", backupBytes, "SqlCipher!99".toCharArray()) as AppResult.Success).value
            val restored = (dstPort.applyValidatedBackupRestore(decrypted) as AppResult.Success).value
            assertEquals(sourceSnapshot, restored.restoredSnapshot)
            assertTrue(restored.remindersReconciled)
        } finally {
            dstDb1.close()
        }

        val dstDb2 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, dstDbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(keyManager.getOrCreateDatabasePassphrase()))
            .build()
        try {
            val reopenedSnapshot = FinancialIntegrityValidator.validateAndSnapshot(dstDb2, prefs2.getPreferences()).getOrThrow()
            assertEquals(sourceSnapshot, reopenedSnapshot)
            assertEquals(535_000L, reopenedSnapshot.netWorthPaise) // 500k + 100k - 25k - 40k
        } finally {
            dstDb2.close()
            context.deleteDatabase(dstDbName)
        }
    }

    @Test
    fun encryptedSqlCipherRemainsIndependentOfAppLockPinChangesAndDisable() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keyManager = DatabaseKeyManager(context)
        val dbName = "test_encrypted_p9_sep.db"
        context.deleteDatabase(dbName)

        val clock = object : ClockProvider {
            override fun nowInstant(): Instant = Instant.ofEpochMilli(1_771_300_000_000L)
            override fun today(): LocalDate = LocalDate.of(2026, 12, 17)
            override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
        }
        val dispatchers = DefaultDispatcherProvider()
        val keyBefore = keyManager.getOrCreateDatabasePassphrase()
        val lockRepo = object : AppLockRepository {
            private val flow = MutableStateFlow(AppLockSettings())
            override fun observeSettings(): Flow<AppLockSettings> = flow
            override suspend fun getSettings(): AppLockSettings = flow.value
            override suspend fun saveEnabledWithPin(
                verifier: PinHasher.DerivedPinVerifier,
                biometricEnabled: Boolean,
                timeout: AppLockTimeout,
                flagSecureEnabled: Boolean,
            ) {
                flow.value = flow.value.copy(
                    isEnabled = true,
                    biometricEnabled = biometricEnabled,
                    timeout = timeout,
                    flagSecureEnabled = flagSecureEnabled,
                    pinHashBase64 = verifier.hashBase64,
                    pinSaltBase64 = verifier.saltBase64,
                    kdfIterations = verifier.iterations,
                )
            }
            override suspend fun updatePin(verifier: PinHasher.DerivedPinVerifier) {
                flow.value = flow.value.copy(pinHashBase64 = verifier.hashBase64, pinSaltBase64 = verifier.saltBase64, kdfIterations = verifier.iterations)
            }
            override suspend fun disableAppLock() {
                flow.value = AppLockSettings()
            }
            override suspend fun setBiometricEnabled(enabled: Boolean) { flow.value = flow.value.copy(biometricEnabled = enabled) }
            override suspend fun setTimeout(timeout: AppLockTimeout) { flow.value = flow.value.copy(timeout = timeout) }
            override suspend fun setFlagSecureEnabled(enabled: Boolean) { flow.value = flow.value.copy(flagSecureEnabled = enabled) }
            override suspend fun recordFailedAttempt(failedAttempts: Int, lockoutUntilEpochMillis: Long) = Unit
            override suspend fun resetFailedAttempts() = Unit
        }
        val lockManager = AppLockManager(lockRepo, clock, dispatchers, kdfIterations = 100_000)
        lockManager.initialize()
        assertTrue(lockManager.setupPinAndEnable("135790".toCharArray(), "135790".toCharArray(), enableBiometric = false) is AppResult.Success)
        assertTrue(lockManager.changePin("135790".toCharArray(), "246810".toCharArray(), "246810".toCharArray()) is AppResult.Success)
        assertTrue(lockManager.disableAppLock("246810".toCharArray()) is AppResult.Success)

        val keyAfter = keyManager.getOrCreateDatabasePassphrase()
        assertTrue(keyBefore.contentEquals(keyAfter))

        val db = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, dbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(keyAfter))
            .build()
        try {
            val accRepo = RoomAccountRepository(db, clock, dispatchers)
            val bank = (accRepo.createAccount("SBI", AccountType.BANK, 250_000L) as AppResult.Success).value
            assertEquals(250_000L, accRepo.observeNetWorthPaise().first())
            assertEquals("SBI", bank.name)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrate1To4ContinuousChainPreservesV1DataAndValidatesAllV4Constraints() {
        val dbName = "test_migration_1_to_4_chain.db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO `schema_metadata` (`meta_key`, `meta_value`, `updated_at_millis`) VALUES ('origin', 'v1_bootstrap', 777)",
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
        )
        migratedDb.query("SELECT meta_value, updated_at_millis FROM schema_metadata WHERE meta_key = 'origin'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("v1_bootstrap", c.getString(0))
            assertEquals(777L, c.getLong(1))
        }
        migratedDb.execSQL("PRAGMA foreign_keys = ON")
        var fkRejected = false
        try {
            migratedDb.execSQL(
                "INSERT INTO `budgets` (`id`, `category_id`, `limit_paise`, `currency_code`, `period`, `start_date`, `rollover_policy`) VALUES ('b-bad', 'missing-cat', 1000, 'INR', 'MONTHLY', 20000, 'NONE')",
            )
        } catch (_: Throwable) {
            fkRejected = true
        }
        assertTrue("Expected v4 foreign-key enforcement to reject orphan budget category", fkRejected)
        migratedDb.close()
    }

    @Test
    fun wrongSqlCipherPassphraseCannotOpenEncryptedDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keyManager = DatabaseKeyManager(context)
        val dbName = "test_encrypted_wrong_key.db"
        context.deleteDatabase(dbName)

        val validKey = keyManager.getOrCreateDatabasePassphrase()
        val clock = object : ClockProvider {
            override fun nowInstant(): Instant = Instant.ofEpochMilli(1_771_310_000_000L)
            override fun today(): LocalDate = LocalDate.of(2026, 12, 17)
            override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
        }
        val dispatchers = DefaultDispatcherProvider()
        val db1 = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, dbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(validKey))
            .build()
        try {
            val accRepo = RoomAccountRepository(db1, clock, dispatchers)
            assertTrue(accRepo.createAccount("Axis", AccountType.BANK, 150_000L) is AppResult.Success)
        } finally {
            db1.close()
        }

        // Attempt opening same encrypted file with wrong 32-byte key must fail
        val wrongKey = ByteArray(32) { 0x5A.toByte() }
        if (wrongKey.contentEquals(validKey)) wrongKey[0] = 0x33
        val wrongDb = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, dbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(wrongKey))
            .build()
        var failedWithWrongKey = false
        try {
            wrongDb.openHelper.readableDatabase.query("SELECT COUNT(*) FROM accounts").use { }
        } catch (_: Throwable) {
            failedWithWrongKey = true
        } finally {
            runCatching { wrongDb.close() }
        }
        assertTrue("Wrong SQLCipher key must fail to open database", failedWithWrongKey)

        // Real Keystore-wrapped key still opens intact data
        val validDb = Room.databaseBuilder(context, MoneyTaskDatabase::class.java, dbName)
            .openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(keyManager.getOrCreateDatabasePassphrase()))
            .build()
        try {
            val accRepo = RoomAccountRepository(validDb, clock, dispatchers)
            assertEquals(150_000L, accRepo.observeNetWorthPaise().first())
        } finally {
            validDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun concurrentDatabaseKeyManagerInstancesReturnIdenticalWrappedKey() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keys = (1..8).map {
            async(Dispatchers.IO) {
                DatabaseKeyManager(context).getOrCreateDatabasePassphrase()
            }
        }.awaitAll()

        val firstKey = keys.first()
        assertEquals(32, firstKey.size)
        assertTrue(keys.all { it.contentEquals(firstKey) })
        val keyFile = File(context.noBackupFilesDir, "moneytask_db_key.bin")
        assertTrue(keyFile.exists())
        assertTrue(keyFile.length() > 32L)
    }
}
