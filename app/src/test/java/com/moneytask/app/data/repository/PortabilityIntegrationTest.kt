package com.moneytask.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.database.SchemaMetadataEntity
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.core.portability.BackupSerializer
import com.moneytask.app.core.portability.FinancialIntegrityValidator
import com.moneytask.app.core.security.BackupCrypto
import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.CsvRowStatus
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.RolloverPolicy
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TransactionType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PortabilityIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: MoneyTaskDatabase
    private lateinit var secondaryDb: MoneyTaskDatabase
    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }
    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): java.time.Instant = java.time.Instant.ofEpochMilli(1_765_880_000_000L)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 16)
        override fun zoneId(): java.time.ZoneId = java.time.ZoneId.of("Asia/Kolkata")
    }

    private class FakePrefsRepo : ReminderPreferencesRepository {
        private val flow = MutableStateFlow(ReminderPreferences())
        override fun observePreferences(): Flow<ReminderPreferences> = flow
        override suspend fun getPreferences(): ReminderPreferences = flow.value
        override suspend fun setRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(remindersEnabled = enabled) }
        override suspend fun setOverdueRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(overdueRemindersEnabled = enabled) }
        override suspend fun setHideAmountsInNotifications(hide: Boolean) { flow.value = flow.value.copy(hideAmountsInNotifications = hide) }
        override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
    }

    private class FakeScheduler : ReminderScheduler {
        var immediateReconcileCalls = 0
        var periodicEnsuredCalls = 0
        override fun ensurePeriodicReconciliation() { periodicEnsuredCalls++ }
        override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
        override fun cancelForTask(taskId: String) = Unit
        override fun triggerImmediateReconciliation() { immediateReconcileCalls++ }
    }

    private lateinit var prefsRepo: FakePrefsRepo
    private lateinit var scheduler: FakeScheduler
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository
    private lateinit var taskRepo: RoomTaskRepository
    private lateinit var budgetRepo: RoomBudgetRepository
    private lateinit var goalRepo: RoomGoalRepository
    private lateinit var portabilityRepo: RoomPortabilityRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        secondaryDb = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        prefsRepo = FakePrefsRepo()
        scheduler = FakeScheduler()
        accountRepo = RoomAccountRepository(db, fixedClock, dispatchers)
        categoryRepo = RoomCategoryRepository(db, fixedClock, dispatchers)
        ledgerRepo = RoomLedgerRepository(db, fixedClock, dispatchers)
        taskRepo = RoomTaskRepository(db, fixedClock, dispatchers)
        budgetRepo = RoomBudgetRepository(db, dispatchers)
        goalRepo = RoomGoalRepository(db, fixedClock, dispatchers)
        portabilityRepo = RoomPortabilityRepository(
            appContext = context,
            database = db,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = prefsRepo,
            reminderScheduler = scheduler,
            clock = fixedClock,
            dispatchers = dispatchers,
        )
    }

    @After
    fun tearDown() {
        db.close()
        secondaryDb.close()
    }

    @Test
    fun `csv export streams 320 rows and round trip import preserves voided transfers and deduplicates`() = runTest {
        categoryRepo.seedDefaultCategories()
        val hdfc = (accountRepo.createAccount("HDFC", AccountType.BANK, 100_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, 20_000L) as AppResult.Success).value

        // Populate 318 expenses (> EXPORT_PAGE_SIZE = 250) + 1 transfer + 1 voided expense
        repeat(318) { i ->
            assertTrue(
                ledgerRepo.recordIncomeOrExpense(
                    isIncome = false,
                    amountPaise = 100L,
                    accountId = hdfc.id,
                    categoryId = "cat_exp_food",
                    transactionDate = LocalDate.of(2026, 12, 1),
                    description = "Meal #$i",
                    paymentMethod = PaymentMethod.UPI,
                ) is AppResult.Success,
            )
        }
        val voidedTx = (ledgerRepo.recordIncomeOrExpense(
            isIncome = true,
            amountPaise = 50_000L,
            accountId = hdfc.id,
            categoryId = "cat_inc_salary",
            transactionDate = LocalDate.of(2026, 12, 2),
            description = "Mistake bonus",
        ) as AppResult.Success).value
        assertTrue(ledgerRepo.voidTransaction(voidedTx.id, "Test void") is AppResult.Success)
        assertTrue(
            ledgerRepo.transferBetweenAccounts(
                fromAccountId = hdfc.id,
                toAccountId = cash.id,
                amountPaise = 5_000L,
                transactionDate = LocalDate.of(2026, 12, 3),
                description = "ATM cash",
            ) is AppResult.Success,
        )

        val baos = ByteArrayOutputStream()
        val exportResult = (portabilityRepo.exportTransactionsCsv(baos) as AppResult.Success).value
        assertEquals("moneytask-csv-v1", exportResult.formatVersion)
        assertEquals(322, exportResult.exportedCount) // 2 opening + 318 + 1 voided + 1 transfer
        assertEquals(1, exportResult.voidedCount)

        // Repeated import onto same DB must flag ALL rows as EXACT_ID_DUPLICATE and block inserting duplicates
        val parsedSame = (portabilityRepo.parseCsvDocument("roundtrip.csv", ByteArrayInputStream(baos.toByteArray())) as AppResult.Success).value
        val previewSame = (portabilityRepo.previewCsvImport(parsedSame, parsedSame.detectedMapping) as AppResult.Success).value
        assertEquals(322, previewSame.exactDuplicateCount)
        assertEquals(0, previewSame.validCount)
        assertTrue(portabilityRepo.commitCsvImport(previewSame, emptyMap()) is AppResult.Error)

        // Import onto secondary DB that has matching accounts + categories preserves voided & transfers cleanly
        val secAccRepo = RoomAccountRepository(secondaryDb, fixedClock, dispatchers)
        val secCatRepo = RoomCategoryRepository(secondaryDb, fixedClock, dispatchers)
        secCatRepo.seedDefaultCategories()
        val secHdfc = (secAccRepo.createAccount("HDFC", AccountType.BANK, 0L) as AppResult.Success).value
        val secCash = (secAccRepo.createAccount("Cash", AccountType.CASH, 0L) as AppResult.Success).value
        val secPortability = RoomPortabilityRepository(
            appContext = context,
            database = secondaryDb,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = FakePrefsRepo(),
            reminderScheduler = FakeScheduler(),
            clock = fixedClock,
            dispatchers = dispatchers,
        )

        val secParsed = (secPortability.parseCsvDocument("roundtrip.csv", ByteArrayInputStream(baos.toByteArray())) as AppResult.Success).value
        val secPreview = (secPortability.previewCsvImport(secParsed, secParsed.detectedMapping) as AppResult.Success).value
        assertEquals(322, secPreview.validCount)

        val imported = (secPortability.commitCsvImport(secPreview, emptyMap()) as AppResult.Success).value
        assertEquals(322, imported.importedCount)

        val secSnapshot = FinancialIntegrityValidator.validateAndSnapshot(secondaryDb).getOrThrow()
        assertEquals(88_200L, secSnapshot.netWorthPaise) // 100k + 20k - 31,800 (voided 50k excluded)
        assertEquals(63_200L, secSnapshot.accountBalancesById[secHdfc.id])
        assertEquals(25_000L, secSnapshot.accountBalancesById[secCash.id])
        assertEquals(1, secondaryDb.importBatchDao().getAllRaw().size)
    }

    @Test
    fun `csv import handles composite duplicate resolution and full rollback on mid-transaction failure`() = runTest {
        categoryRepo.seedDefaultCategories()
        val hdfc = (accountRepo.createAccount("HDFC", AccountType.BANK, 50_000L) as AppResult.Success).value
        ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 25_000L,
            accountId = hdfc.id,
            categoryId = "cat_exp_food",
            transactionDate = LocalDate.of(2026, 12, 5),
            description = "Dinner",
            upiReference = "REF001",
        )

        val csv = """
            Date,Type,Amount,Account,Category,Description,Reference
            2026-12-05,EXPENSE,250.00,HDFC,Food,Dinner,REF001
            2026-12-06,EXPENSE,100.00,HDFC,Food,Coffee,REF002
            2026-12-07,EXPENSE,100.00,MissingBank,Food,Bad Account,REF003
        """.trimIndent()

        val doc = (portabilityRepo.parseCsvDocument("stmt.csv", ByteArrayInputStream(csv.encodeToByteArray())) as AppResult.Success).value
        val preview = (portabilityRepo.previewCsvImport(doc, doc.detectedMapping) as AppResult.Success).value
        assertEquals(1, preview.potentialDuplicateCount)
        assertEquals(1, preview.validCount)
        assertEquals(1, preview.invalidCount)

        // Forced DB failure inside commitCsvImport triggers complete transaction rollback
        val failingPortability = RoomPortabilityRepository(
            appContext = context,
            database = db,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = prefsRepo,
            reminderScheduler = scheduler,
            clock = fixedClock,
            dispatchers = dispatchers,
            beforeCommitImportHook = { throw IOException("Simulated failure during CSV import") },
        )
        val failRes = failingPortability.commitCsvImport(
            preview,
            mapOf(preview.rows.first { it.status == CsvRowStatus.POTENTIAL_DUPLICATE }.rowNumber to CsvDuplicateResolution.IMPORT_ANYWAY),
        )
        assertTrue(failRes is AppResult.Error)
        assertEquals(2, db.transactionDao().countAll()) // opening + Dinner only
        assertEquals(0, db.importBatchDao().getAllRaw().size)

        // Now commit resolving potential duplicate as IMPORT_ANYWAY cleanly
        val potRow = preview.rows.first { it.status == CsvRowStatus.POTENTIAL_DUPLICATE }.rowNumber
        val okRes = (portabilityRepo.commitCsvImport(preview, mapOf(potRow to CsvDuplicateResolution.IMPORT_ANYWAY)) as AppResult.Success).value
        assertEquals(2, okRes.importedCount) // potential duplicate + Coffee
        assertEquals(1, okRes.skippedInvalidCount)
        assertEquals(4, db.transactionDao().countAll())
    }

    @Test
    fun `encrypted backup and cross-device restore preserve all 11 tables financial totals and large paise`() = runTest {
        categoryRepo.seedDefaultCategories()
        db.schemaMetadataDao().upsert(SchemaMetadataEntity("bootstrap_version", "4", 1_765_000_000_000L))
        prefsRepo.setAllPreferences(
            ReminderPreferences(remindersEnabled = false, overdueRemindersEnabled = true, hideAmountsInNotifications = true),
        )

        // Include extreme Long paise values (~₹100,000,000,000.00 = 10^13 paise)
        val mainAcc = (accountRepo.createAccount("Treasury Bank", AccountType.BANK, 10_000_000_000_000L) as AppResult.Success).value
        val vaultAcc = (accountRepo.createAccount("Emergency Vault", AccountType.SAVINGS, 500_000L) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(true, 2_500_000L, mainAcc.id, "cat_inc_salary", LocalDate.of(2026, 12, 1), "Salary")
        val voidedExp = (ledgerRepo.recordIncomeOrExpense(false, 99_999L, mainAcc.id, "cat_exp_food", LocalDate.of(2026, 12, 2), "Voided") as AppResult.Success).value
        ledgerRepo.voidTransaction(voidedExp.id, "Duplicate swipe")
        ledgerRepo.recordIncomeOrExpense(false, 40_000L, mainAcc.id, "cat_exp_food", LocalDate.of(2026, 12, 3), "Groceries")

        val rule = RecurringRule(
            id = "rule_rent",
            title = "Monthly Rent",
            taskType = TaskType.BILL,
            expectedAmountPaise = 250_000L,
            frequency = RecurrenceFrequency.MONTHLY,
            interval = 1,
            startDate = LocalDate.of(2026, 12, 5),
            nextOccurrence = LocalDate.of(2026, 12, 5),
            timezone = "Asia/Kolkata",
        )
        taskRepo.saveRecurringRule(rule)
        taskRepo.materializeDueRecurringTasks(LocalDate.of(2026, 12, 10))
        val tasks = taskRepo.observeTasks().first()
        taskRepo.recordTaskPayment(
            taskId = tasks.single().id,
            accountId = mainAcc.id,
            categoryId = "cat_exp_rent",
            paymentAmountPaise = 100_000L,
            transactionDate = LocalDate.of(2026, 12, 6),
            description = "Part rent",
        )

        budgetRepo.upsertBudget(
            Budget("b_food", "cat_exp_food", 200_000L, "INR", BudgetPeriod.MONTHLY, LocalDate.of(2026, 12, 1), RolloverPolicy.CARRY_ALL),
        )
        val goal = SavingsGoal("g_home", "Down Payment", 1_000_000L, "INR", LocalDate.of(2027, 6, 1), GoalStatus.ACTIVE)
        goalRepo.createGoal(goal)
        goalRepo.transferAndAllocateToGoal(goal.id, mainAcc.id, vaultAcc.id, 300_000L, LocalDate.of(2026, 12, 7), "Transfer to vault")

        // Also seed a pre-restore import batch
        val importCsv = "Date,Type,Amount,Account,Category,Description\n2026-12-08,EXPENSE,15.00,Treasury Bank,Food,Tea\n"
        val doc = (portabilityRepo.parseCsvDocument("tea.csv", ByteArrayInputStream(importCsv.encodeToByteArray())) as AppResult.Success).value
        val prev = (portabilityRepo.previewCsvImport(doc, doc.detectedMapping) as AppResult.Success).value
        portabilityRepo.commitCsvImport(prev, emptyMap())

        val sourceSnapshot = FinancialIntegrityValidator.validateAndSnapshot(db, prefsRepo.getPreferences()).getOrThrow()

        val pass = "MyStrongBackup!2026".toCharArray()
        val backupBaos = ByteArrayOutputStream()
        val created = (portabilityRepo.createEncryptedBackup(pass, pass.copyOf(), backupBaos) as AppResult.Success).value
        assertTrue(created.verifiedRoundTrip)
        assertEquals(sourceSnapshot, created.snapshot)
        val containerBytes = backupBaos.toByteArray()

        // Cross-device simulation: completely fresh DB + fresh FakePrefsRepo + fresh FakeScheduler
        val crossDevicePrefs = FakePrefsRepo()
        val crossDeviceScheduler = FakeScheduler()
        val crossDeviceRepo = RoomPortabilityRepository(
            appContext = context,
            database = secondaryDb,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = crossDevicePrefs,
            reminderScheduler = crossDeviceScheduler,
            clock = fixedClock,
            dispatchers = dispatchers,
        )

        val header = (crossDeviceRepo.inspectEncryptedBackupHeader(containerBytes) as AppResult.Success).value
        assertEquals(4, header.schemaVersion)

        // Wrong passphrase rejected cleanly
        assertTrue(crossDeviceRepo.decryptAndValidateBackupForRestore("test.mtbackup", containerBytes, "wrong-pass".toCharArray()) is AppResult.Error)

        val (restorePreview, decryptedJson) = (crossDeviceRepo.decryptAndValidateBackupForRestore("test.mtbackup", containerBytes, pass) as AppResult.Success).value
        assertEquals(sourceSnapshot, restorePreview.snapshot)

        val restored = (crossDeviceRepo.applyValidatedBackupRestore(decryptedJson) as AppResult.Success).value
        assertEquals(sourceSnapshot, restored.restoredSnapshot)
        assertEquals(prefsRepo.getPreferences(), crossDevicePrefs.getPreferences())
        assertTrue(restored.remindersReconciled)
        assertEquals(1, crossDeviceScheduler.immediateReconcileCalls)
        assertEquals(1, crossDeviceScheduler.periodicEnsuredCalls)

        // Verify post-restore live DAO queries on secondaryDb
        val restoredAccounts = RoomAccountRepository(secondaryDb, fixedClock, dispatchers).observeAllAccounts().first()
        assertEquals(2, restoredAccounts.size)
        val restoredNetWorth = RoomAccountRepository(secondaryDb, fixedClock, dispatchers).observeNetWorthPaise().first()
        assertEquals(sourceSnapshot.netWorthPaise, restoredNetWorth)
    }

    @Test
    fun `failed restore due to corruption fk violation future schema or mid-tx disk failure preserves existing data`() = runTest {
        categoryRepo.seedDefaultCategories()
        val existingAcc = (accountRepo.createAccount("Existing Bank", AccountType.BANK, 75_000L) as AppResult.Success).value
        ledgerRepo.recordIncomeOrExpense(false, 5_000L, existingAcc.id, "cat_exp_food", LocalDate.of(2026, 12, 11), "Original lunch")
        val originalSnapshot = FinancialIntegrityValidator.validateAndSnapshot(db, prefsRepo.getPreferences()).getOrThrow()

        // Generate a DIFFERENT valid backup from secondaryDb
        val secCatRepo = RoomCategoryRepository(secondaryDb, fixedClock, dispatchers)
        val secAccRepo = RoomAccountRepository(secondaryDb, fixedClock, dispatchers)
        secCatRepo.seedDefaultCategories()
        secAccRepo.createAccount("Foreign Bank", AccountType.BANK, 999_999L)
        val secPort = RoomPortabilityRepository(
            appContext = context,
            database = secondaryDb,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = FakePrefsRepo(),
            reminderScheduler = FakeScheduler(),
            clock = fixedClock,
            dispatchers = dispatchers,
        )
        val backupBaos = ByteArrayOutputStream()
        secPort.createEncryptedBackup("RestorePass!1".toCharArray(), "RestorePass!1".toCharArray(), backupBaos)
        val validContainer = backupBaos.toByteArray()

        // 1. Mid-restore failure (simulated disk space error inside transaction) leaves original DB 100% untouched
        val (_, decryptedBytes) = (portabilityRepo.decryptAndValidateBackupForRestore("sec.mtbackup", validContainer, "RestorePass!1".toCharArray()) as AppResult.Success).value
        val diskFailingPort = RoomPortabilityRepository(
            appContext = context,
            database = db,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = prefsRepo,
            reminderScheduler = scheduler,
            clock = fixedClock,
            dispatchers = dispatchers,
            beforeCommitRestoreHook = { throw IOException("ENOSPC: No space left on device") },
        )
        assertTrue(diskFailingPort.applyValidatedBackupRestore(decryptedBytes) is AppResult.Error)
        assertEquals(originalSnapshot, FinancialIntegrityValidator.validateAndSnapshot(db, prefsRepo.getPreferences()).getOrThrow())

        // 2. Corrupted payload checksum rejected cleanly
        val tamperedJson = decryptedBytes.decodeToString().replace("Foreign Bank", "Tampered Bank").encodeToByteArray()
        assertTrue(portabilityRepo.applyValidatedBackupRestore(tamperedJson) is AppResult.Error)
        assertEquals(originalSnapshot, FinancialIntegrityValidator.validateAndSnapshot(db, prefsRepo.getPreferences()).getOrThrow())

        // 3. Future schemaVersion rejected safely
        val futurePayload = BackupSerializer.decode(decryptedBytes).getOrThrow().copy(schemaVersion = 99)
        val futureBytes = BackupSerializer.encode(futurePayload)
        val futureEncrypted = BackupCrypto.encryptWithMetadata(futureBytes, "RestorePass!1".toCharArray(), 1L, "9.9", 99, 99, 100_000).bytes
        assertTrue(portabilityRepo.decryptAndValidateBackupForRestore("future.mtbackup", futureEncrypted, "RestorePass!1".toCharArray()) is AppResult.Error)

        // 4. Foreign-key violation injected into otherwise checksum-valid backup rejected during staging Room DB check
        val brokenPayload = BackupSerializer.decode(decryptedBytes).getOrThrow().copy(
            transactions = listOf(
                com.moneytask.app.data.local.entity.TransactionEntity(
                    id = "broken_fk",
                    transactionType = TransactionType.EXPENSE,
                    amountPaise = 1000L,
                    accountId = "non_existent_account",
                    categoryId = "cat_exp_food",
                    transactionDate = LocalDate.of(2026, 12, 12),
                    createdAt = 1L,
                    updatedAt = 1L,
                ),
            ),
        )
        val brokenEnc = BackupCrypto.encryptWithMetadata(
            BackupSerializer.encode(brokenPayload),
            "RestorePass!1".toCharArray(),
            1L,
            "0.1",
            1,
            4,
            100_000,
        ).bytes
        val fkReject = portabilityRepo.decryptAndValidateBackupForRestore("fk.mtbackup", brokenEnc, "RestorePass!1".toCharArray())
        assertTrue(fkReject is AppResult.Error)
        assertNotEquals(999_999L, FinancialIntegrityValidator.validateAndSnapshot(db, prefsRepo.getPreferences()).getOrThrow().netWorthPaise)
        assertEquals(originalSnapshot, FinancialIntegrityValidator.validateAndSnapshot(db, prefsRepo.getPreferences()).getOrThrow())
    }
}
