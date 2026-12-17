package com.moneytask.app.qa

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.core.portability.FinancialIntegrityValidator
import com.moneytask.app.core.security.AppLockManager
import com.moneytask.app.core.security.AppLockTimeout
import com.moneytask.app.core.security.DataStoreAppLockRepository
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomPortabilityRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.MoneyTask
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase10CrossFeatureQaTest {

    private lateinit var context: Context
    private lateinit var db: MoneyTaskDatabase
    private lateinit var secondaryDb: MoneyTaskDatabase
    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    private class MutableClock(var millis: Long = 1_766_000_000_000L) : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(millis)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 17)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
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
        override fun ensurePeriodicReconciliation() = Unit
        override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
        override fun cancelForTask(taskId: String) = Unit
        override fun triggerImmediateReconciliation() = Unit
    }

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
    }

    @After
    fun tearDown() {
        db.close()
        secondaryDb.close()
        File(context.filesDir, "datastore/phase10_qa_applock.preferences_pb").delete()
    }

    @Test
    fun `csv import followed by encrypted backup and restore reconciles all entities and import batches`() = runTest {
        val clock = MutableClock()
        val accRepo = RoomAccountRepository(db, clock, dispatchers)
        val catRepo = RoomCategoryRepository(db, clock, dispatchers)
        val prefs = FakePrefsRepo()
        val portability = RoomPortabilityRepository(
            appContext = context,
            database = db,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = prefs,
            reminderScheduler = FakeScheduler(),
            clock = clock,
            dispatchers = dispatchers,
        )

        catRepo.seedDefaultCategories()
        val hdfc = (accRepo.createAccount("HDFC", AccountType.BANK, 200_000L) as AppResult.Success).value

        val bankStatementCsv = """
            Value Date,Narration,Debit,Credit,Chq./Ref.No.
            10/12/2026,UPI Swiggy Order,450.50,,UPI101
            11/12/2026,Client Retainer,,12500.00,NEFT202
        """.trimIndent()

        val doc = (portability.parseCsvDocument("hdfc_stmt.csv", ByteArrayInputStream(bankStatementCsv.encodeToByteArray())) as AppResult.Success).value
        val mapping = doc.detectedMapping.copy(
            defaultAccountId = hdfc.id,
            defaultExpenseCategoryId = "cat_exp_food",
            defaultIncomeCategoryId = "cat_inc_salary",
        )
        val preview = (portability.previewCsvImport(doc, mapping) as AppResult.Success).value
        assertEquals(2, preview.validCount)
        assertEquals(0, preview.invalidCount)
        assertEquals(0, preview.exactDuplicateCount)

        val commitRes = (portability.commitCsvImport(preview, emptyMap()) as AppResult.Success).value
        assertEquals(2, commitRes.importedCount)
        val preSnapshot = FinancialIntegrityValidator.validateAndSnapshot(db, prefs.getPreferences()).getOrThrow()
        assertEquals(1_404_950L, preSnapshot.netWorthPaise) // 200,000 - 45,050 + 1,250,000
        assertEquals(1, preSnapshot.importBatchCount)

        // Export encrypted .mtbackup and restore onto clean secondaryDb
        val backupBaos = ByteArrayOutputStream()
        assertTrue(
            portability.createEncryptedBackup(
                passphrase = "QaBackup#2026".toCharArray(),
                confirmPassphrase = "QaBackup#2026".toCharArray(),
                outputStream = backupBaos,
            ) is AppResult.Success,
        )

        val targetPrefs = FakePrefsRepo()
        val targetPortability = RoomPortabilityRepository(
            appContext = context,
            database = secondaryDb,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = targetPrefs,
            reminderScheduler = FakeScheduler(),
            clock = clock,
            dispatchers = dispatchers,
        )
        val (_, decryptedJson) = (
            targetPortability.decryptAndValidateBackupForRestore(
                "hdfc_qa.mtbackup",
                backupBaos.toByteArray(),
                "QaBackup#2026".toCharArray(),
            ) as AppResult.Success
        ).value
        val restored = (targetPortability.applyValidatedBackupRestore(decryptedJson) as AppResult.Success).value
        assertEquals(preSnapshot, restored.restoredSnapshot)
        assertEquals(1, secondaryDb.importBatchDao().getAllRaw().size)
        assertEquals(1_404_950L, RoomAccountRepository(secondaryDb, clock, dispatchers).observeNetWorthPaise().first())
    }

    @Test
    fun `backup restore keeps app lock cooldown boundary and all timeout thresholds accurate`() = runTest {
        val clock = MutableClock(1_766_000_000_000L)
        val accRepo = RoomAccountRepository(db, clock, dispatchers)
        val catRepo = RoomCategoryRepository(db, clock, dispatchers)
        catRepo.seedDefaultCategories()
        accRepo.createAccount("ICICI", AccountType.BANK, 500_000L)

        val portability = RoomPortabilityRepository(
            appContext = context,
            database = db,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = FakePrefsRepo(),
            reminderScheduler = FakeScheduler(),
            clock = clock,
            dispatchers = dispatchers,
        )
        val backupBaos = ByteArrayOutputStream()
        assertTrue(
            portability.createEncryptedBackup(
                "RestoreKey!88".toCharArray(),
                "RestoreKey!88".toCharArray(),
                backupBaos,
            ) is AppResult.Success,
        )

        val dsFile = File(context.filesDir, "datastore/phase10_qa_applock.preferences_pb")
        val isolatedDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()),
        ) { dsFile }
        val lockRepo = DataStoreAppLockRepository(context, overrideDataStore = isolatedDataStore)
        val lockManager = AppLockManager(lockRepo, clock, dispatchers, kdfIterations = 100_000)
        lockManager.initialize()
        assertTrue(lockManager.setupPinAndEnable("135790".toCharArray(), "135790".toCharArray(), enableBiometric = false) is AppResult.Success)
        lockManager.lockNow()

        // 5 failed attempts trigger 30s lockout
        repeat(5) {
            lockManager.verifyPin("999999".toCharArray())
        }
        assertEquals(5, lockManager.state.value.failedAttempts)

        // Restore .mtbackup onto secondaryDb while App Lock is in cooldown
        val secPortability = RoomPortabilityRepository(
            appContext = context,
            database = secondaryDb,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = FakePrefsRepo(),
            reminderScheduler = FakeScheduler(),
            clock = clock,
            dispatchers = dispatchers,
        )
        val (_, json) = (secPortability.decryptAndValidateBackupForRestore("app.mtbackup", backupBaos.toByteArray(), "RestoreKey!88".toCharArray()) as AppResult.Success).value
        assertTrue(secPortability.applyValidatedBackupRestore(json) is AppResult.Success)
        assertEquals(500_000L, RoomAccountRepository(secondaryDb, clock, dispatchers).observeNetWorthPaise().first())

        // Still blocked 1ms before cooldown ends
        clock.millis += 29_999L
        assertTrue(lockManager.verifyPin("135790".toCharArray()) is AppResult.Error)
        assertTrue(lockManager.state.value.isLocked)

        // Exact 30,000ms unlocks & resets attempts
        clock.millis += 1L
        assertEquals(true, (lockManager.verifyPin("135790".toCharArray()) as AppResult.Success).value)
        assertFalse(lockManager.state.value.isLocked)
        assertEquals(0, lockManager.state.value.failedAttempts)

        // Exact boundary checks for ONE_MINUTE and FIVE_MINUTES timeouts
        val boundaries = listOf(
            AppLockTimeout.THIRTY_SECONDS to 30_000L,
            AppLockTimeout.ONE_MINUTE to 60_000L,
            AppLockTimeout.FIVE_MINUTES to 300_000L,
        )
        for ((timeout, thresholdMs) in boundaries) {
            lockManager.setTimeout(timeout)
            lockManager.onAppBackgrounded(isChangingConfigurations = false)
            clock.millis += (thresholdMs - 1L)
            lockManager.onAppForegrounded()
            assertFalse("Must stay unlocked 1ms before $timeout", lockManager.state.value.isLocked)

            lockManager.onAppBackgrounded(isChangingConfigurations = false)
            clock.millis += thresholdMs
            lockManager.onAppForegrounded()
            assertTrue("Must lock at exact $timeout threshold", lockManager.state.value.isLocked)
            assertEquals(true, (lockManager.verifyPin("135790".toCharArray()) as AppResult.Success).value)
        }
    }
}
