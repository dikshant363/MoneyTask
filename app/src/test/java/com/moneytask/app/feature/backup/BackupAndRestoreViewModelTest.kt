package com.moneytask.app.feature.backup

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
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomImportBatchRepository
import com.moneytask.app.data.repository.RoomLedgerRepository
import com.moneytask.app.data.repository.RoomPortabilityRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.MoneyTask
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupAndRestoreViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }
    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_765_880_000_000L)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 16)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    private lateinit var db: MoneyTaskDatabase
    private lateinit var viewModel: BackupAndRestoreViewModel
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var ledgerRepo: RoomLedgerRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()

        val prefs = object : ReminderPreferencesRepository {
            private val flow = MutableStateFlow(ReminderPreferences())
            override fun observePreferences(): Flow<ReminderPreferences> = flow
            override suspend fun getPreferences(): ReminderPreferences = flow.value
            override suspend fun setRemindersEnabled(enabled: Boolean) = Unit
            override suspend fun setOverdueRemindersEnabled(enabled: Boolean) = Unit
            override suspend fun setHideAmountsInNotifications(hide: Boolean) = Unit
            override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
        }
        val scheduler = object : ReminderScheduler {
            override fun ensurePeriodicReconciliation() = Unit
            override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
            override fun cancelForTask(taskId: String) = Unit
            override fun triggerImmediateReconciliation() = Unit
        }
        accountRepo = RoomAccountRepository(db, fixedClock, dispatchers)
        val categoryRepo = RoomCategoryRepository(db, fixedClock, dispatchers)
        ledgerRepo = RoomLedgerRepository(db, fixedClock, dispatchers)
        val batchRepo = RoomImportBatchRepository(db, dispatchers)
        val portabilityRepo = RoomPortabilityRepository(
            appContext = context,
            database = db,
            useSqlCipherForStaging = false,
            reminderPreferencesRepository = prefs,
            reminderScheduler = scheduler,
            clock = fixedClock,
            dispatchers = dispatchers,
        )
        runTest { categoryRepo.seedDefaultCategories() }
        viewModel = BackupAndRestoreViewModel(
            portabilityRepository = portabilityRepo,
            accountRepository = accountRepo,
            categoryRepository = categoryRepo,
            ledgerRepository = ledgerRepo,
            importBatchRepository = batchRepo,
            clock = fixedClock,
        )
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `viewmodel handles csv export import duplicate toggle backup creation and safe restore`() = runTest {
        val acc = (accountRepo.createAccount("SBI", AccountType.BANK, 200_000L) as AppResult.Success).value
        ledgerRepo.recordIncomeOrExpense(false, 25_000L, acc.id, "cat_exp_food", fixedClock.today(), "Idli")

        val exportBaos = ByteArrayOutputStream()
        viewModel.exportCsv(exportBaos)
        assertEquals(2, viewModel.uiState.value.lastCsvExportResult?.exportedCount)

        // Import statement containing 1 duplicate + 1 new expense
        val csv = """
            Date,Type,Amount,Account,Category,Description
            2026-12-16,EXPENSE,250.00,SBI,Food,Idli
            2026-12-16,EXPENSE,75.50,SBI,Food,Filter Coffee
        """.trimIndent()
        viewModel.loadCsvDocument("sbi.csv", ByteArrayInputStream(csv.encodeToByteArray()))
        viewModel.previewCsvImport()
        assertEquals(1, viewModel.uiState.value.csvPreview?.validCount)
        assertEquals(1, viewModel.uiState.value.csvPreview?.potentialDuplicateCount)

        viewModel.setAllPotentialDuplicateResolutions(CsvDuplicateResolution.SKIP)
        viewModel.confirmCsvImport()
        assertEquals(1, viewModel.uiState.value.lastCsvImportResult?.importedCount)
        assertEquals(3, viewModel.uiState.value.transactionCount)

        // Create backup and restore over an extra expense
        val backupBaos = ByteArrayOutputStream()
        viewModel.createEncryptedBackup("PassWord#88", "PassWord#88", backupBaos)
        assertNotNull(viewModel.uiState.value.lastBackupCreateResult)

        ledgerRepo.recordIncomeOrExpense(false, 10_000L, acc.id, "cat_exp_food", fixedClock.today(), "Post backup")
        assertEquals(4, viewModel.uiState.value.transactionCount)

        viewModel.loadEncryptedBackupForInspection("snap.mtbackup", ByteArrayInputStream(backupBaos.toByteArray()))
        assertNotNull(viewModel.uiState.value.inspectedRestoreHeader)

        viewModel.decryptAndValidateRestoreBackup("WrongPass")
        val wrongState = viewModel.uiState.first { !it.isBusy && it.statusMessage != null }
        assertTrue(wrongState.statusIsError)
        assertFalse(wrongState.hasPendingDecryptedArchive)

        viewModel.decryptAndValidateRestoreBackup("PassWord#88")
        val decryptedState = viewModel.uiState.first { !it.isBusy && (it.hasPendingDecryptedArchive || it.statusIsError) }
        assertTrue(decryptedState.statusMessage ?: "failed", decryptedState.hasPendingDecryptedArchive)

        viewModel.confirmAndApplyBackupRestore()
        val restoredState = viewModel.uiState.first { !it.isBusy && (it.lastRestoreResult != null || it.statusIsError) }
        assertNotNull(restoredState.statusMessage ?: "failed", restoredState.lastRestoreResult)
        assertEquals(3, restoredState.transactionCount)
    }
}
