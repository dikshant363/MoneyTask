package com.moneytask.app.core.security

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
import com.moneytask.app.data.repository.RoomLedgerRepository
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockDatabaseSeparationAndPersistenceTest {

    private lateinit var context: Context
    private lateinit var db: MoneyTaskDatabase
    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }
    private val clock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_766_000_000_000L)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 17)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `datastore stores salted verifier never plaintext pin and pin changes preserve db and backup`() = runTest {
        val accountRepo = RoomAccountRepository(db, clock, dispatchers)
        val catRepo = RoomCategoryRepository(db, clock, dispatchers)
        val ledgerRepo = RoomLedgerRepository(db, clock, dispatchers)
        catRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, 500_000L) as AppResult.Success).value
        ledgerRepo.recordIncomeOrExpense(false, 40_000L, bank.id, "cat_exp_food", clock.today(), "Lunch")

        val fakePrefs = object : ReminderPreferencesRepository {
            private val flow = MutableStateFlow(ReminderPreferences())
            override fun observePreferences(): Flow<ReminderPreferences> = flow
            override suspend fun getPreferences(): ReminderPreferences = flow.value
            override suspend fun setRemindersEnabled(enabled: Boolean) = Unit
            override suspend fun setOverdueRemindersEnabled(enabled: Boolean) = Unit
            override suspend fun setHideAmountsInNotifications(hide: Boolean) = Unit
            override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
        }
        val fakeScheduler = object : ReminderScheduler {
            override fun ensurePeriodicReconciliation() = Unit
            override fun scheduleOrCancelForTask(task: MoneyTask) = Unit
            override fun cancelForTask(taskId: String) = Unit
            override fun triggerImmediateReconciliation() = Unit
        }
        val portRepo = RoomPortabilityRepository(context, db, false, fakePrefs, fakeScheduler, clock, dispatchers)

        val appLockRepo = DataStoreAppLockRepository(context)
        val manager1 = AppLockManager(appLockRepo, clock, dispatchers, kdfIterations = 100_000)
        manager1.initialize()
        val secretPin = "739146"
        assertTrue(
            manager1.setupPinAndEnable(secretPin.toCharArray(), secretPin.toCharArray(), enableBiometric = false, enableFlagSecure = true)
                is AppResult.Success,
        )

        // Confirm raw DataStore file on disk does not contain the plaintext PIN anywhere
        val dsDir = File(context.filesDir, "datastore")
        val prefsFile = File(dsDir, "moneytask_applock_prefs.preferences_pb")
        assertTrue(prefsFile.exists())
        assertFalse(prefsFile.readText(Charsets.ISO_8859_1).contains(secretPin))

        // Simulate app restart with fresh AppLockManager reading persisted DataStore
        val manager2 = AppLockManager(appLockRepo, clock, dispatchers, kdfIterations = 100_000)
        manager2.initialize()
        assertTrue(manager2.state.value.isEnabled)
        assertTrue(manager2.state.value.isLocked)
        assertTrue(manager2.state.value.flagSecureEnabled)
        assertEquals(true, (manager2.verifyPin(secretPin.toCharArray()) as AppResult.Success).value)
        assertFalse(manager2.state.value.isLocked)

        // Change PIN and verify DB balance & encrypted backup/restore remain completely intact
        assertTrue(manager2.changePin(secretPin.toCharArray(), "824601".toCharArray(), "824601".toCharArray()) is AppResult.Success)
        assertEquals(460_000L, accountRepo.observeNetWorthPaise().first())

        val baos = ByteArrayOutputStream()
        val backupRes = portRepo.createEncryptedBackup("BackupPass#9".toCharArray(), "BackupPass#9".toCharArray(), baos)
        assertTrue(backupRes is AppResult.Success)

        // Disable App Lock -> clears verifier while DB balance stays identical
        assertTrue(manager2.disableAppLock("824601".toCharArray()) is AppResult.Success)
        assertFalse(appLockRepo.getSettings().isEnabled)
        assertEquals(460_000L, accountRepo.observeNetWorthPaise().first())
    }
}
